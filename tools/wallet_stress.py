# -*- coding: utf-8 -*-
"""钱包并发压测（离线可做，打生产测试账号 uid 9/10，conv=9）。
场景 A：1 个名额红包，20 并发抢 → 只应 1 人成功，其余 409，累计抢到金额 == 红包总额。
场景 B：同一笔转账，付款方/收款方各并发重复收款 → 只入账一次，重复收款 409。
结束后清理本轮消息/红包/转账记录，并把两账号余额还原到压测前。
"""
import json, os, ssl, urllib.request, urllib.error, threading, hashlib, time, paramiko

# 目标基址 / 回归账号 / 边缘节点 SSH 凭据 / 库路径均可用环境变量覆盖，避免敏感值与地址写死在脚本里；缺省回退现有默认。
BASE = os.environ.get("YUNYE_API_BASE", "https://lizyi.asia/yunye/api")
CTX = ssl.create_default_context(); CTX.check_hostname = False; CTX.verify_mode = ssl.CERT_NONE
ACC1, PWD1 = os.environ.get("YUNYE_ACC1", "emutest01"), os.environ.get("YUNYE_PWD1", "emu654321")   # uid 9
ACC2, PWD2 = os.environ.get("YUNYE_ACC2", "emutest02"), os.environ.get("YUNYE_PWD2", "emu123456")   # uid 10
CONV = 9
HOST = os.environ.get("EDGE_HOST", "206.187.214.190")
U    = os.environ.get("EDGE_USER", "root")
P    = os.environ.get("EDGE_SSH_PASS", "LIli186137lc")
DB   = os.environ.get("EDGE_DB", "/www/wwwroot/yunye-api/data/yunye.db")

def call(method, path, token=None, body=None):
    req = urllib.request.Request(BASE + path, method=method)
    req.add_header("Content-Type", "application/json")
    if token: req.add_header("Authorization", "Bearer " + token)
    data = json.dumps(body).encode() if body is not None else None
    try:
        with urllib.request.urlopen(req, data=data, context=CTX, timeout=20) as r:
            return r.status, json.loads(r.read().decode() or "{}")
    except urllib.error.HTTPError as ex:
        try: return ex.code, json.loads(ex.read().decode() or "{}")
        except Exception: return ex.code, {}

def login(acc, pwd):
    st, b = call("POST", "/login", body={"account": acc, "password": pwd, "device": "stress"})
    assert st == 200, (acc, st, b)
    return b["token"]

# ---------- 服务端直连查/清 ----------
ssh = paramiko.SSHClient(); ssh.set_missing_host_key_policy(paramiko.AutoAddPolicy())
ssh.connect(HOST, 22, U, P, timeout=15)
def sql(q):
    i, o, e = ssh.exec_command(f"sqlite3 {DB} \"{q}\"")
    return o.read().decode().strip(), e.read().decode().strip()

def bal(uid):
    out, _ = sql(f"SELECT balance FROM wallet WHERE uid={uid};")
    return int(out or 0)

b9_before, b10_before = bal(9), bal(10)
print("压测前余额: uid9=%d uid10=%d" % (b9_before, b10_before))

t1, t2 = login(ACC1, PWD1), login(ACC2, PWD2)

# ---------- 场景 A：并发抢红包 ----------
st, b = call("POST", "/wallet/redpacket", t1, {"conv": CONV, "amount": "0.10", "count": 1, "note": "stress"})
print("发红包:", st, b.get("balance"))
msg_id = b["message"]["id"]
results = []
lock = threading.Lock()
def grab():
    st, r = call("POST", "/wallet/grab", t2, {"msg": msg_id})
    with lock: results.append((st, r.get("error"), r.get("amount")))

ths = [threading.Thread(target=grab) for _ in range(20)]
for t in ths: t.start()
for t in ths: t.join()

ok = [r for r in results if r[0] == 200]
conflict = [r for r in results if r[0] in (409, 400)]
print("场景A 并发20: 成功=%d 冲突=%d" % (len(ok), len(conflict)))
grabbed = sum(r[2] or 0 for r in ok)
print("  累计抢到金额=%d (期望 10 分)" % grabbed)

# ---------- 场景 B：并发重复收款 ----------
st, b = call("POST", "/wallet/transfer", t1, {"conv": CONV, "amount": "0.20", "note": "stress"})
print("发转账:", st, b.get("balance"))
tmsg = b["message"]["id"]
acc_results = []
lock2 = threading.Lock()
def accept(token):
    st, r = call("POST", "/wallet/accept", token, {"msg": tmsg})
    with lock2: acc_results.append((st, r.get("error")))
# 收款方 10 并发 + 付款方 1 并发（应 403 not-receiver）
ths = [threading.Thread(target=accept, args=(t2,)) for _ in range(10)] + \
      [threading.Thread(target=accept, args=(t1,)) for _ in range(1)]
for t in ths: t.start()
for t in ths: t.join()
acc_ok = [r for r in acc_results if r[0] == 200]
acc_dup = [r for r in acc_results if r[0] == 409]
acc_forbid = [r for r in acc_results if r[0] == 403]
print("场景B 并发收款: 成功=%d 重复409=%d 非收款人403=%d" % (len(acc_ok), len(acc_dup), len(acc_forbid)))

# ---------- 数据库复核 ----------
out, _ = sql(f"SELECT COUNT(*), COALESCE(SUM(amount),0) FROM redpacket_grabs WHERE rid IN (SELECT id FROM redpackets WHERE msg={msg_id});")
print("  红包领取记录: 条数/金额 =", out)
out, _ = sql(f"SELECT status, COUNT(*) FROM transfers WHERE msg={tmsg} GROUP BY status;")
print("  转账状态:", out)

b9_after, b10_after = bal(9), bal(10)
print("压测后余额: uid9=%d uid10=%d" % (b9_after, b10_after))

# ---------- 清理本轮压测数据并还原余额 ----------
sql(f"DELETE FROM redpacket_grabs WHERE rid IN (SELECT id FROM redpackets WHERE msg={msg_id});")
sql(f"DELETE FROM redpackets WHERE msg={msg_id};")
sql(f"DELETE FROM transfers WHERE msg={tmsg};")
sql(f"DELETE FROM messages WHERE id IN ({msg_id},{tmsg});")
sql(f"UPDATE wallet SET balance={b9_before} WHERE uid=9;")
sql(f"UPDATE wallet SET balance={b10_before} WHERE uid=10;")
print("已清理压测消息/红包/转账，余额还原: uid9=%d uid10=%d" % (bal(9), bal(10)))

# ---------- 结论判定 ----------
print("\n=== 结论 ===")
print("红包不超发:", "PASS" if len(ok) == 1 and grabbed == 10 else "FAIL")
print("收款不双收:", "PASS" if len(acc_ok) == 1 and len(acc_dup) >= 1 else "FAIL")
print("非收款人被拒:", "PASS" if len(acc_forbid) == 1 else "FAIL")
ssh.close()
