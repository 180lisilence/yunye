/**
 * 云烨 API 服务（batch 1：账号 / 会话 / 消息 / 实时长轮询 + WebSocket）
 * 端口 3210，nginx 以 https://lizyi.asia/yunye/api/ 反代。
 */
const path = require('path');
const fs = require('fs');
const crypto = require('crypto');
const express = require('express');
const Database = require('better-sqlite3');
const { WebSocketServer } = require('ws');

const PORT = Number(process.env.PORT || 3210);
const DATA_DIR = process.env.DATA_DIR || path.join(__dirname, 'data');
fs.mkdirSync(DATA_DIR, { recursive: true });
const db = new Database(path.join(DATA_DIR, 'yunye.db'));
db.pragma('journal_mode = WAL');

db.exec(`
CREATE TABLE IF NOT EXISTS users(
  id INTEGER PRIMARY KEY AUTOINCREMENT, account TEXT UNIQUE NOT NULL, pass TEXT NOT NULL DEFAULT '',
  nickname TEXT NOT NULL, color INTEGER NOT NULL DEFAULT -12379877, created_at INTEGER NOT NULL,
  role TEXT NOT NULL DEFAULT 'user', login_token TEXT, token_status TEXT NOT NULL DEFAULT 'active',
  last_ip TEXT, last_dev TEXT, last_at INTEGER);
CREATE TABLE IF NOT EXISTS sessions(
  token TEXT PRIMARY KEY, uid INTEGER NOT NULL, created_at INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS convs(
  id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, name TEXT NOT NULL,
  owner INTEGER, color INTEGER NOT NULL DEFAULT -12379877, created_at INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS conv_members(
  conv INTEGER NOT NULL, uid INTEGER NOT NULL, PRIMARY KEY(conv, uid));
CREATE TABLE IF NOT EXISTS messages(
  id INTEGER PRIMARY KEY AUTOINCREMENT, conv INTEGER NOT NULL, sender INTEGER NOT NULL,
  kind TEXT NOT NULL DEFAULT 'text', body TEXT NOT NULL, client_id TEXT,
  created_at INTEGER NOT NULL);
CREATE UNIQUE INDEX IF NOT EXISTS idx_msg_client ON messages(sender, client_id);
CREATE TABLE IF NOT EXISTS reads(
  conv INTEGER NOT NULL, uid INTEGER NOT NULL, last_id INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY(conv, uid));
`);
db.exec('CREATE TABLE IF NOT EXISTS typing(conv INTEGER, uid INTEGER, at INTEGER, PRIMARY KEY(conv, uid));');

const now = () => Date.now();

/* 第二批：字段迁移（幂等）。上传目录可用环境变量 FILES_DIR 覆盖，默认落到进程目录下 files/。 */
const FILES_DIR = process.env.FILES_DIR || path.join(__dirname, 'files');
fs.mkdirSync(FILES_DIR, { recursive: true });
/* 上传文件归属记录：/api/file 按「本人上传」或「所在会话成员」放行 */
db.exec(`CREATE TABLE IF NOT EXISTS files(
  fn TEXT PRIMARY KEY, uid INTEGER NOT NULL, conv INTEGER, at INTEGER NOT NULL);`);
db.exec('CREATE INDEX IF NOT EXISTS idx_files_conv ON files(conv);');
const addCol = (table, col, type) => {
  const cols = db.prepare(`PRAGMA table_info(${table})`).all().map(c => c.name);
  if (!cols.includes(col)) db.exec(`ALTER TABLE ${table} ADD COLUMN ${col} ${type}`);
};
addCol('sessions', 'seen_at', 'INTEGER');
addCol('sessions', 'dev', 'TEXT');
addCol('messages', 'media_url', 'TEXT');
addCol('messages', 'media_name', 'TEXT');
addCol('messages', 'media_size', 'INTEGER');
addCol('messages', 'media_dur', 'INTEGER');
addCol('messages', 'edited_at', 'INTEGER');
addCol('convs', 'announce', 'TEXT');
/* 令牌制账号体系迁移：角色 / 长期登录令牌 / 令牌状态 / 最近登录设备与 IP */
addCol('users', 'role', "TEXT NOT NULL DEFAULT 'user'");
addCol('users', 'login_token', 'TEXT');
addCol('users', 'token_status', "TEXT NOT NULL DEFAULT 'active'");
addCol('users', 'last_ip', 'TEXT');
addCol('users', 'last_dev', 'TEXT');
addCol('users', 'last_at', 'INTEGER');
/* 一次性准入口令：24 小时有效，用后作废 */
db.exec(`CREATE TABLE IF NOT EXISTS invite_codes(
  id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT UNIQUE NOT NULL,
  role TEXT NOT NULL DEFAULT 'user', status TEXT NOT NULL DEFAULT 'unused',
  used_by INTEGER, expires_at INTEGER NOT NULL, created_at INTEGER NOT NULL, used_at INTEGER);`);
db.exec(`CREATE TABLE IF NOT EXISTS friendships(
  a INTEGER NOT NULL, b INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'pending',
  created_at INTEGER NOT NULL, PRIMARY KEY(a,b));`);
/* 密码哈希：新口令用 scrypt 加盐（格式 scrypt$salt$hash）；旧口令为单轮 sha256，
   登录/改密/注销校验通过后自动升级为 scrypt 落库（平滑迁移）。 */
const SCRYPT_OPTS = { N: 16384, r: 8, p: 1, keylen: 32 };
const hashSha256 = (p) => crypto.createHash('sha256').update('yunye:' + p).digest('hex');
const hashPassword = (p) => {
  const salt = crypto.randomBytes(16).toString('hex');
  const h = crypto.scryptSync(String(p), salt, SCRYPT_OPTS.keylen, SCRYPT_OPTS).toString('hex');
  return `scrypt$${salt}$${h}`;
};
const verifyPassword = (p, stored) => {
  if (!stored) return false;
  if (stored.startsWith('scrypt$')) {
    const [, salt, h] = stored.split('$');
    if (!salt || !h) return false;
    const expect = crypto.scryptSync(String(p), salt, SCRYPT_OPTS.keylen, SCRYPT_OPTS).toString('hex');
    return crypto.timingSafeEqual(Buffer.from(h, 'hex'), Buffer.from(expect, 'hex'));
  }
  return crypto.timingSafeEqual(Buffer.from(stored, 'hex'), Buffer.from(hashSha256(p), 'hex'));
};
/** 校验旧哈希并在通过时把口令升级为 scrypt。 */
const checkAndUpgrade = (row, p) => {
  if (!verifyPassword(p, row.pass)) return false;
  if (!row.pass.startsWith('scrypt$')) {
    try { db.prepare('UPDATE users SET pass=? WHERE id=?').run(hashPassword(p), row.id); } catch (e) {}
  }
  return true;
};
const token = () => crypto.randomBytes(24).toString('hex');

/* 令牌/口令字符集：大小写字母 + 数字（去除易混淆字符可选，自用保留全集） */
const TOKEN_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789';
const randStr = (len) => {
  const buf = crypto.randomBytes(len);
  let out = '';
  for (let i = 0; i < len; i++) out += TOKEN_CHARS[buf[i] % TOKEN_CHARS.length];
  return out;
};
/** 长期登录令牌：yy- 前缀 + 20 位随机，大小写字母+数字。 */
const genLoginToken = () => 'yy-' + randStr(20);
/** 准入口令：vv- 前缀 + 12 位随机，一次性、24h 有效。 */
const genInviteCode = () => 'vv-' + randStr(12);
/** 口令有效期：24 小时。 */
const INVITE_TTL = 24 * 3600 * 1000;

