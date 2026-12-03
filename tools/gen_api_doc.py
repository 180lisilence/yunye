# -*- coding: utf-8 -*-
"""从 server_src.js 解析路由，生成带参数/返回/错误码的 API 文档。"""
import re, io, sys, os

repo = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(repo, "server", "server.js")
OUT = os.path.join(repo, "docs", "API.md")

src = io.open(SRC, encoding='utf-8').read()
lines = src.split('\n')

route_re = re.compile(r"app\.(get|post|delete|put)\(\s*'([^']+)'")
starts = []
for i, ln in enumerate(lines):
    m = route_re.search(ln)
    if m:
        starts.append((i, m.group(1).upper(), m.group(2)))

def block(idx):
    start = starts[idx][0]
    end = starts[idx + 1][0] if idx + 1 < len(starts) else len(lines)
    return '\n'.join(lines[start:end])

rows = []
for i, (ln, method, path) in enumerate(starts):
    b = block(i)
    # 鉴权
    if 'need(req, res)' in b:
        auth = 'Bearer（缺失 401）'
    elif 'const u = auth(req)' in b:
        auth = '可选 Bearer'
    elif 'x-crash-key' in b:
        auth = 'X-Crash-Key'
    else:
        auth = '公开'
    # 参数
    body_keys = sorted(set(re.findall(r"req\.body\.([A-Za-z_][A-Za-z0-9_]*)", b)))
    query_keys = sorted(set(re.findall(r"req\.query\.([A-Za-z_][A-Za-z0-9_]*)", b)))
    path_params = sorted(set(re.findall(r"req\.params\.([A-Za-z_][A-Za-z0-9_]*)", b)))
    # 错误码与 hint
    errs = []
    for m in re.finditer(r"res\.status\((\d{3})\)\.json\(\{([^}]*)\}", b):
        code = m.group(1)
        inner = m.group(2)
        key = re.search(r"error:\s*'([^']+)'", inner)
        hint = re.search(r"hint:\s*'([^']*)'", inner)
        tag = key.group(1) if key else ''
        if hint:
            tag += '「' + hint.group(1) + '」'
        item = '%s %s' % (code, tag.strip())
        if item not in errs:
            errs.append(item)
    # 成功返回字段
    ret = ''
    m = re.search(r"res\.json\(\{([^}]*)\}", b)
    if m:
        keys = re.findall(r"([A-Za-z_][A-Za-z0-9_]*)\s*:", m.group(1))
        ret = ', '.join(sorted(set(keys))[:12])
    rows.append(dict(method=method, path=path, line=ln + 1, auth=auth,
                     params=', '.join(['body:' + k for k in body_keys] +
                                      ['query:' + k for k in query_keys] +
                                      ['path:' + k for k in path_params]),
                     ret=ret, errs='; '.join(errs[:6])))

out = io.open(OUT, 'w', encoding='utf-8')
out.write('# 云烨 API 说明（自动生成）\n\n')
out.write('基址：`https://lizyi.asia/yunye/api/`（备用 `http://206.187.214.190/yunye/api/`）。\n')
out.write('鉴权：`Authorization: Bearer <token>`，媒体链接也可用 `?t=<token>`。\n')
out.write('401 带 `reason`：`no-token` 表示没带 token，`session-not-found` 表示会话无效或超过 180 天未活跃。\n')
out.write('限流：`/api/register` 每 IP 10 分钟 5 次；`/api/login` 每 IP 60 次、每账号 15 次；`/api/upload` 每账号 60 次；超限返回 429。\n\n')
out.write('| # | 方法 | 路径 | 鉴权 | 参数 | 主要返回 | 错误码 | 源码行 |\n')
out.write('| --- | --- | --- | --- | --- | --- | --- | --- |\n')
for i, r in enumerate(rows, 1):
    out.write('| %d | %s | `%s` | %s | %s | %s | %s | %d |\n' % (
        i, r['method'], r['path'], r['auth'],
        r['params'].replace('|', '\\|') or '—',
        r['ret'].replace('|', '\\|') or '—',
        r['errs'].replace('|', '\\|') or '—',
        r['line']))
out.write('\n## 约定\n\n')
out.write('- 时间均为毫秒时间戳。\n- 金额类字段（红包/转账）单位为「积分」，100 积分 = 1.00 积分显示值；钱包 balance 为最小单位。\n')
out.write('- `/api/file/:fn` 只放行本人上传或其所在会话成员；`/yunye/files/` 裸链已改为 403。\n')
out.write('- 账号注销：`DELETE /api/me`，body `{"pass": "..."}`，事务内清空该账号数据。\n')
out.close()
print('routes', len(rows), '->', OUT)
