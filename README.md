# 云烨（YunYe）2.10.2

Android 原生即时通讯客户端，UI 由代码绘制（无图片资源），**零第三方依赖、零 Gradle**，直接用 build-tools 离线产出 APK。

- 仓库：https://github.com/180lisilence/yunye
- 历史版本安装包：https://github.com/180lisilence/yunye/releases （每个版本一个 tag `vX.Y.Z` + 对应 `YunYe-X.Y.Z.apk`）
- 更新分发：https://lizyi.asia/yunye/version.json （托管在自有服务器，nginx 静态目录 `/www/wwwroot/yunye/`）

## 构建

```
powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1
```

依赖（脚本顶部可改路径）：JDK、Android build-tools 35.0.0、`platforms/android-34/android.jar`、自签 keystore（不入库，首次运行 `keytool` 自动生成）。

产物：`YunYe-<version>.apk`（包名 `com.qqstyle.im`，与旧版同签名，可覆盖升级）。

## 目录

```
AndroidManifest.xml      # 5 个 Activity + ApkProvider（更新包分发）
res/values/strings.xml   # app 名称「云烨」
res/values/styles.xml    # 主题样式（启动页 / 主界面）
res/drawable/ic_launcher.xml
src/com/qqstyle/im/
  SplashActivity         # 启动页，1.2s 后按登录态进主页或登录页
  LoginActivity          # 账号 / 密码 / 安全登录
  HomeActivity           # 消息 / 联系人 / 动态 三页签 + 左侧抽屉 + 未读汇总
  ChatActivity           # 会话聊天（与列表共用同一份数据）
  SettingsActivity       # 设置（含主题与外观、检查更新）
  ProfileActivity        # 个人资料
  ThemeActivity          # 主题库：内置预设 + 导入 theme.zip
  ApkProvider            # 只暴露 cache/apk/update.apk 给系统安装器
  data/Demo.java         # 演示数据（会话与消息同源）
  ui/Ui.java             # 颜色/尺寸静态值 + 代码绘制图标 + 头像
  ui/Widgets.java        # 会话行/设置行/分组头/角标
  ui/Theme.java          # 主题数据结构 + JSON 读写
  ui/ThemeManager.java   # 内置预设 + 外部包导入 + 激活状态
  ui/Updater.java        # 在线检查更新 + 下载 + 拉起安装器
tools/pub-update.ps1     # 一键改版本 → 构建 → 打更新包 → adb 推到手机
```

## 版本记录

| 版本 | 内容 |
| --- | --- |
| 1.0.0 | QQ 视觉复刻基础版：6 页骨架、会话/聊天同源、红点与预览修正 |
| 1.1.0 | 主题包机制：内置 4 套预设 + 外部 `theme.zip` 导入、应用、删除 |
| 1.2.0 | 应用内更新：本地 update 包、`ApkProvider` 覆盖安装 |
| 1.3.0 | 更新通道实测 |
| 1.4.0 | 更新弹窗补系统安装步骤提示 |
| 1.5.0 | 品牌更名「云烨」、更新改走线上服务器 |
| 1.6.0 | 启动静默检查线上更新、下载进度、服务器分发目录 |
| 1.7.0 | 个人资料统一为「云烨用户 / 云烨号」，更新通道稳定 |
| 1.8.0 | 第一批真实功能：账号体系、SQLite 消息存储、真实会话与未读、长轮询实时收发、已读回执 |
| 1.8.1 | 登录失败提示改中文分级（账号或密码不正确 / 网络超时 / 连不上服务器…），设置页加退出登录 |
| 1.8.2 | 修复自己发的消息出现两条：回执到达时用服务器消息替换本地乐观消息，启动时清理遗留的未确认消息 |

## 主题包

入口：消息页左上头像 → 抽屉 → 设置 → 通用 → 主题与外观 → 导入主题包（.zip）。

```
sunset.zip
└── theme.json
```

`theme.json` 字段（全部可选，缺省沿用默认蓝；颜色支持 `#RRGGBB` / `#AARRGGBB`）：

| 字段 | 作用 | 默认 |
| --- | --- | --- |
| id / name / author | 标识与显示名 | theme |
| primary / primaryDark | 标题栏、页签选中、按钮、我的气泡 | #12B7F5 |
| pageBg / cardBg / chatBg / tabBg | 页面底 / 卡片 / 聊天底 / 底栏 | #F2F2F2 / #FFF / #EDEDED / #FFF |
| textMain / textSub / textHint / divider | 文字层级与分隔线 | #1A1A1A / #8C8C8C / #B2B2B2 / #EDEDED |
| myBubble / myBubbleText / otherBubble(Text) | 气泡配色 | 跟随主色 |
| tabSelected / tabNormal / unread | 页签与红点 | 跟随主色 |
| titleH / convRowH / settingRowH / bubbleRadius | 尺寸(dp) | 50 / 66 / 62 / 8 |
| avatarSquare | 头像统一圆角方形 | false |