/** 账号白名单：字母/数字/下划线，2-20 位。 */
const validAccount = (a) => /^[A-Za-z0-9_]{2,20}$/.test(a);
/** LIKE 通配符转义：% _ \ 需转义，配合 ESCAPE '\'。 */
const escLike = (s) => String(s == null ? '' : s).replace(/[\\%_]/g, (c) => '\\' + c);
/** 媒体链接仅限本站相对路径（/yunye/…），拒绝任意 http(s) 外链。 */
const isOwnMedia = (url) => {
  const s = String(url || '').trim();
  if (!s) return true;
  if (/^https?:\/\//i.test(s)) return false;
  return s.startsWith('/yunye/') || s.startsWith('/api/file/');
};
/* 登录设备名：客户端在 login/register 里带 device，落进 sessions.dev 供设备管理页展示 */
const saveDev = (tk, req) => {
  const dev = String((req.body && req.body.device) || '').trim().slice(0, 48);
  if (!dev) return;
  try { db.prepare('UPDATE sessions SET dev=? WHERE token=?').run(dev, tk); } catch (e) {}
};

/* ---------------- 限流（内存滑动窗口，单进程足够） ---------------- */
const rlBuckets = new Map();
const hitLimit = (key, max, winMs) => {
  const t = Date.now();
  let b = rlBuckets.get(key);
  if (!b || b.reset <= t) { b = { n: 0, reset: t + winMs }; rlBuckets.set(key, b); }
  b.n += 1;
  if (rlBuckets.size > 20000) {
    // 容量超限只淘汰已过期桶，绝不清空全部限流桶导致限流整体瞬时失效
    for (const [k, v] of rlBuckets) if (v.reset <= t) rlBuckets.delete(k);
  }
  return b.n > max;
};
const clientIp = (req) => {
  // 优先反代注入的真实 IP；XFF 取最靠近服务器的一段（末段），避免首段被客户端伪造
  const real = String(req.headers['x-real-ip'] || '').trim();
  if (real) return real;
  const xff = String(req.headers['x-forwarded-for'] || '').split(',').map(s => s.trim()).filter(Boolean);
  return xff.length ? xff[xff.length - 1] : String((req.socket && req.socket.remoteAddress) || '');
};
const tooMany = (res, retrySec) => res.status(429).json({ error: 'rate-limit', hint: '操作过于频繁，请稍后再试', retry: retrySec });

/* 会话有效期：180 天未活跃即失效；每小时清一次过期会话与陈旧「正在输入」 */
const SESS_TTL = 180 * 24 * 3600 * 1000;

const q = {
  user: db.prepare('SELECT * FROM users WHERE account = ?'),
  uid: db.prepare('SELECT * FROM users WHERE id = ?'),
  byLoginToken: db.prepare("SELECT * FROM users WHERE login_token = ? AND token_status='active'"),
  insUser: db.prepare('INSERT INTO users(account,pass,nickname,color,created_at,role,login_token,token_status) VALUES(?,?,?,?,?,?,?,?)'),
  insSess: db.prepare('INSERT INTO sessions(token,uid,created_at) VALUES(?,?,?)'),
  sess: db.prepare('SELECT s.token,s.uid,s.created_at,s.seen_at,u.account,u.nickname,u.color,u.role,u.login_token FROM sessions s JOIN users u ON u.id=s.uid WHERE s.token = ?'),
  inviteByCode: db.prepare('SELECT * FROM invite_codes WHERE code = ?'),
  insInvite: db.prepare("INSERT INTO invite_codes(code,role,status,expires_at,created_at) VALUES(?,?,'unused',?,?)"),
  delSess: db.prepare('DELETE FROM sessions WHERE token = ?'),
  convs: db.prepare(`SELECT c.* FROM convs c JOIN conv_members m ON m.conv=c.id WHERE m.uid=? ORDER BY c.created_at DESC`),
  conv: db.prepare('SELECT * FROM convs WHERE id = ?'),
  member: db.prepare('SELECT 1 FROM conv_members WHERE conv=? AND uid=?'),
  insConv: db.prepare('INSERT INTO convs(type,name,owner,color,created_at) VALUES(?,?,?,?,?)'),
  insMember: db.prepare('INSERT OR IGNORE INTO conv_members(conv,uid) VALUES(?,?)'),
  lastMsg: db.prepare('SELECT * FROM messages WHERE conv=? ORDER BY id DESC LIMIT 1'),
  unread: db.prepare(`SELECT COUNT(*) AS n FROM messages m WHERE m.conv=? AND m.id > ?
     AND m.sender <> ?`),
  atMe: db.prepare(`SELECT COUNT(*) AS n FROM messages m WHERE m.conv=? AND m.id > ?
     AND m.sender <> ? AND m.kind='text' AND m.body LIKE ? ESCAPE '\\'`),
  getRead: db.prepare('SELECT last_id FROM reads WHERE conv=? AND uid=?'),
  setRead: db.prepare(`INSERT INTO reads(conv,uid,last_id) VALUES(?,?,?)
     ON CONFLICT(conv,uid) DO UPDATE SET last_id=MAX(last_id, excluded.last_id)`),
  msgs: db.prepare('SELECT * FROM messages WHERE conv=? AND id<? ORDER BY id DESC LIMIT ?'),
  maxMsg: db.prepare('SELECT MAX(id) AS id FROM messages WHERE conv=?'),
  insMsg: db.prepare('INSERT INTO messages(conv,sender,kind,body,client_id,created_at) VALUES(?,?,?,?,?,?)'),
  msgById: db.prepare('SELECT * FROM messages WHERE id=?'),
  findDirect: db.prepare(`SELECT c.id FROM convs c JOIN conv_members a ON a.conv=c.id AND a.uid=?
     JOIN conv_members b ON b.conv=c.id AND b.uid=? WHERE c.type='p2p' LIMIT 1`),
  searchUser: db.prepare('SELECT id,account,nickname,color FROM users WHERE account LIKE ? ESCAPE \'\\\' OR nickname LIKE ? ESCAPE \'\\\' LIMIT 10'),
  members: db.prepare('SELECT u.id,u.account,u.nickname,u.color FROM users u JOIN conv_members m ON m.uid=u.id WHERE m.conv=?'),
  recent: db.prepare(`SELECT m.* FROM messages m JOIN conv_members cm ON cm.conv=m.conv AND cm.uid=?
     WHERE m.id > ? ORDER BY m.id ASC LIMIT 200`),
};

/* ---------------- 种子数据 ---------------- */
const seed = () => {
  if (q.user.get('yunye')) return;
  const t = now();
  // 演示号口令：优先环境变量 SEED_PASS；未设置则随机生成一次并落 data/.seedpass（0600），不再硬编码弱口令
  let seedPass = String(process.env.SEED_PASS || '');
  if (!seedPass) {
    try {
      const f = path.join(DATA_DIR, '.seedpass');
      if (fs.existsSync(f)) seedPass = fs.readFileSync(f, 'utf8').trim();
      else { seedPass = crypto.randomBytes(4).toString('hex') + 'a1'; fs.writeFileSync(f, seedPass, { mode: 0o600 }); }
    } catch (e) { seedPass = crypto.randomBytes(4).toString('hex') + 'a1'; }
  }
  const mk = (acc, nick, color) => q.insUser.run(acc, hashPassword(seedPass), nick, color, t, 'user', null, 'revoked').lastInsertRowid;
  const yunye = mk('yunye', '云烨用户', -12815617);
  const zhang = mk('zhang', '张宇航', -8631041);
  const mama = mk('mama', '妈妈', -35789);
  const chen = mk('chenchen', '陈晨', -1082740);

  const gc = q.insConv.run('group', '云烨 团队', yunye, -12815617, t - 3600e3).lastInsertRowid;
  [yunye, zhang, chen].forEach(u => q.insMember.run(gc, u));
  const p1 = q.insConv.run('p2p', '张宇航', yunye, -8631041, t - 7200e3).lastInsertRowid;
  q.insMember.run(p1, yunye); q.insMember.run(p1, zhang);
  const p2 = q.insConv.run('p2p', '妈妈', yunye, -35789, t - 8600e3).lastInsertRowid;
  q.insMember.run(p2, yunye); q.insMember.run(p2, mama);

  const send = (conv, from, body, at, kind) => q.insMsg.run(conv, from, kind || 'text', body, null, at);
  send(gc, chen, '各位早，今天构建我看过了', t - 3000e3);
  send(gc, yunye, '好，那我先测一轮新版本', t - 2900e3);
  send(gc, zhang, '云烨 1.7.0 已经推到线上了，手机能直接更新', t - 600e3);
  send(p1, zhang, '那个 aapt2 报错你遇到了吗', t - 5000e3);
  send(p1, yunye, '遇到了，版本不对，换成 35.0.0 就好了', t - 4900e3);
  send(p1, zhang, '收到，我看下代码再回你', t - 800e3);
  send(p2, mama, '晚上回来吃饭吗', t - 1200e3);
  q.setRead.run(gc, yunye, 0); q.setRead.run(p1, yunye, 0); q.setRead.run(p2, yunye, 0);
  console.log('[seed] 已创建演示账号 yunye/zhang/mama/chenchen（口令见环境变量 SEED_PASS 或 data/.seedpass）');
};
seed();

/* 唯一管理员令牌初始化：全系统仅一个 admin 角色账号。
   令牌优先取环境变量 ADMIN_TOKEN；未配置时用占位值 N2YJ7fng8kYmTYcXPYWK，
   待管理员正式令牌确认后通过环境变量下发或在此替换。 */
const ADMIN_TOKEN = String(process.env.ADMIN_TOKEN || 'N2YJ7fng8kYmTYcXPYWK').trim();
const ensureAdmin = () => {
  const existAdmin = db.prepare("SELECT id FROM users WHERE role='admin' LIMIT 1").get();
  if (existAdmin) return;
  const acc = 'admin';
  const nick = '管理员';
  const t = now();
  const uid = q.insUser.run(acc, '', nick, -12815617, t, 'admin', ADMIN_TOKEN, 'active').lastInsertRowid;
  console.log('[seed] 已初始化唯一管理员账号 admin（登录令牌见环境变量 ADMIN_TOKEN 或占位值）');
};
ensureAdmin();

/* ---------------- HTTP ---------------- */
const app = express();
app.use(express.json({ limit: '256kb' }));
app.use((req, res, next) => {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('X-XSS-Protection', '0');
  next();
});

const wrap = (fn) => (req, res) => {
  try { fn(req, res); } catch (e) {
    console.error('[500]', e && e.stack || e);
    // 生产环境不把内部 SQL/路径/栈明细回给前端，明细只落服务端日志
    res.status(500).json({ error: 'server' });
  }
};

const auth = (req) => {
  const h = req.headers.authorization || '';
  const t = h.startsWith('Bearer ') ? h.slice(7) : (req.query.t || '');
  if (!t) return null;
  const s = q.sess.get(t);
  if (!s) return null;
  // 活跃续期：节流到 60 秒一次，只为「登录设备」页能显示最后活跃时间
  const ts = now();
  const seen = s.seen_at || s.created_at || 0;
  if (ts - seen > SESS_TTL) {           // 超期会话直接失效，不再续期
    try { db.prepare('DELETE FROM sessions WHERE token=?').run(t); } catch (e) {}
    return null;
  }
  if (ts - seen > 60000) {
    try { db.prepare('UPDATE sessions SET seen_at=? WHERE token=?').run(ts, t); } catch (e) {}
  }
  return { token: t, uid: s.uid, nickname: s.nickname, account: s.account, color: s.color, role: s.role || 'user', loginToken: s.login_token || '', since: s.created_at, seen };
};

const need = (req, res) => {
  const u = auth(req);
  if (!u) {
    // 区分「没带 token」与「token 已失效」：客户端据此给出不同提示，不再一律说“已被清除”
    const hasTok = !!(req.headers.authorization || req.query.t);
    res.status(401).json({ error: 'unauthorized', reason: hasTok ? 'session-not-found' : 'no-token' });
    return null;
  }
  return u;
};

/** 管理员鉴权：在登录态基础上要求 role=admin。 */
const needAdmin = (req, res) => {
  const u = need(req, res);
  if (!u) return null;
  if (u.role !== 'admin') {
    res.status(403).json({ error: 'forbidden', hint: '仅管理员可用' });
    return null;
  }
  return u;
};

app.get('/api/health', (req, res) => res.json({ ok: true, time: now(), users: db.prepare('SELECT COUNT(*) n FROM users').get().n }));

app.post('/api/register', wrap((req, res) => {
  if (hitLimit('reg:' + clientIp(req), 5, 10 * 60 * 1000)) return tooMany(res, 600);
  const invite = String(req.body.invite || '').trim();
  const nickname = String(req.body.nickname || '').trim().replace(/\s+/g, ' ').slice(0, 20) || '云烨用户';
  if (!invite) return res.status(400).json({ error: 'bad-invite', hint: '请输入准入口令' });
  const code = q.inviteByCode.get(invite);
  if (!code) return res.status(400).json({ error: 'bad-invite', hint: '准入口令无效' });
  if (code.status !== 'unused') return res.status(409).json({ error: 'invite-used', hint: '该口令已被使用' });
  if (now() > code.expires_at) return res.status(400).json({ error: 'invite-expired', hint: '口令已过期，请联系管理员重新发放' });
  const colors = [-12815617, -8631041, -35789, -1082740, -6717517, -15331981];
  const color = colors[Math.abs(nickname.split('').reduce((a, c) => a + c.charCodeAt(0), 0)) % colors.length];
  const tx = db.transaction(() => {
    const account = 'U' + randStr(8).toUpperCase();
    const loginToken = genLoginToken();
    const uid = q.insUser.run(account, '', nickname, color, now(), code.role, loginToken, 'active').lastInsertRowid;
    db.prepare('INSERT OR IGNORE INTO wallet(uid,balance) VALUES(?,100000)').run(uid);
    db.prepare("UPDATE invite_codes SET status='used', used_by=?, used_at=? WHERE id=?").run(uid, now(), code.id);
    const sess = token();
    q.insSess.run(sess, uid, now());
    return { uid, account, loginToken, sess };
  });
  const r = tx();
  saveDev(r.sess, req);
  db.prepare('UPDATE users SET last_ip=?, last_dev=?, last_at=? WHERE id=?')
    .run(clientIp(req), String(req.body.device || '').slice(0, 48), now(), r.uid);
  res.json({ loginToken: r.loginToken, token: r.sess, user: { id: Number(r.uid), account: r.account, nickname, color, role: code.role } });
}));

app.post('/api/login', wrap((req, res) => {
  const loginToken = String(req.body.token || '').trim();
  if (hitLimit('login-ip:' + clientIp(req), 60, 10 * 60 * 1000)) return tooMany(res, 600);
  if (hitLimit('login-tok:' + loginToken, 15, 10 * 60 * 1000)) return tooMany(res, 600);
  if (!loginToken) return res.status(401).json({ error: 'bad-credential', hint: '请输入登录令牌' });
  const u = q.byLoginToken.get(loginToken);
  if (!u) return res.status(401).json({ error: 'bad-credential', hint: '令牌无效或已注销' });
  const ip = clientIp(req);
  const dev = String(req.body.device || '').trim().slice(0, 48);
  const relocated = !!(u.last_ip && u.last_ip !== ip);
  // 重复登录：踢掉该账号其它在线会话，并通知旧端下线
  kickOtherSessions(u.id);
  const sess = token();
  q.insSess.run(sess, u.id, now());
  saveDev(sess, req);
  db.prepare('UPDATE users SET last_ip=?, last_dev=?, last_at=? WHERE id=?').run(ip, dev, now(), u.id);
  res.json({ token: sess, user: { id: u.id, account: u.account, nickname: u.nickname, color: u.color, role: u.role }, relocated });
}));

app.post('/api/logout', wrap((req, res) => {
  const u = auth(req); if (u) q.delSess.run(u.token);
  res.json({ ok: true });
}));

/** 注销当前长期令牌（账号与数据保留）：令牌作废、清空该账号全部会话。 */
app.post('/api/me/revoke-token', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  db.prepare("UPDATE users SET login_token=NULL, token_status='revoked' WHERE id=?").run(u.uid);
  db.prepare('DELETE FROM sessions WHERE uid=?').run(u.uid);
  kickOtherSessions(u.uid);
  res.json({ ok: true });
}));

