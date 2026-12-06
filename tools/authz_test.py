import json, random, string, urllib.request, urllib.error, ssl, time, os

_repo = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
BASE = os.environ.get('YUNYE_API_BASE', 'https://lizyi.asia/yunye/api')
CTX = ssl.create_default_context(); CTX.check_hostname = False; CTX.verify_mode = ssl.CERT_NONE

def call(method, path, token=None, body=None, raw=None, ctype='application/json', headers=None):
    url = BASE + path
    data = None
    if body is not None:
        data = json.dumps(body).encode()
    if raw is not None:
        data = raw
    h = {'Content-Type': ctype}
    if token: h['Authorization'] = 'Bearer ' + token
    if headers: h.update(headers)
    req = urllib.request.Request(url, data=data, headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30, context=CTX) as r:
            return r.status, json.loads(r.read().decode() or '{}')
    except urllib.error.HTTPError as e:
        txt = e.read().decode() or '{}'
        try: return e.code, json.loads(txt)
        except Exception: return e.code, {'raw': txt[:200]}

sfx = ''.join(random.choices(string.ascii_lowercase + string.digits, k=6))
def reg(tag):
    ac = f'qa_{tag}{sfx}'
    s, r = call('POST', '/register', body={'account': ac, 'password': 'qa123456', 'nickname': f'QA{tag}'})
    assert s == 200, (s, r)
    return r['user']['id'], r['token'], ac

uidA, tkA, acA = reg('a')
uidB, tkB, acB = reg('b')
uidC, tkC, acC = reg('c')

# A 与 B 互为好友
call('POST', '/friends/request', tkA, {'to': uidB})
call('POST', '/friends/accept', tkB, {'from': uidA})

convAB = call('POST', '/direct', tkA, {'to': uidB})[1]['conv']
mAB = call('POST', '/messages', tkA, {'conv': convAB, 'body': 'QA-secret-A-to-B'})[1]['message']['id']
mid_moment = call('POST', '/moments', tkA, {'body': 'QA-A-动态-仅好友可见'})[1].get('moment', {}).get('id')
if mid_moment is None:
    mid_moment = call('POST', '/moments', tkA, {'body': 'QA-A-动态-仅好友可见'})[1].get('id')

grp = call('POST', '/groups', tkA, {'name': 'QA群', 'members': [uidB]})[1]['conv']
call('POST', '/messages', tkA, {'conv': grp, 'body': 'QA-group-hello'})
rp = call('POST', '/wallet/redpacket', tkA, {'conv': grp, 'amount': '1.00', 'count': 1, 'note': 'qa'})
rpmsg = (rp[1].get('message') or {}).get('id')
tr = call('POST', '/wallet/transfer', tkA, {'conv': convAB, 'amount': '2.00', 'note': 'qa'})
trmsg = (tr[1].get('message') or {}).get('id')

results = []
def chk(name, cond, detail):
    results.append({'case': name, 'pass': bool(cond), 'detail': str(detail)[:220]})

# 1 无 token
s, r = call('GET', '/favs', None)
chk('无 token 访问收藏', s == 401 and r.get('reason') == 'no-token', (s, r))
# 2 伪造 token
s, r = call('GET', '/session/state', 'deadbeef')
chk('伪造 token 会话状态', s == 401 and r.get('reason') == 'session-not-found', (s, r))
# 3 C 读 A/B 私聊
s, r = call('GET', f'/messages?conv={convAB}', tkC)
chk('陌生人读私聊消息', s == 403, (s, r))
# 4 C 往 A/B 私聊发消息
s, r = call('POST', '/messages', tkC, {'conv': convAB, 'body': 'intrude'})
chk('陌生人向私聊写入消息', s == 403, (s, r))
# 5 C 点赞 A 的动态
s, r = call('POST', '/moments/like', tkC, {'id': mid_moment})
chk('陌生人点赞他人动态', s == 403, (s, r))
# 6 C 评论 A 的动态
s, r = call('POST', '/moments/comment', tkC, {'id': mid_moment, 'body': 'spam'})
chk('陌生人评论他人动态', s == 403, (s, r))
# 7 C 枚举 A 动态评论
s, r = call('GET', f'/moments/comments?id={mid_moment}', tkC)
chk('陌生人读取动态评论列表', s == 403, (s, r))
# 8 C 的动态流不含 A 的内容
s, r = call('GET', '/moments', tkC)
chk('动态流不含非好友内容', s == 200 and all(x.get('id') != mid_moment for x in r.get('moments', [])), (s, len(r.get('moments', []))))
# 9 B(好友) 可以点赞 A 动态
s, r = call('POST', '/moments/like', tkB, {'id': mid_moment})
chk('好友可正常点赞（正向）', s == 200 and r.get('liked') in (True, False), (s, r))
# 10 C 枚举 A/B 会话 typing
s, r = call('GET', f'/typing?conv={convAB}', tkC)
chk('陌生人读取正在输入', s == 403, (s, r))
# 11 C 抢群红包（非成员）
s, r = call('POST', '/wallet/grab', tkC, {'msg': rpmsg})
chk('非群成员抢红包', s == 403, (s, r))
# 12 A 抢自己的红包
s, r = call('POST', '/wallet/grab', tkA, {'msg': rpmsg})
chk('发红包人抢自己的红包', s == 400 and r.get('error') == 'self-grab', (s, r))
# 13 C 收 A→B 的转账
s, r = call('POST', '/wallet/accept', tkC, {'msg': trmsg})
chk('非收款人领取转账', s == 403, (s, r))
# 14 C 撤回 B 的消息
s, r = call('POST', '/messages/recall', tkC, {'id': mAB})
chk('陌生人撤回他人消息', s == 403, (s, r))
# 15 上传 apk 被拒
s, r = call('POST', '/upload?kind=file&name=evil.apk', tkC, raw=b'MZfake', ctype='application/octet-stream')
chk('上传可执行文件被拒', s == 415, (s, r))
# 16 正常 png 上传通过
png = bytes.fromhex('89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000d4944415478da63fcffff3f0300050001')
s, r = call('POST', '/upload?kind=image&name=t.png', tkC, raw=png, ctype='application/octet-stream')
chk('正常图片上传放行（正向）', s == 200 and r.get('url', '').startswith('/yunye/files/'), (s, r))
# 17 群聊清空不删全群
before = len(call('GET', f'/messages?conv={grp}', tkB)[1].get('messages', []))
s, r = call('POST', '/convs/clear', tkA, {'conv': grp})
after = len(call('GET', f'/messages?conv={grp}', tkB)[1].get('messages', []))
chk('群聊清空不删他人消息', s == 200 and r.get('scope') == 'local-only' and after == before, (s, r.get('scope'), before, after))
# 18 B 正常收转账（正向）
s, r = call('POST', '/wallet/accept', tkB, {'msg': trmsg})
chk('收款人正常收款（正向）', s == 200, (s, r))
# 19 重复收款被拒
s, r = call('POST', '/wallet/accept', tkB, {'msg': trmsg})
chk('重复收款被拒', s == 409, (s, r))

ok = sum(1 for x in results if x['pass'])
print(json.dumps({'total': len(results), 'pass': ok, 'fail': len(results) - ok, 'accounts': [acA, acB, acC]}, ensure_ascii=False))
for x in results:
    print(('PASS ' if x['pass'] else 'FAIL ') + x['case'] + ' | ' + x['detail'])
open(os.path.join(_repo, 'work', 'authz_result.json'), 'w', encoding='utf-8').write(json.dumps({'summary': {'total': len(results), 'pass': ok}, 'items': results}, ensure_ascii=False, indent=1))
