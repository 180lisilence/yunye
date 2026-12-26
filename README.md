# 云烨（YunYe）

> 自托管的类 QQ 即时通讯应用：Android 原生客户端 + Node.js 服务端 + SQLite，消息、文件、动态全部落在运营者自有服务器，不接第三方推送 / 统计 / 广告 SDK。
>
> 当前基线：**2.10.15 / versionCode 70**（2026-12-27）｜包名 `com.qqstyle.im`｜自建市场编号 **8**
> 仓库：https://github.com/180lisilence/yunye ｜历史安装包：https://github.com/180lisilence/yunye/releases

## 一、产品定位

- **目标场景**：小范围自用与演示；运营者本人掌握账号、数据与发布链路。
- **核心价值**：数据自主可控；纯离线命令行构建、零 Gradle / Maven、零第三方运行时依赖；覆盖聊天、关系链、动态、钱包积分、主题、更新的完整闭环。
- **非目标**：不做公网开放注册的大规模社交平台；站内积分不可充值、不可提现、不可兑换人民币；音视频通话当前仅预留信令，未接通媒体流。

## 二、技术栈

| 端 | 技术 | 说明 |
| --- | --- | --- |
| 客户端 | Android 原生 Java（命令行手工编译） | 48 个 Java 类（model/data/ui/app 四层）；UI 全部代码绘制，无图片资源；`--release 8`，min-sdk 24 / target-sdk 34 |
| 服务端 | Node.js + Express 4 + better-sqlite3 11 + ws 8 | pm2 进程 `yunye-api`，仅监听 `127.0.0.1:3210`，经 nginx 反代 |
| 数据库 | SQLite（WAL） | 18 张表，账号 / 会话 / 消息 / 关系链 / 动态 / 收藏 / 文件 / 钱包 |
| 实时通道 | WebSocket 长连接（主） + 长轮询（兜底） | 裸 Socket 实现 RFC6455 极简文本帧；WS 断线回退长轮询，鉴权失效走重登流程 |
| 构建链 | JDK 21 + Android build-tools 35.0.0 + android-34 平台 | 本地 zxing-core.jar；自签 keystore（不入库） |

## 三、功能清单

| 域 | 已实现能力 |
| --- | --- |
| 账号安全 | 注册 / 登录、token 持久化与自动登录、多设备会话列表与踢下线、改密、注销；本地凭据 Keystore AES-256-GCM 加密；服务端 scrypt 加盐慢哈希，旧口令登录后平滑升级 |
| 消息收发 | 单聊 / 群聊；文本 / 表情 / 图片 / 文件 / 语音；5 分钟内撤回；已读回执；正在输入；乐观发送 + 待发队列；本地 SQLite 离线浏览；逐条 / 批量转发；按消息 id 双通道去重 |
| 关系链 | 好友申请 / 接受 / 备注 / 分组 / 拉黑 / 搜索；扫码加好友 |
| 群组 | 创建、邀请、踢人、群主转让、改名、公告、单人禁言、成员列表；邀请 / 公告 / 踢人 / 改名 / 禁言 / 转让均按群主鉴权 |
| 动态 | 图文发布、点赞、评论、好友可见性、云端收藏、删除本人动态 |
| 钱包（积分） | 群红包、一对一转账、收款；事务化扣款入账，防超发 / 双收 / 自抢；并发压测通过 |
| 外观与体验 | 内置主题预设 + 外部 `theme.zip` 导入；深色模式三态；会话置顶 / 免打扰；消息与媒体本地检索；崩溃上报 |
| 更新 | 在线版本源 + 本地离线源；sha256 完整性校验；`minCode` 强制升级；`rollout` 按 uid 灰度分桶；覆盖安装保留数据与主题 |
| 运维 | 每日 03:30 备份（快照 + gzip + sha256，留 14 天，加密推 backup 分支）；每 5 分钟巡检，异常自动重启；只读备份恢复演练脚本 |

## 四、目录结构

```
README.md                       # 本文件
AndroidManifest.xml             # Activity / Service / Provider 声明（仅 Splash 导出）
build.ps1                       # 命令行构建脚本（中文路径自动拷到纯 ASCII 临时目录再拷回）
release.ps1                     # 发版辅助脚本
src/com/qqstyle/im/
  SplashActivity / LoginActivity / HomeActivity / GuideActivity   # 启动分流、登录、主页三页签、首次引导
  ChatActivity / GroupActivity / GroupsActivity / CreateGroupActivity
  AddFriendActivity / FriendRequestsActivity / MomentsActivity / FavoritesActivity
  ProfileActivity / WalletActivity / DevicesActivity / ScanActivity / SearchActivity
  AlbumActivity / ImageViewerActivity / SettingsActivity / MineActivity / LegalActivity
  ThemeActivity / CallActivity / NotifyService / ApkProvider / CrashLog
  model/  Msg / Conv                                  # 纯数据模型（最底层，零工程内依赖）
  data/   Api / Store / WsClient / Db / Prefs / Secure / Drafts / MediaUtil / Foreground / ShareFiles
  ui/     Ui / Widgets / Theme / ThemeManager / Updater / Pinyin / ShareQQ
res/values/strings.xml, styles.xml, drawable/ic_launcher.xml
tools/
  pub-update.ps1          # 改版本号 → 构建 → 打更新包 → adb 推送
  authz_test.py           # 越权接口自测
  gen_api_doc.py          # 由服务端路由生成 API 文档
  restore.sh / restore_drill.sh   # 正式恢复 / 只读恢复演练
server/
  server.js               # 服务端主程序（60 条路由）
  package.json
docs/                     # 架构、需求、缺口台账、方向调研、开发记录等
website/                  # 官网静态页（GitHub Pages 兜底页）
update/                   # 本地更新缓存（version.json / update.json / update.apk，不入源码仓跟踪）
```