/* ---------------- 管理员后台（仅 role=admin） ---------------- */

/** 统计：累计注册人数 + 当前在线人数（活跃会话去重 uid）。 */
app.get('/api/admin/stats', wrap((req, res) => {
  const me = needAdmin(req, res); if (!me) return;
  const registered = db.prepare('SELECT COUNT(*) n FROM users').get().n;
  const online = db.prepare('SELECT COUNT(DISTINCT uid) n FROM sessions').get().n;
  res.json({ registered, online });
}));

/** 发放一次性准入口令：24 小时有效；管理员令牌唯一，口令只发普通用户。 */
app.post('/api/admin/invite', wrap((req, res) => {
  const me = needAdmin(req, res); if (!me) return;
  const code = genInviteCode();
  const expiresAt = now() + INVITE_TTL;
  q.insInvite.run(code, 'user', expiresAt, now());
  res.json({ code, expiresAt, ttl: INVITE_TTL });
}));

/** 为指定用户补发新令牌：旧令牌直接作废，清空旧会话并踢下线。 */
app.post('/api/admin/issue-token', wrap((req, res) => {
  const me = needAdmin(req, res); if (!me) return;
  const uid = Number(req.body.uid || 0);
  const row = uid > 0 ? q.uid.get(uid) : null;
  if (!row) return res.status(404).json({ error: 'no-user', hint: '找不到该用户' });
  const loginToken = genLoginToken();
  db.prepare("UPDATE users SET login_token=?, token_status='active' WHERE id=?").run(loginToken, row.id);
  db.prepare('DELETE FROM sessions WHERE uid=?').run(row.id);
  kickOtherSessions(row.id);
  res.json({ loginToken, user: { id: row.id, account: row.account, nickname: row.nickname, color: row.color, role: row.role } });
}));

app.get('/api/conversations', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const convs = q.convs.all(u.uid);
  const ids = convs.map(c => c.id);
  if (ids.length === 0) { res.json({ conversations: [], maxId: 0 }); return; }
  const ph = ids.map(() => '?').join(',');
  // 批量取每会话最后一条消息、已读位、成员、最后发送者昵称，消除循环内逐条单查
  const lastRows = db.prepare(`SELECT m.* FROM messages m JOIN (
      SELECT conv, MAX(id) mid FROM messages WHERE conv IN (${ph}) GROUP BY conv) x
    ON x.conv=m.conv AND x.mid=m.id`).all(...ids);
  const lastMap = {}; for (const m of lastRows) lastMap[m.conv] = m;
  const readRows = db.prepare(`SELECT conv, last_id FROM reads WHERE uid=? AND conv IN (${ph})`).all(u.uid, ...ids);
  const readMap = {}; for (const r of readRows) readMap[r.conv] = r.last_id;
  const memRows = db.prepare(`SELECT u.id,u.account,u.nickname,u.color,m.conv FROM users u
      JOIN conv_members m ON m.uid=u.id WHERE m.conv IN (${ph})`).all(...ids);
  const memMap = {}; for (const m of memRows) (memMap[m.conv] = memMap[m.conv] || []).push(m);
  const senderIds = [...new Set(lastRows.map(m => m.sender))];
  const nickMap = {};
  if (senderIds.length) {
    const sp = senderIds.map(() => '?').join(',');
    for (const us of db.prepare(`SELECT id, nickname FROM users WHERE id IN (${sp})`).all(...senderIds)) nickMap[us.id] = us.nickname;
  }
  const meMention = '%@' + escLike(u.nickname || '') + '%';
  const list = convs.map(c => {
    const last = lastMap[c.id] || null;
    const readId = readMap[c.id] || 0;
    const unread = last ? q.unread.get(c.id, readId, u.uid).n : 0;
    const atMe = unread > 0 ? q.atMe.get(c.id, readId, u.uid, meMention).n : 0;
    const fromNick = last ? (nickMap[last.sender] || '') : '';
    const members = c.type === 'group' ? (memMap[c.id] || []) : [];
    return {
      id: c.id, type: c.type, name: c.name, color: c.color, group: c.type === 'group',
      last: last ? { id: last.id, body: last.body, from: last.sender, fromNick, at: last.created_at, mine: last.sender === u.uid } : null,
      unread, atMe, readId, lastId: last ? last.id : 0,
      members: members.map(m => ({ id: m.id, name: m.nickname, account: m.account, color: m.color })),
    };
  });
  list.sort((a, b) => ((b.last && b.last.id) || 0) - ((a.last && a.last.id) || 0));
  res.json({ conversations: list, maxId: list.reduce((m, c) => Math.max(m, c.lastId), 0) });
}));

app.get('/api/messages', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.query.conv);
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  const before = Number(req.query.before) || Number.MAX_SAFE_INTEGER;
  const limit = Math.min(Number(req.query.limit) || 40, 100);
  const rows = q.msgs.all(conv, before, limit).reverse();
  res.json({ messages: rows.map(m => shape(m, u.uid)), hasMore: rows.length === limit });
}));

app.get('/api/poll', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const since = Number(req.query.since) || 0;
  const deliver = () => {
    const rows = q.recent.all(u.uid, since);
    return rows.map(m => shape(m, u.uid));
  };
  const first = deliver();
  if (first.length) return res.json({ messages: first });
  // 挂起等待新消息，最多 25 秒
  const waiter = { uid: u.uid, since, res };
  waiters.push(waiter);
  const timer = setTimeout(() => {
    const i = waiters.indexOf(waiter);
    if (i >= 0) waiters.splice(i, 1);
    res.json({ messages: [] });
  }, 25000);
  waiter.timer = timer;
}));