导入后写入 `filesDir/themes/<id>/`，卸载即清理；内置预设不可删除。


## 1.8.0 第一批功能（真实链路）

| 能力 | 实现 |
| --- | --- |
| 账号体系 | 注册 / 登录 / token 持久化 / 自动登录；密码 `sha256("yunye:"+pass)` 存库 |
| 消息存储 | 客户端 `SQLite`（`data/Db.java`：convs + msgs 两表），服务端 `better-sqlite3`（/www/wwwroot/yunye-api/data/yunye.db） |
| 真实会话列表 | 最后一条消息、未读数、时间排序全部来自服务端；打开会话即回执已读；点「消息」页签批量清零 |
| 实时通道 | 客户端长轮询 `GET /api/poll`（服务端挂起 25s，来消息即返回，实测 1~3s 上屏）；服务端同时提供 WebSocket `/yunye/ws` 备用 |

演示账号（服务端已种子）：`yunye / 123456`（云烨用户）、`zhang / 123456`（张宇航）、`mama / 123456`（妈妈）、`chenchen / 123456`（陈晨）。三人群「云烨 团队」与两条单聊自带历史消息。

API（`https://lizyi.asia/yunye/api/`，除 register/login 外都要 `Authorization: Bearer <token>`）：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | register | 注册，返回 token |
| POST | login | 登录，返回 token |
| GET | conversations | 会话列表（含 last / unread / members） |
| GET | messages?conv=&before=&limit= | 拉历史消息 |
| POST | messages | 发消息 `{conv, body, clientId}`，clientId 去重 |
| POST | read | 已读回执 `{conv, lastId}` |
| GET | poll?since= | 长轮询新消息 |
| GET | users?q= | 搜索用户 |
| POST | direct | 打开单聊会话 |
| GET | health | 健康检查 |

启动参数登录（便于自动化/桌面快捷方式）：`am start -n com.qqstyle.im/.SplashActivity --es account <账号> --es password <密码>`，启动页后台直接登录并进主页。
## 在线更新

1. 服务端目录 `https://lizyi.asia/yunye/`：
   - `version.json`：`{"versionCode":7,"versionName":"1.6.0","apk":"YunYe-1.6.0.apk","note":"..."}`
   - `YunYe-1.6.0.apk`
2. 客户端 `Updater.CHANNEL` 依次尝试域名与 IP 直连；启动时静默检查，设置页可手动检查。
3. 有新版：弹窗 → 下载（进度条）→ `ApkProvider` 交给系统安装器覆盖安装，数据保留。
4. 荣耀/华为机首次安装需在系统界面点「继续安装」→「允许本次安装」，属系统对非市场渠道应用的固定拦截。

## 快速发版

```
powershell -ExecutionPolicy Bypass -File E:\new-address\qq8\pub-update.ps1 -VersionName 1.7.0 -VersionCode 8 -Note "更新说明"
```

随后把生成的 `update/update.apk` 与 `version.json` 上传到服务器 `/www/wwwroot/yunye/`（文件名改成 `YunYe-<version>.apk` 并同步 `version.json` 的 `apk` 字段）。

## 版本归档（GitHub Releases）

每个版本一个 Release：tag `v<versionName>`（指向该版本的 `release <versionName>` 提交），资产为 `YunYe-<versionName>.apk`。入口：

```
https://github.com/180lisilence/yunye/releases
```

`release.ps1` 发版时会自动调用 `work/release.py`，其中第 6 步通过服务器上的 `/root/.gh_token` 调 GitHub REST API 建 Release 并上传当版 apk；同名 tag 已存在则跳过建 Release、仅补传附件。服务器分发目录仍只保留最新包，历史包由 Releases 承载。

## 1.9.0 第二批功能（当前版本）

- 消息类型：文本 / 表情 / 图片 / 文件 / 语音。ChatActivity 里 `+` 面板选图片、文件、语音；语音点击麦克风开始、再点结束，AAC 录制后上传。
- 上传接口 `POST /api/upload?kind=&name=`（原始字节，上限 25MB），文件落在 `/www/wwwroot/yunye/files/`，经 nginx `location ^~ /yunye/files/` 对外提供；消息表新增 media_url/media_name/media_size/media_dur。
- 好友：`/api/friends/request|requests|accept|remove`、`/api/friends`；客户端「加好友」按云烨号搜索、「新朋友」列表一键同意、联系人页渲染真实好友并可直接开聊。
- 群聊：`/api/groups`、`/api/groups?conv=`、`invite|kick|leave|rename|announce`；客户端「创建群聊」勾选好友建群，群设置页可改群名、发公告、邀请、移出、退群。
- 通知：`NotifyService` 前台常驻（dataSync）+ Android 13 通知权限，界面不在前台时新消息进通知栏，点击直达会话。
