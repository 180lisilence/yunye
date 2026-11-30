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

const PORT = 3210;
const DATA_DIR = path.join(__dirname, 'data');
fs.mkdirSync(DATA_DIR, { recursive: true });
const db = new Database(path.join(DATA_DIR, 'yunye.db'));
db.pragma('journal_mode = WAL');

db.exec(`
CREATE TABLE IF NOT EXISTS users(
  id INTEGER PRIMARY KEY AUTOINCREMENT, account TEXT UNIQUE NOT NULL, pass TEXT NOT NULL,
  nickname TEXT NOT NULL, color INTEGER NOT NULL DEFAULT -12379877, created_at INTEGER NOT NULL);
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

const now = () => Date.now();

/* 第二批：字段迁移（幂等） */
const FILES_DIR = '/www/wwwroot/yunye/files';
fs.mkdirSync(FILES_DIR, { recursive: true });
const addCol = (table, col, type) => {
  const cols = db.prepare(`PRAGMA table_info(${table})`).all().map(c => c.name);
  if (!cols.includes(col)) db.exec(`ALTER TABLE ${table} ADD COLUMN ${col} ${type}`);
};
addCol('messages', 'media_url', 'TEXT');
addCol('messages', 'media_name', 'TEXT');
addCol('messages', 'media_size', 'INTEGER');
addCol('messages', 'media_dur', 'INTEGER');
addCol('convs', 'announce', 'TEXT');
db.exec(`CREATE TABLE IF NOT EXISTS friendships(
  a INTEGER NOT NULL, b INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'pending',
  created_at INTEGER NOT NULL, PRIMARY KEY(a,b));`);
const hash = (p) => crypto.createHash('sha256').update('yunye:' + p).digest('hex');
const token = () => crypto.randomBytes(24).toString('hex');

const q = {
  user: db.prepare('SELECT * FROM users WHERE account = ?'),
  uid: db.prepare('SELECT * FROM users WHERE id = ?'),
  insUser: db.prepare('INSERT INTO users(account,pass,nickname,color,created_at) VALUES(?,?,?,?,?)'),
  insSess: db.prepare('INSERT INTO sessions(token,uid,created_at) VALUES(?,?,?)'),
  sess: db.prepare('SELECT s.token,s.uid,u.account,u.nickname,u.color FROM sessions s JOIN users u ON u.id=s.uid WHERE s.token = ?'),
  delSess: db.prepare('DELETE FROM sessions WHERE token = ?'),
  convs: db.prepare(`SELECT c.* FROM convs c JOIN conv_members m ON m.conv=c.id WHERE m.uid=? ORDER BY c.created_at DESC`),
  conv: db.prepare('SELECT * FROM convs WHERE id = ?'),
  member: db.prepare('SELECT 1 FROM conv_members WHERE conv=? AND uid=?'),
  insConv: db.prepare('INSERT INTO convs(type,name,owner,color,created_at) VALUES(?,?,?,?,?)'),
  insMember: db.prepare('INSERT OR IGNORE INTO conv_members(conv,uid) VALUES(?,?)'),
  lastMsg: db.prepare('SELECT * FROM messages WHERE conv=? ORDER BY id DESC LIMIT 1'),
  unread: db.prepare(`SELECT COUNT(*) AS n FROM messages m WHERE m.conv=? AND m.id > ?
     AND m.sender <> ?`),
  getRead: db.prepare('SELECT last_id FROM reads WHERE conv=? AND uid=?'),
  setRead: db.prepare(`INSERT INTO reads(conv,uid,last_id) VALUES(?,?,?)
     ON CONFLICT(conv,uid) DO UPDATE SET last_id=MAX(last_id, excluded.last_id)`),
  msgs: db.prepare('SELECT * FROM messages WHERE conv=? AND id<? ORDER BY id DESC LIMIT ?'),
  maxMsg: db.prepare('SELECT MAX(id) AS id FROM messages WHERE conv=?'),
  insMsg: db.prepare('INSERT INTO messages(conv,sender,kind,body,client_id,created_at) VALUES(?,?,?,?,?,?)'),
  msgById: db.prepare('SELECT * FROM messages WHERE id=?'),
  findDirect: db.prepare(`SELECT c.id FROM convs c JOIN conv_members a ON a.conv=c.id AND a.uid=?
     JOIN conv_members b ON b.conv=c.id AND b.uid=? WHERE c.type='p2p' LIMIT 1`),
  searchUser: db.prepare('SELECT id,account,nickname,color FROM users WHERE account LIKE ? OR nickname LIKE ? LIMIT 10'),
  members: db.prepare('SELECT u.id,u.account,u.nickname,u.color FROM users u JOIN conv_members m ON m.uid=u.id WHERE m.conv=?'),
  recent: db.prepare(`SELECT m.* FROM messages m JOIN conv_members cm ON cm.conv=m.conv AND cm.uid=?
     WHERE m.id > ? ORDER BY m.id ASC LIMIT 200`),
};

/* ---------------- 种子数据 ---------------- */
const seed = () => {
  if (q.user.get('yunye')) return;
  const t = now();
  const mk = (acc, nick, color, pass) => q.insUser.run(acc, hash(pass || '123456'), nick, color, t).lastInsertRowid;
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
  console.log('[seed] 已创建演示账号 yunye/zhang/mama/chenchen（密码 123456）');
};
seed();

/* ---------------- HTTP ---------------- */
const app = express();
app.use(express.json({ limit: '256kb' }));

const wrap = (fn) => (req, res) => {
  try { fn(req, res); } catch (e) {
    console.error(e);
    res.status(500).json({ error: 'server', detail: String(e && e.message || e) });
  }
};

const auth = (req) => {
  const h = req.headers.authorization || '';
  const t = h.startsWith('Bearer ') ? h.slice(7) : (req.query.t || '');
  if (!t) return null;
  const s = q.sess.get(t);
  return s ? { token: t, uid: s.uid, nickname: s.nickname, account: s.account, color: s.color } : null;
};

const need = (req, res) => {
  const u = auth(req);
  if (!u) { res.status(401).json({ error: 'unauthorized' }); return null; }
  return u;
};

app.get('/api/health', (req, res) => res.json({ ok: true, time: now(), users: db.prepare('SELECT COUNT(*) n FROM users').get().n }));

app.post('/api/register', wrap((req, res) => {
  const account = String(req.body.account || '').trim();
  const password = String(req.body.password || '');
  const nickname = String(req.body.nickname || '').trim() || account;
  if (account.length < 2 || password.length < 6) return res.status(400).json({ error: 'bad-input', hint: '账号至少 2 位，密码至少 6 位' });
  if (q.user.get(account)) return res.status(409).json({ error: 'exists', hint: '该账号已注册' });
  const colors = [-12815617, -8631041, -35789, -1082740, -6717517, -15331981];
  const color = colors[Math.abs(account.split('').reduce((a, c) => a + c.charCodeAt(0), 0)) % colors.length];
  const uid = q.insUser.run(account, hash(password), nickname, color, now()).lastInsertRowid;
  const t = token(); q.insSess.run(t, uid, now());
  res.json({ token: t, user: { id: Number(uid), account, nickname, color } });
}));

app.post('/api/login', wrap((req, res) => {
  const account = String(req.body.account || '').trim();
  const password = String(req.body.password || '');
  const u = q.user.get(account);
  if (!u || u.pass !== hash(password)) return res.status(401).json({ error: 'bad-credential', hint: '账号或密码不对' });
  const t = token(); q.insSess.run(t, u.id, now());
  res.json({ token: t, user: { id: u.id, account: u.account, nickname: u.nickname, color: u.color } });
}));

app.post('/api/logout', wrap((req, res) => {
  const u = auth(req); if (u) q.delSess.run(u.token);
  res.json({ ok: true });
}));

app.get('/api/me', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  res.json({ user: { id: u.uid, account: u.account, nickname: u.nickname, color: u.color } });
}));

app.get('/api/conversations', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const list = q.convs.all(u.uid).map(c => {
    const last = q.lastMsg.get(c.id);
    const lastId = last ? last.id : 0;
    const r = q.getRead.get(c.id, u.uid);
    const readId = r ? r.last_id : 0;
    const unread = q.unread.get(c.id, readId, u.uid).n;
    const fromNick = last ? (q.uid.get(last.sender) || {}).nickname || '' : '';
    const members = c.type === 'group' ? q.members.all(c.id) : [];
    return {
      id: c.id, type: c.type, name: c.name, color: c.color, group: c.type === 'group',
      last: last ? { id: last.id, body: last.body, from: last.sender, fromNick, at: last.created_at, mine: last.sender === u.uid } : null,
      unread, readId, lastId,
      members: members.map(m => ({ id: m.id, name: m.nickname })),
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
  const kind = ['text', 'image', 'file', 'voice'].includes(String(req.body.kind)) ? String(req.body.kind) : 'text';
  const media = req.body.media || {};
  const clientId = req.body.clientId ? String(req.body.clientId) : null;
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  if (!body && kind === 'text') return res.status(400).json({ error: 'empty' });
  if (body.length > 4000) return res.status(413).json({ error: 'too-long' });
  if (kind !== 'text' && !media.url) return res.status(400).json({ error: 'no-media' });
  if (clientId) {
    const dup = db.prepare('SELECT * FROM messages WHERE sender=? AND client_id=?').get(u.uid, clientId);
    if (dup) return res.json({ message: shape(dup, u.uid), duplicate: true });
  }
  const id = db.prepare(`INSERT INTO messages(conv,sender,kind,body,client_id,created_at,media_url,media_name,media_size,media_dur)
      VALUES(?,?,?,?,?,?,?,?,?,?)`).run(conv, u.uid, kind, body, clientId, now(),
      kind === 'text' ? null : String(media.url),
      kind === 'text' ? null : String(media.name || ''),
      kind === 'text' ? 0 : Number(media.size || 0),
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
  wake();
  res.json({ ok: true });
}));

app.get('/api/users', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const s = '%' + String(req.query.q || '').trim() + '%';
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
app.post('/api/upload', express.raw({ type: '*/*', limit: '30mb' }), wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const kind = String(req.query.kind || 'file');
  const name = String(req.query.name || 'file');
  const buf = req.body;
  if (!buf || !buf.length) return res.status(400).json({ error: 'empty' });
  if (buf.length > 25 * 1024 * 1024) return res.status(413).json({ error: 'too-large', hint: '单个文件不能超过 25MB' });
  const rawExt = name.includes('.') ? name.split('.').pop() : 'bin';
  const ext = rawExt.replace(/[^a-zA-Z0-9]/g, '').slice(0, 8) || 'bin';
  const fn = `${Date.now()}-${crypto.randomBytes(6).toString('hex')}.${ext}`;
  fs.writeFileSync(path.join(FILES_DIR, fn), buf);
  res.json({ url: `/yunye/files/${fn}`, name, size: buf.length, kind });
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

app.get('/api/friends', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const rows = db.prepare(`SELECT x.id, x.account, x.nickname AS name, x.color FROM friendships f
      JOIN users x ON x.id = (CASE WHEN f.a=? THEN f.b ELSE f.a END)
      WHERE (f.a=? OR f.b=?) AND f.status='accepted' GROUP BY x.id`).all(u.uid, u.uid, u.uid);
  const pending = db.prepare("SELECT COUNT(*) n FROM friendships WHERE b=? AND status='pending'").get(u.uid).n;
  res.json({ friends: rows.map(r => ({ id: r.id, account: r.account, name: r.name, color: r.color })), pending });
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
            members: q.members.all(id).map(m => ({ id: m.id, name: m.nickname, account: m.account })) });
}));

app.post('/api/groups/invite', wrap((req, res) => {
  const u = need(req, res); if (!u) return;
  const conv = Number(req.body.conv);
  const c = q.conv.get(conv);
  if (!c) return res.status(404).json({ error: 'no-conv' });
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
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
  q.members.all(conv).forEach(() => {});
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
  if (!q.member.get(conv, u.uid)) return res.status(403).json({ error: 'not-member' });
  db.prepare('UPDATE convs SET announce=? WHERE id=?').run(text, conv);
  res.json({ ok: true });
}));

app.use((err, req, res, next) => { console.error(err); res.status(500).json({ error: 'server' }); });

/* ---------------- 长轮询广播 ---------------- */
const waiters = [];
function shape(m, uid) {
  const u = q.uid.get(m.sender) || { nickname: '未知', color: -12815617 };
  return { id: m.id, conv: m.conv, from: m.sender, fromNick: u.nickname, fromColor: u.color,
           body: m.body, kind: m.kind, at: m.created_at, mine: m.sender === uid,
           mediaUrl: m.media_url || null, mediaName: m.media_name || null,
           mediaSize: m.media_size || 0, mediaDur: m.media_dur || 0 };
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

const server = app.listen(PORT, '127.0.0.1', () => console.log('[yunye-api] listening 127.0.0.1:' + PORT));

/* ---------------- WebSocket /ws ---------------- */
const wss = new WebSocketServer({ server, path: '/ws' });
const sockets = new Map();
wss.on('connection', (ws, req) => {
  const url = new URL(req.url, 'http://localhost');
  const t = url.searchParams.get('token') || '';
  const s = q.sess.get(t);
  if (!s) { ws.close(4001, 'unauthorized'); return; }
  const sess = { uid: s.uid, since: Number(url.searchParams.get('since')) || 0 };
  sockets.set(ws, sess);
  ws.send(JSON.stringify({ type: 'hello', uid: s.uid }));
  ws.on('message', (buf) => {
    let m; try { m = JSON.parse(buf.toString()); } catch (e) { return; }
    if (m.type === 'ping') ws.send(JSON.stringify({ type: 'pong', at: now() }));
  });
  ws.on('close', () => sockets.delete(ws));
});