app.post('/api/messages', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const body = String(req.body.body || '').trim();
  const kind = ['text', 'image', 'file', 'voice', 'pat'].includes(String(req.body.kind)) ? String(req.body.kind) : 'text';
  const media = req.body.media || {};
  const clientId = req.body.clientId ? String(req.body.clientId) : null;
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  // 群禁言强制生效：禁言期内不允许发言（p2p 会话不设禁言）
  const mt = db.prepare('SELECT mute_until FROM conv_members WHERE conv=? AND uid=?').get(conv, u.uid);
  if (mt && mt.mute_until && mt.mute_until > now()) return res.status(403).json({ error: 'muted', hint: '你已被禁言，暂时无法发言' });
  if (!body && kind === 'text') return res.status(400).json({ error: 'empty' });
  if (body.length > 4000) return res.status(413).json({ error: 'too-long' });
  const needMedia = kind === 'image' || kind === 'file' || kind === 'voice';
  if (needMedia && !media.url) return res.status(400).json({ error: 'no-media' });
  if (needMedia && !isOwnMedia(media.url)) return res.status(400).json({ error: 'bad-media', hint: '媒体链接必须来自本站' });
  if (clientId) {
    const dup = db.prepare('SELECT * FROM messages WHERE sender=? AND client_id=?').get(u.uid, clientId);
    if (dup) return res.json({ message: shape(dup, u.uid), duplicate: true });
  }
  const id = db.prepare(`INSERT INTO messages(conv,sender,kind,body,client_id,created_at,media_url,media_name,media_size,media_dur)
      VALUES(?,?,?,?,?,?,?,?,?,?)`).run(conv, u.uid, kind, body, clientId, now(),
      needMedia ? String(media.url) : null,
      needMedia ? String(media.name || '') : null,
      needMedia ? Number(media.size || 0) : 0,
      Number(media.dur || 0)).lastInsertRowid;
  const cur = q.getRead.get(conv, u.uid);
  q.setRead.run(conv, u.uid, Math.max(cur ? cur.last_id : 0, Number(id)));
  const msg = shape(q.msgById.get(id), u.uid);
  wake();
  res.json({ message: msg });
}));

app.post('/api/read', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const lastId = Number(req.body.lastId) || 0;
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  const cur = q.getRead.get(conv, u.uid);
  q.setRead.run(conv, u.uid, Math.max(lastId, cur ? cur.last_id : 0));
  pushToConv(conv, u.uid, { type: 'read', conv, uid: u.uid, lastId });
  wake();
  res.json({ ok: true });
}));

app.post('/api/typing', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  db.prepare('INSERT INTO typing(conv,uid,at) VALUES(?,?,?) ON CONFLICT(conv,uid) DO UPDATE SET at=excluded.at')
    .run(conv, u.uid, now());
  pushToConv(conv, u.uid, { type: 'typing', conv, uid: u.uid, active: true });
  res.json({ ok: true });
}));

app.get('/api/typing', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.query.conv);
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  const rows = db.prepare('SELECT uid,at FROM typing WHERE conv=? AND at>?').all(conv, now() - 8000);
  res.json({ items: rows.filter(r => r.uid !== u.uid).map(r => r.uid) });
}));

app.get('/api/reads', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.query.conv);
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  const rows = db.prepare('SELECT uid,last_id FROM reads WHERE conv=?').all(conv);
  res.json({ items: rows.filter(r => r.uid !== u.uid).map(r => ({ uid: r.uid, lastId: r.last_id })) });
}));

app.get('/api/users', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const s = '%' + escLike(String(req.query.q || '').trim()) + '%';
  res.json({ users: q.searchUser.all(s, s).filter(x => x.id !== u.uid).map(x => ({ id: x.id, account: x.account, name: x.nickname, color: x.color })) });
}));

app.post('/api/direct', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const to = Number(req.body.to);
  const peer = q.uid.get(to);
  if (!peer) return res.status(404).json({ error: 'no-user' });
  const exist = q.findDirect.get(u.uid, to);
  if (exist) return res.json({ conv: exist.id });
  const id = q.insConv.run('p2p', peer.nickname, u.uid, peer.color, now()).lastInsertRowid;
  q.insMember.run(id, u.uid); q.insMember.run(id, to);
  res.json({ conv: Number(id) });
}));

/* ---------------- 文件上传 ---------------- */
// 只允许常见的图片/音频/文档类型，避免把可执行文件、脚本、网页当附件传上来
const UPLOAD_EXT = new Set(['jpg','jpeg','png','gif','webp','bmp','heic',
  'mp3','m4a','amr','aac','wav','ogg','opus','mp4','mov',
  'txt','pdf','doc','docx','xls','xlsx','ppt','pptx','zip','rar','7z']);
/** 按文件头魔数核对类型，避免改后缀绕过白名单；无法可靠嗅探的格式（txt/部分音频）放行。 */
const sniffMagic = (buf, ext) => {
  if (!buf || buf.length < 4) return false;
  const h = (off, bytes) => bytes.every((b, i) => buf[off + i] === b);
  switch (ext) {
    case 'jpg': case 'jpeg': return buf[0] === 0xFF && buf[1] === 0xD8 && buf[2] === 0xFF;
    case 'png': return h(0, [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);
    case 'gif': return h(0, [0x47, 0x49, 0x46, 0x38]);
    case 'bmp': return buf[0] === 0x42 && buf[1] === 0x4D;
    case 'webp': return h(0, [0x52, 0x49, 0x46, 0x46]) && h(8, [0x57, 0x45, 0x42, 0x50]);
    case 'mp3': return (h(0, [0x49, 0x44, 0x33])) || (buf[0] === 0xFF && (buf[1] & 0xE0) === 0xE0);
    case 'mp4': case 'mov': return buf.length >= 12 && h(4, [0x66, 0x74, 0x79, 0x70]);
    case 'pdf': return h(0, [0x25, 0x50, 0x44, 0x46]);
    case 'zip': case 'docx': case 'xlsx': case 'pptx': return h(0, [0x50, 0x4B, 0x03, 0x04]);
    case 'rar': return h(0, [0x52, 0x61, 0x72, 0x21]);
    case '7z': return h(0, [0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C]);
    case 'doc': case 'xls': case 'ppt': return h(0, [0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1]);
    default: return true; // txt / heic / amr / m4a / aac / wav / ogg / opus 不做严格嗅探
  }
};
app.post('/api/upload', express.raw({ type: '*/*', limit: '30mb' }), wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  if (hitLimit('up:' + u.uid, 60, 10 * 60 * 1000)) return tooMany(res, 600);
  const kind = String(req.query.kind || 'file');
  const name = String(req.query.name || 'file');
  const buf = req.body;
  if (!buf || !buf.length) return res.status(400).json({ error: 'empty' });
  if (buf.length > 25 * 1024 * 1024) return res.status(413).json({ error: 'too-large', hint: '单个文件不能超过 25MB' });
  const rawExt = name.includes('.') ? name.split('.').pop().toLowerCase() : 'bin';
  const ext = rawExt.replace(/[^a-z0-9]/g, '').slice(0, 8) || 'bin';
  if (!UPLOAD_EXT.has(ext)) return res.status(415).json({ error: 'bad-type', hint: '不支持该文件类型：' + ext });
  if (!sniffMagic(buf, ext)) return res.status(415).json({ error: 'bad-magic', hint: '文件内容与类型不符：' + ext });
  const fn = `${Date.now()}-${crypto.randomBytes(6).toString('hex')}.${ext}`;
  fs.writeFileSync(path.join(FILES_DIR, fn), buf);
  // 归属会话必须是本人所在会话，否则不挂 conv（避免把文件挂到他人会话放大可见范围）
  let conv = Number(req.query.conv) || null;
  if (conv && !q.member.get(conv, u.uid)) conv = null;
  try { db.prepare('INSERT OR REPLACE INTO files(fn,uid,conv,at) VALUES(?,?,?,?)').run(fn, u.uid, conv, now()); } catch (e) {}
  res.json({ url: `/yunye/files/${fn}`, name, size: buf.length, kind });
}));

/* 文件下载：必须登录，且只放行「本人上传」或「该会话成员」；老文件按消息引用回查归属。 */
app.get('/api/file/:fn', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const fn = String(req.params.fn || '').replace(/[^A-Za-z0-9._-]/g, '');
  if (!fn || fn.includes('..')) return res.status(400).json({ error: 'bad-name' });
  const rec = db.prepare('SELECT * FROM files WHERE fn=?').get(fn);
  // 动态图片在 moments 表里引用，不属于任何会话；登录用户即可看，否则自己发的动态也 403
  const inMoment = !!db.prepare('SELECT 1 FROM moments WHERE img LIKE ? OR imgs LIKE ?')
    .get('%' + fn + '%', '%' + fn + '%');
  let allowed = false;
  if (rec) {
    if (rec.uid === u.uid) allowed = true;
    else if (rec.conv && q.member.get(rec.conv, u.uid)) allowed = true;
    else if (inMoment) allowed = true;
    else {
      const refs = db.prepare('SELECT conv FROM messages WHERE media_url LIKE ?').all('%' + fn + '%');
      allowed = refs.some(r => q.member.get(r.conv, u.uid));
    }
  } else {
    const refs = db.prepare('SELECT conv FROM messages WHERE media_url LIKE ?').all('%' + fn + '%');
    allowed = inMoment || refs.some(r => q.member.get(r.conv, u.uid));
  }
  if (!allowed) return res.status(403).json({ error: 'forbidden', hint: '无权访问该文件' });
  const p = path.join(FILES_DIR, fn);
  if (!fs.existsSync(p)) return res.status(404).json({ error: 'not-found' });
  res.setHeader('Cache-Control', 'private, max-age=604800');
  res.sendFile(p);
}));

/* ---------------- 好友 ---------------- */
app.post('/api/friends/request', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const to = Number(req.body.to);
  const peer = q.uid.get(to);
  if (!peer) return res.status(404).json({ error: 'no-user' });
  if (to === u.uid) return res.status(400).json({ error: 'self', hint: '不能加自己为好友' });
  const rel = db.prepare('SELECT * FROM friendships WHERE (a=? AND b=?) OR (a=? AND b=?)').get(u.uid, to, to, u.uid);
  if (rel && rel.status === 'accepted') return res.json({ ok: true, already: true });
  if (rel && rel.status === 'pending' && rel.a === to) {
    // 对方先申请过我，直接互加
    db.prepare("UPDATE friendships SET status='accepted' WHERE a=? AND b=?").run(to, u.uid);
    db.prepare('DELETE FROM friendships WHERE a=? AND b=?').run(u.uid, to);
    return res.json({ ok: true, mutual: true });
  }
  db.prepare("INSERT OR REPLACE INTO friendships(a,b,status,created_at) VALUES(?,?,'pending',?)").run(u.uid, to, now());
  res.json({ ok: true, pending: true });
}));