## 五、本地构建

```
powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1
```

- 依赖（脚本顶部可改路径）：JDK、Android build-tools 35.0.0、`platforms/android-34/android.jar`、自签 keystore。
- 版本号唯一来源：`AndroidManifest.xml` 的 `versionCode` / `versionName`。
- 产物：`YunYe-<version>.apk`，与旧版同签名，可覆盖升级。
- 发版口径：编译 0 错误才投递；旧包只增不删。

## 六、服务端部署

| 路径 / 项 | 内容 |
| --- | --- |
| 运行文件 | `/www/wwwroot/yunye-api/server.js`（pm2 `yunye-api`，Node 20） |
| 数据库 | `/www/wwwroot/yunye-api/data/yunye.db`（WAL） |
| 上传文件 | `/www/wwwroot/yunye/files/`，nginx 裸链 403，按归属鉴权放行 |
| 反代 | nginx `/yunye/api/` → `127.0.0.1:3210`；`/yunye/ws` → 3210（Upgrade / Connection upgrade，`proxy_read_timeout 3600s`） |
| 基址 | `https://lizyi.asia/yunye/api/`，备用 `http://206.187.214.190/yunye/api/` |

鉴权：`Authorization: Bearer <token>`，媒体链接也可用 `?t=<token>`；401 带 `reason: no-token | session-not-found`；会话 180 天未活跃清理。

## 七、分发与更新通道

1. **ECS 更新器市场**：投递 `/www/wwwroot/updater/inbox/`，命名 `8_com.qqstyle.im_<code>_<版本>.apk`；扫描器每 60 秒重建 manifest 并签名。
2. **官网静态目录**：`version.json` + 最新 APK + `releases.json`；清单带 `sha256`、`minCode`、`rollout`。
3. **GitHub Release**：每个版本一个 tag `v<versionName>`，资产为 `YunYe-<versionName>.apk`，承载历史包。
4. **归档仓 / Gitee 镜像**：历史 APK 归档；Gitee 镜像同步源码与包。
5. **客户端更新判定**：先读本地离线包，再拉线上 `version.json`；哈希不符拒绝安装；低于 `minCode` 强制升级；`rollout` 按 uid 哈希分桶灰度。

## 八、安全与现状度量

- 越权自测 19 项通过：陌生人读私聊 / 动态评论 / 抢他人红包等均被 403 / 401 拒绝；附件按本人或会话成员放行。
- 服务端全部 SQL 走 `prepare` + `?` 占位，无字符串拼接；红包 / 转账 / 注销 / 改密均在事务内完成。
- 限流为单进程内存滑动窗口：注册每 IP 5 次 / 10 分；登录每 IP 60、每账号 15 次 / 10 分；上传每账号 60 次 / 10 分；超限 429。
- 已知约束：限流 / 在线状态为单进程内存态，多实例需换共享存储；附件存本机磁盘，未接对象存储；音视频流未接入。

## 九、文档索引

| 文档 | 内容 |
| --- | --- |
| `docs/开发记录.md` | 版本演进、各阶段修复与加固、发版与验收记录 |
| `docs/后期方向展望.md` | 常规 IM 补课路线 + 前沿差异化方向与分期建议 |
| `docs/AI开发对话总结记录.md` | AI 辅助开发的协作方式、阶段产出与遗留事项汇总 |
| `docs/架构与数据库设计.md` | 架构图、客户端分层、服务端结构、18 张表 ER 与部署目录 |
| `docs/架构-依赖关系与分层解耦-2.10.15.md` | 48 类依赖图、四层单向依赖矩阵、环与穿透根因、本轮解耦改动与后续拆分路线 |
| `docs/需求与路线.md` | 用户故事、功能优先级与验收口径、版本路线图 |
| `docs/API.md` | 接口清单、参数、返回与错误码（由路由自动生成） |
| `docs/缺口筛查-2.10.5.md` | 静态走读缺口台账（高 / 中 / 低分级）与修复建议 |
| `docs/下一步开发方向调研-2.10.6.md` | 对标主流 IM 的 30 项缺口与分期路线 |
| `docs/前沿方向探索-2.10.6.md` | AI 原生、身份自持、新交互、隐私计算等前沿命题 |
| `docs/转交待办-2.10.7.md` | 接手必读：工程概览、版本基线、待实测项与禁区 |

## 十、测试账号（回归长期保留，勿删）

| 账号 | 密码 | uid | 昵称 |
| --- | --- | --- | --- |
| `emutest01` | `***` | 9 | 模拟器测试 |
| `emutest02` | `***` | 10 | 对方测试 |

私聊 conv=9（成员 9、10）；群 `BB2-UI-Group` conv=5。压测 / 注销一律用新建临时账号，跑完清理。
