# 云烨 API 接口清单

服务端 `server/server.js`（Express + better-sqlite3），基址 `https://lizyi.asia/yunye/api/`。
鉴权方式：请求头 `Authorization: Bearer <token>`；401 时返回 `reason: no-token | session-not-found`。

## HTTP

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| GET | `/api/health` | 公开 | 160 |
| POST | `/api/register` | 公开 | 162 |
| POST | `/api/login` | 公开 | 176 |
| POST | `/api/logout` | 需登录（Bearer） | 185 |
| GET | `/api/conversations` | 需登录（Bearer） | 190 |
| GET | `/api/messages` | 需登录（Bearer） | 212 |
| GET | `/api/poll` | 需登录（Bearer） | 222 |
| POST | `/api/messages` | 需登录（Bearer） | 242 |
| POST | `/api/read` | 需登录（Bearer） | 271 |
| POST | `/api/typing` | 需登录（Bearer） | 282 |
| GET | `/api/typing` | 需登录（Bearer） | 291 |
| GET | `/api/reads` | 需登录（Bearer） | 299 |
| GET | `/api/users` | 需登录（Bearer） | 307 |
| POST | `/api/direct` | 需登录（Bearer） | 313 |
## 文件上传

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/upload` | 需登录（Bearer） | 330 |
## 好友

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/friends/request` | 需登录（Bearer） | 346 |
| GET | `/api/friends/requests` | 需登录（Bearer） | 364 |
| POST | `/api/friends/accept` | 需登录（Bearer） | 371 |
| POST | `/api/friends/remove` | 需登录（Bearer） | 381 |
## 群管理

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/groups` | 需登录（Bearer） | 389 |
| GET | `/api/groups` | 需登录（Bearer） | 404 |
| POST | `/api/groups/invite` | 需登录（Bearer） | 414 |
| POST | `/api/groups/kick` | 需登录（Bearer） | 435 |
| POST | `/api/groups/leave` | 需登录（Bearer） | 454 |
| POST | `/api/groups/rename` | 需登录（Bearer） | 477 |
| POST | `/api/groups/announce` | 需登录（Bearer） | 492 |
## 消息撤回 / 搜索

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/messages/recall` | 需登录（Bearer） | 504 |
| GET | `/api/search` | 需登录（Bearer） | 516 |
## 会话偏好：置顶/免打扰/清空

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/convs/pref` | 需登录（Bearer） | 529 |
| POST | `/api/convs/clear` | 需登录（Bearer） | 538 |
## 好友备注 / 分组 / 黑名单

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| GET | `/api/friends` | 需登录（Bearer） | 559 |
| POST | `/api/friends/remark` | 需登录（Bearer） | 569 |
| POST | `/api/friends/block` | 需登录（Bearer） | 580 |
## 群禁言 / 群主转让

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| GET | `/api/groups/media` | 需登录（Bearer） | 593 |
| POST | `/api/groups/mute` | 需登录（Bearer） | 604 |
| POST | `/api/groups/transfer` | 需登录（Bearer） | 619 |
## 动态（朋友圈）

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/moments` | 需登录（Bearer） | 645 |
## * 动态可见性：本人或好友可见，其余一律不可见。

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| GET | `/api/moments` | 需登录（Bearer） | 682 |
| POST | `/api/moments/like` | 需登录（Bearer） | 692 |
| POST | `/api/moments/comment` | 需登录（Bearer） | 704 |
| GET | `/api/moments/comments` | 需登录（Bearer） | 716 |
## 收藏（云端同步）

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/favs` | 需登录（Bearer） | 731 |
| GET | `/api/favs` | 需登录（Bearer） | 739 |
| POST | `/api/favs/clear` | 需登录（Bearer） | 745 |
| GET | `/api/me` | 需登录（Bearer） | 751 |
| POST | `/api/me/profile` | 需登录（Bearer） | 757 |
| POST | `/api/me/password` | 需登录（Bearer） | 770 |
| GET | `/api/sessions` | 需登录（Bearer） | 781 |
## * 登录态自检：客户端启动或 401 后调用，用来区分“会话不存在”和“没带 token”。

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| GET | `/api/session/state` | 需登录（Bearer） | 788 |
| POST | `/api/sessions/kick` | 需登录（Bearer） | 794 |
## 崩溃上报（写入需登录 token，读取需管理员 Key）

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/crash` | 需登录（Bearer） | 821 |
| GET | `/api/crash/list` | 公开 | 830 |
## 站内零钱：红包

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| POST | `/api/wallet/redpacket` | 需登录（Bearer） | 871 |
| POST | `/api/wallet/grab` | 需登录（Bearer） | 902 |
## 站内钱包：转账 / 收款

| 方法 | 路径 | 鉴权 | 源码行 |
| --- | --- | --- | --- |
| GET | `/api/wallet` | 需登录（Bearer） | 943 |
| POST | `/api/wallet/transfer` | 需登录（Bearer） | 949 |
| POST | `/api/wallet/accept` | 需登录（Bearer） | 984 |

总计 57 条路由。