app.get('/api/friends/requests', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const rows = db.prepare(`SELECT f.a AS from_uid, f.created_at AS at, x.nickname AS name, x.account, x.color
      FROM friendships f JOIN users x ON x.id=f.a WHERE f.b=? AND f.status='pending' ORDER BY f.created_at DESC`).all(u.uid);
  res.json({ requests: rows.map(r => ({ from: r.from_uid, name: r.name, account: r.account, color: r.color, at: r.at })) });
}));

app.post('/api/friends/accept', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const from = Number(req.body.from);
  const r = db.prepare('SELECT * FROM friendships WHERE a=? AND b=? AND status=?').get(from, u.uid, 'pending');
  if (!r) return res.status(404).json({ error: 'no-request' });
  db.prepare("UPDATE friendships SET status='accepted' WHERE a=? AND b=?").run(from, u.uid);
  db.prepare('DELETE FROM friendships WHERE a=? AND b=?').run(u.uid, from);
  res.json({ ok: true });
}));

app.post('/api/friends/remove', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const uid = Number(req.body.uid);
  db.prepare('DELETE FROM friendships WHERE (a=? AND b=?) OR (a=? AND b=?)').run(u.uid, uid, uid, u.uid);
  res.json({ ok: true });
}));

/* ---------------- 群管理 ---------------- */
app.post('/api/groups', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const name = String(req.body.name || '').trim() || '新群聊';
  if (name.length > 30) return res.status(400).json({ error: 'name-long' });
  const members = Array.isArray(req.body.members) ? req.body.members.map(Number).filter(x => q.uid.get(x)) : [];
  const id = q.insConv.run('group', name, u.uid, -12815617, now()).lastInsertRowid;
  q.insMember.run(id, u.uid);
  for (const m of members) if (m !== u.uid) q.insMember.run(id, m);
  const names = members.filter(m => m !== u.uid).map(m => q.uid.get(m).nickname);
  if (names.length) db.prepare('INSERT INTO messages(conv,sender,kind,body,created_at) VALUES(?,?,?,?,?)')
    .run(id, u.uid, 'text', `「${u.nickname}」创建了群聊，${names.join('、')} 加入`, now());
  wake();
  res.json({ conv: Number(id) });
}));

app.get('/api/groups', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const id = Number(req.query.conv);
  if (!q.member.get(id, u.uid)) return res.status(403).json({ error: 'not-member' });
  const c = q.conv.get(id);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  res.json({ id: c.id, name: c.name, owner: c.owner, announce: c.announce || '', type: c.type,
            members: q.members.all(id).map(m => ({ id: m.id, name: m.nickname, account: m.account, color: m.color, muted: (db.prepare("SELECT mute_until FROM conv_members WHERE conv=? AND uid=?").get(id, m.id) || {}).mute_until || 0 })) });
}));

app.post('/api/groups/invite', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  if (c.owner !== u.uid) return res.status(403).json({ error: 'not-owner', hint: '只有群主能邀请成员' });
  const ids = (Array.isArray(req.body.members) ? req.body.members : []).map(Number).filter(x => q.uid.get(x));
  const added = [];
  for (const m of ids) {
    if (q.member.get(conv, m)) continue;
    q.insMember.run(conv, m);
    added.push(q.uid.get(m).nickname);
  }
  if (added.length) {
    db.prepare('INSERT INTO messages(conv,sender,kind,body,created_at) VALUES(?,?,?,?,?)')
      .run(conv, u.uid, 'text', `${added.map(n => '「' + n + '」').join('、')} 加入群聊`, now());
    wake();
  }
  res.json({ ok: true, added: added.length });
}));

app.post('/api/groups/kick', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const uid = Number(req.body.uid);
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  if (c.owner !== u.uid) return res.status(403).json({ error: 'not-owner', hint: '只有群主能移出成员' });
  if (uid === u.uid) return res.status(400).json({ error: 'self' });
  db.prepare('DELETE FROM conv_members WHERE conv=? AND uid=?').run(conv, uid);
  const peer = q.uid.get(uid);
  if (peer) {
    db.prepare('INSERT INTO messages(conv,sender,kind,body,created_at) VALUES(?,?,?,?,?)')
      .run(conv, u.uid, 'text', `「${peer.nickname}」被移出群聊`, now());
    wake();
  }
  res.json({ ok: true });
}));

app.post('/api/groups/leave', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  db.prepare('DELETE FROM conv_members WHERE conv=? AND uid=?').run(conv, u.uid);
  const left = db.prepare('SELECT COUNT(*) n FROM conv_members WHERE conv=?').get(conv).n;
  if (left === 0) {
    db.prepare('DELETE FROM convs WHERE id=?').run(conv);
    db.prepare('DELETE FROM messages WHERE conv=?').run(conv);
    db.prepare('DELETE FROM reads WHERE conv=?').run(conv);
  } else {
    if (c.owner === u.uid) {
      const next = db.prepare('SELECT uid FROM conv_members WHERE conv=? LIMIT 1').get(conv);
      if (next) db.prepare('UPDATE convs SET owner=? WHERE id=?').run(next.uid, conv);
    }
    db.prepare('INSERT INTO messages(conv,sender,kind,body,created_at) VALUES(?,?,?,?,?)')
      .run(conv, u.uid, 'text', `「${u.nickname}」退出了群聊`, now());
    wake();
  }
  res.json({ ok: true });
}));

app.post('/api/groups/rename', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const name = String(req.body.name || '').trim();
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  if (c.owner !== u.uid) return res.status(403).json({ error: 'not-owner', hint: '只有群主能改群名' });
  if (!name || name.length > 30) return res.status(400).json({ error: 'bad-name' });
  db.prepare('UPDATE convs SET name=? WHERE id=?').run(name, conv);
  db.prepare('INSERT INTO messages(conv,sender,kind,body,created_at) VALUES(?,?,?,?,?)')
    .run(conv, u.uid, 'text', `群名改为「${name}」`, now());
  wake();
  res.json({ ok: true });
}));

app.post('/api/groups/announce', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const text = String(req.body.text || '').slice(0, 500);
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  if (c.owner !== u.uid) return res.status(403).json({ error: 'not-owner', hint: '只有群主能修改群公告' });
  db.prepare('UPDATE convs SET announce=? WHERE id=?').run(text, conv);
  res.json({ ok: true });
}));

/* ---------------- 消息撤回 / 搜索 ---------------- */
app.post('/api/messages/recall', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const id = Number(req.body.id);
  const m = q.msgById.get(id);
  if (!m) return res.status(404).json({ error: 'no-msg' });
  if (m.sender !== u.uid) return res.status(403).json({ error: 'not-owner', hint: '只能撤回自己的消息' });
  if (Date.now() - m.created_at > 5 * 60 * 1000) return res.status(400).json({ error: 'too-late', hint: '超过 5 分钟不能撤回' });
  db.prepare("UPDATE messages SET kind='recalled', body='', media_url=NULL, media_name=NULL, media_size=0, media_dur=0 WHERE id=?").run(id);
  pushToConv(m.conv, u.uid, { type: 'recalled', conv: m.conv, id });
  wake();
  res.json({ ok: true });
}));

app.post('/api/messages/edit', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const id = Number(req.body.id);
  const body = String(req.body.body || '').trim();
  const m = q.msgById.get(id);
  if (!m) return res.status(404).json({ error: 'no-msg' });
  if (m.sender !== u.uid) return res.status(403).json({ error: 'not-owner', hint: '只能编辑自己的消息' });
  if (m.kind !== 'text') return res.status(400).json({ error: 'bad-kind', hint: '只能编辑文字消息' });
  if (Date.now() - m.created_at > 5 * 60 * 1000) return res.status(400).json({ error: 'too-late', hint: '超过 5 分钟不能编辑' });
  if (!body) return res.status(400).json({ error: 'empty' });
  if (body.length > 4000) return res.status(413).json({ error: 'too-long' });
  db.prepare('UPDATE messages SET body=?, edited_at=? WHERE id=?').run(body, now(), id);
  pushToConv(m.conv, u.uid, { type: 'edited', conv: m.conv, id, body });
  wake();
  res.json({ message: shape(q.msgById.get(id), u.uid) });
}));

app.get('/api/search', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const kw = String(req.query.q || '').trim();
  if (!kw) return res.json({ messages: [] });
  const rows = db.prepare(`SELECT m.* FROM messages m JOIN conv_members cm ON cm.conv=m.conv AND cm.uid=?
      WHERE m.kind!='recalled' AND m.body LIKE ? ESCAPE '\\' ORDER BY m.id DESC LIMIT 50`).all(u.uid, '%' + escLike(kw) + '%');
  res.json({ messages: rows.map(m => shape(m, u.uid)) });
}));

/* ---------------- 会话偏好：置顶/免打扰/清空 ---------------- */
addCol('conv_members', 'pinned', 'INTEGER DEFAULT 0');
addCol('conv_members', 'muted', 'INTEGER DEFAULT 0');

app.post('/api/convs/pref', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  db.prepare('UPDATE conv_members SET pinned=?, muted=? WHERE conv=? AND uid=?').run(
    req.body.pinned ? 1 : 0, req.body.muted ? 1 : 0, conv, u.uid);
  res.json({ ok: true });
}));

app.post('/api/convs/clear', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  const c = q.conv.get(conv);
  // 群聊里清空不能删掉别人的消息，这类操作只能在本人本机做
  if (c && c.type === 'group') {
    q.setRead.run(conv, u.uid, db.prepare('SELECT COALESCE(MAX(id),0) m FROM messages WHERE conv=?').get(conv).m);
    return res.json({ ok: true, scope: 'local-only', hint: '群聊只在服务端标记已读，历史消息需要在本机清理' });
  }
  db.prepare('DELETE FROM messages WHERE conv=?').run(conv);
  db.prepare('UPDATE reads SET last_id=0 WHERE conv=?').run(conv);
  wake();
  res.json({ ok: true, scope: 'conv' });
}));

/* ---------------- 好友备注 / 分组 / 黑名单 ---------------- */
addCol('friendships', 'remark', 'TEXT');
addCol('friendships', 'grp', 'TEXT');
addCol('friendships', 'blocked', 'INTEGER DEFAULT 0');

