# 云烨 API 说明（自动生成）

基址：`https://lizyi.asia/yunye/api/`（备用 `http://206.187.214.190/yunye/api/`）。
鉴权：`Authorization: Bearer <token>`，媒体链接也可用 `?t=<token>`。
401 带 `reason`：`no-token` 表示没带 token，`session-not-found` 表示会话无效或超过 180 天未活跃。
限流：`/api/register` 每 IP 10 分钟 5 次；`/api/login` 每 IP 60 次、每账号 15 次；`/api/upload` 每账号 60 次；超限返回 429。

| # | 方法 | 路径 | 鉴权 | 参数 | 主要返回 | 错误码 | 源码行 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | GET | `/api/health` | 公开 | — | ok, time, users | — | 198 |
| 2 | POST | `/api/register` | 公开 | body:account, body:nickname, body:password | id, token, user | 400 bad-input「账号至少 2 位，密码至少 6 位」; 409 exists「该账号已注册」 | 200 |
| 3 | POST | `/api/login` | 公开 | body:account, body:password | account, color, id, nickname, token, user | 401 bad-credential「账号或密码不对」 | 216 |
| 4 | POST | `/api/logout` | 可选 Bearer | — | ok | — | 228 |
| 5 | GET | `/api/conversations` | Bearer（缺失 401） | — | conversations, maxId | — | 233 |
| 6 | GET | `/api/messages` | Bearer（缺失 401） | query:before, query:conv, query:limit | hasMore, messages | 403 not-member | 255 |
| 7 | GET | `/api/poll` | Bearer（缺失 401） | query:since | messages | — | 265 |
| 8 | POST | `/api/messages` | Bearer（缺失 401） | body:body, body:clientId, body:conv, body:kind, body:media | duplicate, message | 403 not-member; 400 empty; 413 too-long; 400 no-media | 285 |
| 9 | POST | `/api/read` | Bearer（缺失 401） | body:conv, body:lastId | ok | 403 not-member | 314 |
| 10 | POST | `/api/typing` | Bearer（缺失 401） | body:conv | ok | 403 not-member | 325 |
| 11 | GET | `/api/typing` | Bearer（缺失 401） | query:conv | items | 403 not-member | 334 |
| 12 | GET | `/api/reads` | Bearer（缺失 401） | query:conv | items, lastId, uid | 403 not-member | 342 |
| 13 | GET | `/api/users` | Bearer（缺失 401） | query:q | account, color, id, name, users | — | 350 |
| 14 | POST | `/api/direct` | Bearer（缺失 401） | body:to | conv | 404 no-user | 356 |
| 15 | POST | `/api/upload` | Bearer（缺失 401） | query:conv, query:kind, query:name | url | 400 empty; 413 too-large「单个文件不能超过 25MB」; 415 bad-type「不支持该文件类型：」 | 373 |
| 16 | GET | `/api/file/:fn` | Bearer（缺失 401） | path:fn | — | 400 bad-name; 403 forbidden「无权访问该文件」; 404 not-found | 392 |
| 17 | POST | `/api/friends/request` | Bearer（缺失 401） | body:to | already, ok | 404 no-user; 400 self「不能加自己为好友」 | 421 |
| 18 | GET | `/api/friends/requests` | Bearer（缺失 401） | — | account, at, color, from, name, requests | — | 439 |
| 19 | POST | `/api/friends/accept` | Bearer（缺失 401） | body:from | ok | 404 no-request | 446 |
| 20 | POST | `/api/friends/remove` | Bearer（缺失 401） | body:uid | ok | — | 456 |
| 21 | POST | `/api/groups` | Bearer（缺失 401） | body:members, body:name | conv | 400 name-long | 464 |
| 22 | GET | `/api/groups` | Bearer（缺失 401） | query:conv | account, announce, color, id, members, muted, name, owner, type | 403 not-member; 404 no-conv | 479 |
| 23 | POST | `/api/groups/invite` | Bearer（缺失 401） | body:conv, body:members | added, ok | 404 no-conv; 403 not-member | 489 |
| 24 | POST | `/api/groups/kick` | Bearer（缺失 401） | body:conv, body:uid | ok | 404 no-conv; 403 not-owner「只有群主能移出成员」; 400 self | 510 |
| 25 | POST | `/api/groups/leave` | Bearer（缺失 401） | body:conv | ok | 404 no-conv | 529 |
| 26 | POST | `/api/groups/rename` | Bearer（缺失 401） | body:conv, body:name | ok | 404 no-conv; 403 not-owner「只有群主能改群名」; 400 bad-name | 552 |
| 27 | POST | `/api/groups/announce` | Bearer（缺失 401） | body:conv, body:text | ok | 404 no-conv; 403 not-member | 567 |
| 28 | POST | `/api/messages/recall` | Bearer（缺失 401） | body:id | ok | 404 no-msg; 403 not-owner「只能撤回自己的消息」; 400 too-late「超过 5 分钟不能撤回」 | 579 |
| 29 | GET | `/api/search` | Bearer（缺失 401） | query:q | messages | — | 591 |
| 30 | POST | `/api/convs/pref` | Bearer（缺失 401） | body:conv, body:muted, body:pinned | ok | 403 not-member | 604 |
| 31 | POST | `/api/convs/clear` | Bearer（缺失 401） | body:conv | hint, ok, scope | 403 not-member | 613 |
| 32 | GET | `/api/friends` | Bearer（缺失 401） | — | account, blocked, color, friends, grp, id, name, remark | — | 634 |
| 33 | POST | `/api/friends/remark` | Bearer（缺失 401） | body:grp, body:remark, body:uid | ok | 404 no-friend | 644 |
| 34 | POST | `/api/friends/block` | Bearer（缺失 401） | body:blocked, body:uid | ok | 404 no-friend | 655 |
| 35 | GET | `/api/groups/media` | Bearer（缺失 401） | query:conv, query:kind | at, id, items, name, size, url | 403 not-member | 668 |
| 36 | POST | `/api/groups/mute` | Bearer（缺失 401） | body:conv, body:minutes, body:uid | ok | 404 no-conv; 403 not-owner「只有群主能设置禁言」 | 679 |
| 37 | POST | `/api/groups/transfer` | Bearer（缺失 401） | body:conv, body:uid | ok | 404 no-conv; 403 not-owner; 400 not-member | 694 |
| 38 | POST | `/api/moments` | Bearer（缺失 401） | body:body, body:img, body:imgs | id | 400 empty | 720 |
| 39 | GET | `/api/moments` | Bearer（缺失 401） | — | moments | — | 757 |
| 40 | POST | `/api/moments/like` | Bearer（缺失 401） | body:id | liked, ok | 404 no-moment; 403 not-visible | 767 |
| 41 | POST | `/api/moments/comment` | Bearer（缺失 401） | body:body, body:id | ok | 400 empty; 404 no-moment; 403 not-visible | 779 |
| 42 | DELETE | `/api/moments/:id` | Bearer（缺失 401） | path:id | ok | 404 no-moment; 403 not-owner | 792 |
| 43 | GET | `/api/moments/comments` | Bearer（缺失 401） | query:id | at, body, comments, mine, name | 404 no-moment; 403 not-visible | 804 |
| 44 | POST | `/api/favs` | Bearer（缺失 401） | — | ok | — | 819 |
| 45 | GET | `/api/favs` | Bearer（缺失 401） | — | at, body, conv, items, kind, media, sender | — | 827 |
| 46 | POST | `/api/favs/clear` | Bearer（缺失 401） | — | ok | — | 833 |
| 47 | GET | `/api/me` | Bearer（缺失 401） | — | account, avatar, color, id, nickname, user | — | 839 |
| 48 | POST | `/api/me/profile` | Bearer（缺失 401） | body:avatar, body:nickname | ok | 400 bad-name | 845 |
| 49 | POST | `/api/me/password` | Bearer（缺失 401） | body:old, body:pass | ok | 400 bad-old「原密码不正确」; 400 short「新密码至少 6 位」 | 858 |
| 50 | GET | `/api/sessions` | Bearer（缺失 401） | — | at, current, dev, full, seen, sessions, token | — | 869 |
| 51 | GET | `/api/session/state` | 可选 Bearer | — | ok, seen, since, token | 401 unauthorized | 876 |
| 52 | POST | `/api/sessions/kick` | Bearer（缺失 401） | body:token | ok | 400 self「不能踢掉当前设备」 | 882 |
| 53 | DELETE | `/api/me` | Bearer（缺失 401） | body:pass | deleted, ok | 404 no-user; 400 bad-pass「密码不正确，无法注销」 | 891 |
| 54 | POST | `/api/crash` | Bearer（缺失 401） | body:file, body:text | ok | 400 empty | 943 |
| 55 | GET | `/api/crash/list` | X-Crash-Key | — | crashes | 403 forbidden; 500 server | 952 |
| 56 | POST | `/api/wallet/redpacket` | Bearer（缺失 401） | body:amount, body:conv, body:count, body:note | balance, message | 400 bad-amount「每个红包至少 0.01 元」; 403 not-member; 400 insufficient「零钱余额不足，当前 」 | 1003 |
| 57 | POST | `/api/wallet/grab` | Bearer（缺失 401） | body:msg | amount, amountText, balance, body, left, ok | 404 no-packet; 403 not-member; 400 self-grab「不能抢自己发的红包」 | 1034 |
| 58 | GET | `/api/wallet` | Bearer（缺失 401） | — | balance, balanceText | — | 1075 |
| 59 | POST | `/api/wallet/transfer` | Bearer（缺失 401） | body:amount, body:conv, body:note | balance, message | 400 bad-amount「金额至少 0.01 积分」; 403 not-member; 404 no-conv; 400 need-single-target「暂时只支持一对一转账」; 400 insufficient「零钱积分不足，当前 」 | 1081 |
| 60 | POST | `/api/wallet/accept` | Bearer（缺失 401） | body:msg | balance, body, ok | — | 1116 |

## 约定

- 时间均为毫秒时间戳。
- 金额类字段（红包/转账）单位为「积分」，100 积分 = 1.00 积分显示值；钱包 balance 为最小单位。
- `/api/file/:fn` 只放行本人上传或其所在会话成员；`/yunye/files/` 裸链已改为 403。
- 账号注销：`DELETE /api/me`，body `{"pass": "..."}`，事务内清空该账号数据。