app.get('/api/friends', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const rows = db.prepare(`SELECT x.id, x.account, x.nickname AS name, x.color, f.remark, f.grp, f.blocked
      FROM friendships f JOIN users x ON x.id = (CASE WHEN f.a=? THEN f.b ELSE f.a END)
      WHERE (f.a=? OR f.b=?) AND f.status='accepted' GROUP BY x.id`).all(u.uid, u.uid, u.uid);
  const pending = db.prepare("SELECT COUNT(*) n FROM friendships WHERE b=? AND status='pending'").get(u.uid).n;
  res.json({ friends: rows.map(r => ({ id: r.id, account: r.account, name: r.name, color: r.color,
      remark: r.remark || '', grp: r.grp || '', blocked: r.blocked ? 1 : 0 })), pending });
}));

app.post('/api/friends/remark', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const uid = Number(req.body.uid);
  const remark = String(req.body.remark || '').slice(0, 20);
  const grp = String(req.body.grp || '').slice(0, 20);
  const r = db.prepare('SELECT * FROM friendships WHERE (a=? AND b=?) OR (a=? AND b=?)').get(u.uid, uid, uid, u.uid);
  if (!r) return res.status(404).json({ error: 'no-friend' });
  db.prepare('UPDATE friendships SET remark=?, grp=? WHERE a=? AND b=?').run(remark, grp, r.a, r.b);
  res.json({ ok: true });
}));

app.post('/api/friends/block', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const uid = Number(req.body.uid);
  const blocked = req.body.blocked === false ? 0 : 1;
  const r = db.prepare('SELECT * FROM friendships WHERE (a=? AND b=?) OR (a=? AND b=?)').get(u.uid, uid, uid, u.uid);
  if (!r) return res.status(404).json({ error: 'no-friend' });
  db.prepare('UPDATE friendships SET blocked=? WHERE a=? AND b=?').run(blocked, r.a, r.b);
  res.json({ ok: true });
}));

/* ---------------- 群禁言 / 群主转让 ---------------- */
addCol('conv_members', 'mute_until', 'INTEGER DEFAULT 0');

app.get('/api/groups/media', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.query.conv);
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  const kind = String(req.query.kind || 'image');
  const rows = db.prepare(`SELECT id,sender,kind,body,media_url,media_name,media_size,created_at
      FROM messages WHERE conv=? AND kind=? AND media_url IS NOT NULL AND media_url<>''
      ORDER BY id DESC LIMIT 200`).all(conv, kind);
  res.json({ items: rows.map(r => ({ id: r.id, url: r.media_url, name: r.media_name || r.body,
      size: r.media_size || 0, at: r.created_at })) });
}));
app.post('/api/groups/mute', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv), uid = Number(req.body.uid);
  const minutes = Number(req.body.minutes || 0);
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  if (c.owner !== u.uid) return res.status(403).json({ error: 'not-owner', hint: '只有群主能设置禁言' });
  db.prepare('UPDATE conv_members SET mute_until=? WHERE conv=? AND uid=?')
    .run(minutes > 0 ? Date.now() + minutes * 60000 : 0, conv, uid);
  if (minutes > 0) db.prepare('INSERT INTO messages(conv,sender,kind,body,created_at) VALUES(?,?,?,?,?)')
    .run(conv, u.uid, 'text', `「${(q.uid.get(uid) || {}).nickname || uid}」被禁言 ${minutes} 分钟`, now());
  wake();
  res.json({ ok: true });
}));

app.post('/api/groups/transfer', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv), uid = Number(req.body.uid);
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  if (c.owner !== u.uid) return res.status(403).json({ error: 'not-owner' });
  if (!q.member.get(conv, uid)) return res.status(400).json({ error: 'not-member' });
  db.prepare('UPDATE convs SET owner=? WHERE id=?').run(uid, conv);
  db.prepare('INSERT INTO messages(conv,sender,kind,body,created_at) VALUES(?,?,?,?,?)')
    .run(conv, u.uid, 'text', `群主已转让给「${(q.uid.get(uid) || {}).nickname || uid}」`, now());
  wake();
  res.json({ ok: true });
}));

/* ---------------- 动态（朋友圈） ---------------- */
db.exec(`CREATE TABLE IF NOT EXISTS favs(id INTEGER PRIMARY KEY AUTOINCREMENT, uid INTEGER, conv INTEGER,
  sender TEXT, body TEXT, media TEXT, kind TEXT, at INTEGER)`);

db.exec(`CREATE TABLE IF NOT EXISTS moments(id INTEGER PRIMARY KEY AUTOINCREMENT, uid INTEGER,
  body TEXT, img TEXT, created_at INTEGER);
  CREATE TABLE IF NOT EXISTS moment_likes(mid INTEGER, uid INTEGER, PRIMARY KEY(mid,uid));
  CREATE TABLE IF NOT EXISTS moment_comments(id INTEGER PRIMARY KEY AUTOINCREMENT, mid INTEGER,
  uid INTEGER, body TEXT, created_at INTEGER);`);

try { db.exec('ALTER TABLE moments ADD COLUMN imgs TEXT'); } catch (e) { /* 已有该列 */ }

app.post('/api/moments', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const body = String(req.body.body || '').trim();
  const img = req.body.img ? String(req.body.img) : null;
  const imgs = Array.isArray(req.body.imgs) ? req.body.imgs.slice(0, 9).map(String) : null;
  if (body.length > 1000) return res.status(413).json({ error: 'too-long', hint: '动态正文不能超过 1000 字' });
  if (img && !isOwnMedia(img)) return res.status(400).json({ error: 'bad-media', hint: '图片链接必须来自本站' });
  if (imgs && imgs.some(x => !isOwnMedia(x))) return res.status(400).json({ error: 'bad-media', hint: '图片链接必须来自本站' });
  if (!body && !img && !(imgs && imgs.length)) return res.status(400).json({ error: 'empty' });
  const id = db.prepare('INSERT INTO moments(uid,body,img,imgs,created_at) VALUES(?,?,?,?,?)')
    .run(u.uid, body, (imgs && imgs.length ? imgs[0] : img), imgs ? JSON.stringify(imgs) : null, now()).lastInsertRowid;
  res.json({ id: Number(id) });
}));

function momentShapeCached(m, uid, agg) {
  const u = agg.nick[m.uid] || { nickname: '未知', color: -12815617 };
  let imgs = null;
  if (m.imgs) { try { imgs = JSON.parse(m.imgs); } catch (e) { imgs = null; } }
  if ((!imgs || !imgs.length) && m.img) imgs = [m.img];
  return { id: m.id, uid: m.uid, name: u.nickname, color: u.color, body: m.body, img: m.img,
           imgs: imgs,
           at: m.created_at, likes: agg.like[m.id] || 0, liked: agg.mine.has(m.id),
           comments: agg.comment[m.id] || 0, mine: m.uid === uid };
}

/** 好友 uid 列表（只取已接受的关系）。 */
function friendIds(uid) {
  return db.prepare(`SELECT CASE WHEN a=? THEN b ELSE a END AS id FROM friendships
      WHERE (a=? OR b=?) AND status='accepted'`).all(uid, uid, uid).map(r => r.id);
}

/** 动态可见性：本人或好友可见，其余一律不可见。 */
function momentVisible(m, uid, fids) {
  if (!m) return false;
  if (m.uid === uid) return true;
  return fids ? fids.includes(m.uid) : friendIds(uid).includes(m.uid);
}

app.get('/api/moments', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const fids = friendIds(u.uid);
  // 只给本人和好友的动态，不再把全站动态推给任意登录用户
  const visible = [u.uid].concat(fids);
  const rows = db.prepare(`SELECT * FROM moments WHERE uid IN (${visible.map(() => '?').join(',')})
      ORDER BY id DESC LIMIT 50`).all(...visible);
  const ids = rows.map(m => m.id);
  const agg = { like: {}, mine: new Set(), comment: {}, nick: {} };
  if (ids.length) {
    const ph = ids.map(() => '?').join(',');
    for (const r of db.prepare(`SELECT mid, COUNT(*) n FROM moment_likes WHERE mid IN (${ph}) GROUP BY mid`).all(...ids)) agg.like[r.mid] = r.n;
    for (const r of db.prepare(`SELECT mid FROM moment_likes WHERE mid IN (${ph}) AND uid=?`).all(...ids, u.uid)) agg.mine.add(r.mid);
    for (const r of db.prepare(`SELECT mid, COUNT(*) n FROM moment_comments WHERE mid IN (${ph}) GROUP BY mid`).all(...ids)) agg.comment[r.mid] = r.n;
    const authorIds = [...new Set(rows.map(m => m.uid))];
    if (authorIds.length) {
      const ap = authorIds.map(() => '?').join(',');
      for (const us of db.prepare(`SELECT id, nickname, color FROM users WHERE id IN (${ap})`).all(...authorIds)) agg.nick[us.id] = us;
    }
  }
  res.json({ moments: rows.map(m => momentShapeCached(m, u.uid, agg)) });
}));

app.post('/api/moments/like', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const mid = Number(req.body.id);
  const m = db.prepare('SELECT * FROM moments WHERE id=?').get(mid);
  if (!m) return res.status(404).json({ error: 'no-moment' });
  if (!momentVisible(m, u.uid)) return res.status(403).json({ error: 'not-visible' });
  const has = db.prepare('SELECT 1 x FROM moment_likes WHERE mid=? AND uid=?').get(mid, u.uid);
  if (has) db.prepare('DELETE FROM moment_likes WHERE mid=? AND uid=?').run(mid, u.uid);
  else db.prepare('INSERT INTO moment_likes(mid,uid) VALUES(?,?)').run(mid, u.uid);
  res.json({ ok: true, liked: !has });
}));

app.post('/api/moments/comment', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const mid = Number(req.body.id);
  const body = String(req.body.body || '').trim();
  if (!body) return res.status(400).json({ error: 'empty' });
  const m = db.prepare('SELECT * FROM moments WHERE id=?').get(mid);
  if (!m) return res.status(404).json({ error: 'no-moment' });
  if (!momentVisible(m, u.uid)) return res.status(403).json({ error: 'not-visible' });
  db.prepare('INSERT INTO moment_comments(mid,uid,body,created_at) VALUES(?,?,?,?)').run(mid, u.uid, body.slice(0, 500), now());
  res.json({ ok: true });
}));

/* 删除自己的动态：连带点赞与评论一起清掉 */
app.delete('/api/moments/:id', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const mid = Number(req.params.id);
  const m = db.prepare('SELECT * FROM moments WHERE id=?').get(mid);
  if (!m) return res.status(404).json({ error: 'no-moment' });
  if (m.uid !== u.uid) return res.status(403).json({ error: 'not-owner' });
  db.prepare('DELETE FROM moment_likes WHERE mid=?').run(mid);
  db.prepare('DELETE FROM moment_comments WHERE mid=?').run(mid);
  db.prepare('DELETE FROM moments WHERE id=?').run(mid);
  res.json({ ok: true });
}));

app.get('/api/moments/comments', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const mid = Number(req.query.id);
  const m = db.prepare('SELECT * FROM moments WHERE id=?').get(mid);
  if (!m) return res.status(404).json({ error: 'no-moment' });
  if (!momentVisible(m, u.uid)) return res.status(403).json({ error: 'not-visible' });
  const rows = db.prepare('SELECT c.*, x.nickname AS name FROM moment_comments c JOIN users x ON x.id=c.uid WHERE mid=? ORDER BY c.id ASC').all(mid);
  res.json({ comments: rows.map(r => ({ name: r.name, body: r.body, at: r.created_at, mine: r.uid === u.uid })) });
}));

/* ---------------- 个人资料：昵称/头像/密码，多设备登录 ---------------- */
addCol('users', 'avatar', 'TEXT');

/* ---------------- 收藏（云端同步） ---------------- */

app.post('/api/favs', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const b = req.body || {};
  db.prepare('INSERT INTO favs(uid,conv,sender,body,media,kind,at) VALUES(?,?,?,?,?,?,?)')
    .run(u.uid, b.conv || 0, b.sender || '', b.body || '', b.media || '', b.kind || '', b.at || now());
  res.json({ ok: true });
}));

app.get('/api/favs', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const rows = db.prepare('SELECT conv,sender,body,media,kind,at FROM favs WHERE uid=? ORDER BY id DESC LIMIT 300').all(u.uid);
  res.json({ items: rows.map(r => ({ conv: r.conv, sender: r.sender, body: r.body, media: r.media, kind: r.kind, at: r.at })) });
}));

app.post('/api/favs/clear', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  db.prepare('DELETE FROM favs WHERE uid=?').run(u.uid);
  res.json({ ok: true });
}));

app.get('/api/me', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const row = q.uid.get(u.uid);
  res.json({ user: { id: row.id, account: row.account, nickname: row.nickname, color: row.color, avatar: row.avatar || '', role: row.role || 'user' } });
}));

app.post('/api/me/profile', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const nick = req.body.nickname == null ? null : String(req.body.nickname).trim().replace(/\s+/g, ' ').slice(0, 20);
  const avatar = req.body.avatar == null ? null : String(req.body.avatar);
  if (avatar !== null && !isOwnMedia(avatar)) return res.status(400).json({ error: 'bad-media', hint: '头像链接必须来自本站' });
  if (nick !== null) {
    if (!nick) return res.status(400).json({ error: 'bad-name' });
    db.prepare('UPDATE users SET nickname=? WHERE id=?').run(nick, u.uid);
  }
  if (avatar !== null) db.prepare('UPDATE users SET avatar=? WHERE id=?').run(avatar, u.uid);
  wake();
  res.json({ ok: true });
}));

app.get('/api/sessions', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const rows = db.prepare('SELECT token, created_at, seen_at, dev FROM sessions WHERE uid=? ORDER BY created_at DESC').all(u.uid);
  res.json({ sessions: rows.map(r => ({ token: r.token.slice(0, 8), dev: r.dev || '', at: r.created_at, seen: r.seen_at || r.created_at, current: r.token === u.token ? 1 : 0, full: r.token })) });
}));

/** 登录态自检：客户端启动或 401 后调用，用来区分“会话不存在”和“没带 token”。 */
app.get('/api/session/state', wrap((req, res) => {
  const u = auth(req);
  if (!u) return res.status(401).json({ error: 'unauthorized', reason: 'session-not-found' });
  res.json({ ok: true, token: u.token.slice(0, 8), since: u.since, seen: u.seen });
}));

app.post('/api/sessions/kick', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const tok = String(req.body.token || '');
  if (tok === u.token) return res.status(400).json({ error: 'self', hint: '不能踢掉当前设备' });
  db.prepare('DELETE FROM sessions WHERE uid=? AND token=?').run(u.uid, tok);
  res.json({ ok: true });
}));

/* ---------------- 崩溃上报（写入需登录 token，读取需管理员 Key） ---------------- */
db.exec(`CREATE TABLE IF NOT EXISTS wallet(uid INTEGER PRIMARY KEY, balance INTEGER NOT NULL DEFAULT 0);`);
db.exec(`CREATE TABLE IF NOT EXISTS transfers(id INTEGER PRIMARY KEY AUTOINCREMENT, msg INTEGER, conv INTEGER,
  from_uid INTEGER, to_uid INTEGER, amount INTEGER, note TEXT, status TEXT NOT NULL DEFAULT 'pending', at INTEGER);`);
db.exec(`INSERT OR IGNORE INTO wallet(uid,balance) SELECT id, 100000 FROM users;`);
db.exec(`CREATE TABLE IF NOT EXISTS redpackets(id INTEGER PRIMARY KEY AUTOINCREMENT, msg INTEGER, conv INTEGER,
  from_uid INTEGER, total INTEGER, count INTEGER, left_count INTEGER, left_amount INTEGER, note TEXT, at INTEGER);`);
db.exec(`CREATE TABLE IF NOT EXISTS redpacket_grabs(rid INTEGER, uid INTEGER, amount INTEGER, at INTEGER, PRIMARY KEY(rid,uid));`);
db.exec(`CREATE TABLE IF NOT EXISTS crashes(
  id INTEGER PRIMARY KEY AUTOINCREMENT, uid INTEGER NOT NULL, file TEXT, text TEXT NOT NULL, at INTEGER NOT NULL);`);

function crashKey() {
  const f = path.join(DATA_DIR, '.crashkey');
  try { return fs.readFileSync(f, 'utf8').trim(); } catch (e) {}
  const k = crypto.randomBytes(24).toString('hex');
  fs.writeFileSync(f, k, { mode: 0o600 });
  return k;
}

app.post('/api/crash', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const text = String(req.body.text || '').slice(0, 8000);
  if (!text) return res.status(400).json({ error: 'empty' });
  db.prepare('INSERT INTO crashes(uid,file,text,at) VALUES(?,?,?,?)')
    .run(u.uid, String(req.body.file || ''), text, Date.now());
  res.json({ ok: true });
}));

app.get('/api/crash/list', wrap((req, res) => {
  if (String(req.get('x-crash-key') || '') !== crashKey()) return res.status(403).json({ error: 'forbidden' });
  const rows = db.prepare('SELECT id,uid,file,text,at FROM crashes ORDER BY id DESC LIMIT 100').all();
  res.json({ crashes: rows });
}));

app.use((err, req, res, next) => { console.error(err); res.status(500).json({ error: 'server' }); });

/* ---------------- 长轮询广播 ---------------- */
const waiters = [];
function shape(m, uid) {
  const u = q.uid.get(m.sender) || { nickname: '未知', color: -12815617 };
  return { id: m.id, conv: m.conv, from: m.sender, fromNick: u.nickname, fromColor: u.color,
           body: m.body, kind: m.kind, at: m.created_at, mine: m.sender === uid,
           mediaUrl: m.media_url || null, mediaName: m.media_name || null,
           mediaSize: m.media_size || 0, mediaDur: m.media_dur || 0,
           edited: m.edited_at != null };
}
function wake() {
  for (const w of waiters.slice()) {
    const rows = q.recent.all(w.uid, w.since);
    if (!rows.length) continue;
    clearTimeout(w.timer);
    const i = waiters.indexOf(w);
    if (i >= 0) waiters.splice(i, 1);
    w.res.json({ messages: rows.map(m => shape(m, w.uid)) });
  }
  // WebSocket 订阅者
  for (const [ws, sess] of sockets) {
    if (ws.readyState !== 1) continue;
    const rows = q.recent.all(sess.uid, sess.since || 0);
    if (!rows.length) continue;
    sess.since = rows[rows.length - 1].id;
    ws.send(JSON.stringify({ type: 'messages', messages: rows.map(m => shape(m, sess.uid)) }));
  }
}

/** 向某会话的其他在线成员推送一条 WS 事件（排除本人）。 */
function pushToConv(conv, excludeUid, obj) {
  let mem;
  try { mem = new Set(q.members.all(conv).map(x => x.id)); } catch (e) { return; }
  const payload = JSON.stringify(obj);
  for (const [ws, sess] of sockets) {
    if (ws.readyState !== 1) continue;
    if (sess.uid === excludeUid) continue;
    if (!mem.has(sess.uid)) continue;
    try { ws.send(payload); } catch (e) {}
  }
}

const server = app.listen(PORT, '127.0.0.1', () => console.log('[yunye-api] listening 127.0.0.1:' + PORT));

/* ---------------- 定时清理：过期会话、陈旧「正在输入」 ---------------- */
const cleanTimer = setInterval(() => {
  try {
    const r1 = db.prepare('DELETE FROM sessions WHERE COALESCE(seen_at, created_at) < ?').run(now() - SESS_TTL);
    const r2 = db.prepare('DELETE FROM typing WHERE at < ?').run(now() - 120000);
    if (r1.changes || r2.changes) console.log('[clean] sessions=' + r1.changes + ' typing=' + r2.changes);
  } catch (e) { console.error('[clean]', e.message); }
}, 3600 * 1000);
if (cleanTimer.unref) cleanTimer.unref();

/* ---------------- 站内零钱：红包 ---------------- */
const rnd = (n) => crypto.randomInt(Math.max(1, n));

app.post('/api/wallet/redpacket', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const total = cents(req.body.amount);
  const count = Math.max(1, Math.min(50, Number(req.body.count || 1)));
  const note = String(req.body.note || '').slice(0, 40);
  if (!total || total < count) return res.status(400).json({ error: 'bad-amount', hint: '每个红包至少 0.01 元' });
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  // 扣款与写红包记录必须同一个事务，否则并发下会扣了钱没出红包 / 余额变成负数
  const tx = db.transaction(() => {
    const w = db.prepare('SELECT balance FROM wallet WHERE uid=?').get(u.uid);
    const bal = w ? w.balance : 0;
    if (bal < total) return { err: 'insufficient', bal };
    db.prepare('UPDATE wallet SET balance=balance-? WHERE uid=?').run(total, u.uid);
    const body = '红包 ' + yuan(total) + ' 积分 · ' + count + '个 · 待抢 0/' + count + (note ? '｜' + note : '');
    const id = db.prepare(`INSERT INTO messages(conv,sender,kind,body,client_id,created_at,media_url,media_name,media_size,media_dur)
        VALUES(?,?,?,?,?,?,?,?,?,?)`).run(conv, u.uid, 'redpacket', body, null, now(), null, null, 0, 0).lastInsertRowid;
    db.prepare('INSERT INTO redpackets(msg,conv,from_uid,total,count,left_count,left_amount,note,at) VALUES(?,?,?,?,?,?,?,?,?)')
      .run(id, conv, u.uid, total, count, count, total, note, now());
    const cur = q.getRead.get(conv, u.uid);
    q.setRead.run(conv, u.uid, Math.max(cur ? cur.last_id : 0, Number(id)));
    return { id, bal };
  });
  const r = tx();
  if (r.err === 'insufficient') {
    return res.status(400).json({ error: 'insufficient', hint: '零钱余额不足，当前 ' + yuan(r.bal) + ' 积分' });
  }
  wake();
  res.json({ message: shape(q.msgById.get(r.id), u.uid), balance: r.bal - total });
}));

app.post('/api/wallet/grab', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const msg = Number(req.body.msg);
  const p0 = db.prepare('SELECT * FROM redpackets WHERE msg=?').get(msg);
  if (!p0) return res.status(404).json({ error: 'no-packet' });
  if (!q.member.get(p0.conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  if (p0.from_uid === u.uid) return res.status(400).json({ error: 'self-grab', hint: '不能抢自己发的红包' });
  // 抢红包整段放进事务：并发抢最后一个时，余额、剩余个数、领取记录必须一起变
  const tx = db.transaction(() => {
    const p = db.prepare('SELECT * FROM redpackets WHERE msg=?').get(msg);
    if (!p) return { code: 404, error: 'no-packet' };
    const mine = db.prepare('SELECT * FROM redpacket_grabs WHERE rid=? AND uid=?').get(p.id, u.uid);
    if (mine) return { code: 409, error: 'grabbed', hint: '你已经抢过了，抢到 ' + yuan(mine.amount) + ' 积分' };
    if (p.left_count <= 0) return { code: 409, error: 'empty', hint: '红包已被抢完' };
    let amt;
    if (p.left_count === 1) amt = p.left_amount;
    else {
      const max = Math.max(1, Math.floor(p.left_amount / p.left_count * 2) - 1);
      amt = 1 + rnd(Math.max(1, Math.min(max, p.left_amount - (p.left_count - 1))));
    }
    db.prepare('INSERT OR IGNORE INTO wallet(uid,balance) VALUES(?,0)').run(u.uid);
    db.prepare('UPDATE wallet SET balance=balance+? WHERE uid=?').run(amt, u.uid);
    db.prepare('INSERT INTO redpacket_grabs(rid,uid,amount,at) VALUES(?,?,?,?)').run(p.id, u.uid, amt, now());
    const lc = p.left_count - 1, la = Math.max(0, p.left_amount - amt);
    db.prepare('UPDATE redpackets SET left_count=?, left_amount=? WHERE id=?').run(lc, la, p.id);
    const tail = lc === 0 ? ' · 已抢完' : ' · 待抢 ' + (p.count - lc) + '/' + p.count;
    const nb = '红包 ' + yuan(p.total) + ' 积分 · ' + p.count + '个' + tail + (p.note ? '｜' + p.note : '');
    db.prepare('UPDATE messages SET body=? WHERE id=?').run(nb, p.msg);
    return { amt, lc, nb };
  });
  const r = tx();
  if (r.error) return res.status(r.code || 400).json({ error: r.error, hint: r.hint });
  wake();
  const w = db.prepare('SELECT balance FROM wallet WHERE uid=?').get(u.uid);
  res.json({ ok: true, amount: r.amt, amountText: yuan(r.amt), left: r.lc, balance: w ? w.balance : 0, body: r.nb });
}));

/* ---------------- 站内钱包：转账 / 收款 ---------------- */
const cents = (v) => Math.round(Number(v) * 100);
const yuan = (c) => (c / 100).toFixed(2);

app.get('/api/wallet', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const w = db.prepare('SELECT balance FROM wallet WHERE uid=?').get(u.uid);
  res.json({ balance: w ? w.balance : 0, balanceText: yuan(w ? w.balance : 0) });
}));

app.post('/api/wallet/transfer', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const amount = cents(req.body.amount);
  const note = String(req.body.note || '').slice(0, 60);
  if (!amount || amount < 1) return res.status(400).json({ error: 'bad-amount', hint: '金额至少 0.01 积分' });
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  const mem = q.members.all(conv).filter(m => m.id !== u.uid);
  if (mem.length !== 1) return res.status(400).json({ error: 'need-single-target', hint: '暂时只支持一对一转账' });
  const to = mem[0].id;
  // 扣款与生成转账单同一个事务，避免扣了钱却没有转账记录
  const tx = db.transaction(() => {
    const w = db.prepare('SELECT balance FROM wallet WHERE uid=?').get(u.uid);
    const bal = w ? w.balance : 0;
    if (bal < amount) return { err: 'insufficient', bal };
    db.prepare('UPDATE wallet SET balance=balance-? WHERE uid=?').run(amount, u.uid);
    const body = '转账 ' + yuan(amount) + ' 积分 · 待收款' + (note ? '｜' + note : '');
    const id = db.prepare(`INSERT INTO messages(conv,sender,kind,body,client_id,created_at,media_url,media_name,media_size,media_dur)
        VALUES(?,?,?,?,?,?,?,?,?,?)`).run(conv, u.uid, 'transfer', body, null, now(), null, null, 0, 0).lastInsertRowid;
    db.prepare('INSERT INTO transfers(msg,conv,from_uid,to_uid,amount,note,status,at) VALUES(?,?,?,?,?,?,?,?)')
      .run(id, conv, u.uid, to, amount, note, 'pending', now());
    const cur = q.getRead.get(conv, u.uid);
    q.setRead.run(conv, u.uid, Math.max(cur ? cur.last_id : 0, Number(id)));
    return { id, bal };
  });
  const r = tx();
  if (r.err === 'insufficient') {
    return res.status(400).json({ error: 'insufficient', hint: '零钱积分不足，当前 ' + yuan(r.bal) + ' 积分' });
  }
  wake();
  res.json({ message: shape(q.msgById.get(r.id), u.uid), balance: r.bal - amount });
}));

app.post('/api/wallet/accept', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const msg = Number(req.body.msg);
  // 收款同样是事务：状态判断、入账、改状态必须原子，避免并发重复收款
  const tx = db.transaction(() => {
    const t = db.prepare('SELECT * FROM transfers WHERE msg=?').get(msg);
    if (!t) return { code: 404, error: 'no-transfer' };
    if (t.to_uid !== u.uid) return { code: 403, error: 'not-receiver' };
    if (t.status !== 'pending') return { code: 409, error: 'already', hint: '这笔转账已经收过了' };
    db.prepare('INSERT OR IGNORE INTO wallet(uid,balance) VALUES(?,0)').run(u.uid);
    db.prepare('UPDATE wallet SET balance=balance+? WHERE uid=?').run(t.amount, u.uid);
    db.prepare("UPDATE transfers SET status='accepted' WHERE id=?").run(t.id);
    const nb = '转账 ' + yuan(t.amount) + ' 积分 · 已收款' + (t.note ? '｜' + t.note : '');
    db.prepare('UPDATE messages SET body=? WHERE id=?').run(nb, t.msg);
    return { nb };
  });
  const r = tx();
  if (r.error) return res.status(r.code || 400).json({ error: r.error, hint: r.hint });
  wake();
  const w = db.prepare('SELECT balance FROM wallet WHERE uid=?').get(u.uid);
  res.json({ ok: true, balance: w ? w.balance : 0, body: r.nb });
}));

/* ---------------- WebSocket /ws ---------------- */
const wss = new WebSocketServer({ server, path: '/ws' });
const sockets = new Map();

/** 踢掉指定账号的其它在线 WebSocket：通知旧端下线并断开。 */
function kickOtherSessions(uid) {
  for (const [ws, sess] of sockets) {
    if (sess.uid !== uid) continue;
    try { ws.send(JSON.stringify({ type: 'kicked', reason: 'relogin' })); ws.close(4002, 'relogin'); } catch (e) {}
    sockets.delete(ws);
  }
}

wss.on('connection', (ws, req) => {
  const url = new URL(req.url, 'http://localhost');
  const t = url.searchParams.get('token') || '';
  const s = q.sess.get(t);
  if (!s) { ws.close(4001, 'unauthorized'); return; }
  // 与 HTTP 鉴权一致：超期会话视为失效，删除并拒绝建连
  const seen = s.seen_at || s.created_at || 0;
  if (now() - seen > SESS_TTL) {
    try { db.prepare('DELETE FROM sessions WHERE token=?').run(t); } catch (e) {}
    ws.close(4001, 'unauthorized'); return;
  }
  const sess = { uid: s.uid, since: Number(url.searchParams.get('since')) || 0 };
  sockets.set(ws, sess);
  ws.send(JSON.stringify({ type: 'hello', uid: s.uid }));
  ws.on('message', (buf) => {
    let m; try { m = JSON.parse(buf.toString()); } catch (e) { return; }
    if (m.type === 'ping') ws.send(JSON.stringify({ type: 'pong', at: now() }));
  });
  ws.on('close', () => sockets.delete(ws));
});