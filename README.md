# QQStyle 1.0.0（QQ 视觉复刻基础版）

Android 原生工程，纯 Java + 代码绘制 UI，**零第三方依赖、零 Gradle**，用 build-tools 直接产出 APK。

## 构建

```
powershell -NoProfile -ExecutionPolicy Bypass -File E:\new-address\qq8\qqbase\build.ps1
```

产物：`E:\new-address\qq8\qqbase\QQStyle-1.0.0.apk`

链路：aapt2 compile → aapt2 link（生成 R.java）→ javac(--release 8) → d8 → jar 装 dex → zipalign → apksigner。

## 目录

```
qqbase/
├─ AndroidManifest.xml      5 个 activity，竖屏
├─ build.ps1                离线构建 + 首次自动生成 qqstyle.keystore
├─ res/values/{strings,styles}.xml
├─ res/drawable/ic_launcher.xml   矢量启动图标
├─ src/com/qqstyle/im/
│  ├─ SplashActivity.java   启动页（蓝底 QQ 标识，1.2s 跳登录）
│  ├─ LoginActivity.java    登录页（账号/密码/安全登录/其他登录方式）
│  ├─ HomeActivity.java     主界面（消息/联系人/动态 三页签）
│  ├─ ChatActivity.java     聊天页（左右气泡、输入栏、发送）
│  ├─ SettingsActivity.java 设置（账号/通用/退出登录）
│  ├─ ProfileActivity.java  个人资料
│  ├─ ui/Ui.java            颜色、dp、圆角、头像、图标（Canvas 绘制）、标题栏
│  ├─ ui/Widgets.java       列表行、分组头、设置行、会话行
│  └─ data/Demo.java        演示数据（会话/联系人/动态/聊天记录）
└─ out/                     构建中间产物
```

## 视觉口径

- 主蓝 `#12B7F5`，页面灰 `#F2F2F2`，分隔线 `#EDEDED`，次要文字 `#8C8C8C`
- 标题栏 50dp 蓝底白字、底栏 54dp 白底三页签、会话行 66dp、设置行 62dp
- 头像为色块圆/圆角方 + 名字后两字；所有图标由 `Ui.Ico` 用 Path 绘制，不引用位图

## 身份

包名 `com.qqstyle.im`，versionName 1.0.0，签名 keystore `qqstyle.keystore`（别名 qqstyle）。
与线上 QQ 的包名/签名完全独立，可与真 QQ 共存，互不覆盖。

## 后续改动入口

- 加页面：`AndroidManifest.xml` 注册 + 新建 Activity + `Ui.titleBar` 起头
- 改配色：`Ui.java` 顶部常量
- 换数据：`Demo.java`
- 换图标：`Ui.Ico.onDraw` 的 switch 里加 case

## 主题包（1.1.0 新增）

**入口**：消息页左上头像 → 抽屉 → 设置 → 通用 → 主题与外观。

**能力**
- 内置预设：默认蓝 / 深海蓝 / 夜间模式 / 极光绿（代码内置，可直接应用）。
- 外部导入：主题页底部「导入主题包（.zip）」→ 系统文件选择器选 zip → 解压到 `filesDir/themes/<id>/` → 列表出现 → 点「应用」立即生效。
- 外部主题可「删除」，卸载应用即全部清理；导入失败会提示原因（无 theme.json / JSON 非法）。

**压缩包结构**（zip 根目录放 theme.json，可再套一层文件夹）
```
sunset.zip
└── theme.json
```

**theme.json 字段**（全部可选，缺省沿用默认蓝；颜色支持 `#RRGGBB` 或 `#AARRGGBB`）

| 字段 | 作用 | 默认 |
| --- | --- | --- |
| id / name / author | 标识与显示名（id 只留 a-z0-9_-，重名内置会加 -ext） | theme / theme |
| primary / primaryDark | 主色：标题栏、页签选中、按钮、我的气泡 | #12B7F5 |
| pageBg / cardBg / chatBg / tabBg | 页面底 / 卡片 / 聊天底 / 底栏 | #F2F2F2 / #FFF / #EDEDED / #FFF |
| textMain / textSub / textHint / divider | 主文字 / 次要 / 提示 / 分隔线 | #1A1A1A / #8C8C8C / #B2B2B2 / #EDEDED |
| myBubble / myBubbleText | 我方气泡底色与字色 | primary / #FFF |
| otherBubble / otherBubbleText | 对方气泡底色与字色 | #FFF / #1A1A1A |
| tabSelected / tabNormal / unread | 页签选中 / 未选中 / 红点 | primary / #8C8C8C / #F25D5D |
| titleH / convRowH / settingRowH | 标题栏 / 会话行 / 设置行高度(dp) | 50 / 66 / 62 |
| bubbleRadius | 气泡圆角(dp) | 8 |
| avatarSquare | 头像是否统一圆角方形（true/false） | false |

**实现位置**
- `ui/Theme.java`：主题数据结构 + JSON 读写 + 颜色解析。
- `ui/ThemeManager.java`：内置预设、扫描 `filesDir/themes`、导入解压（含 zip-slip 防护）、激活状态存 `SharedPreferences("qqstyle_theme")`。
- `Ui.apply(Theme)`：把主题灌进 `Ui` 的静态颜色/尺寸，所有界面控件读这些静态值，因此新增控件天然跟随主题。
- 每个 Activity 的 `onCreate` 首行调 `ThemeManager.init(this)`；切换主题后走 Splash 重启（`logged_in` 为 true 时直接回主页）。

**后续可做的内置包**：把 `assets/theme.zip` 在首启时解到 `filesDir/themes/packed/`（或直接把 theme.json 打进 assets），即可实现「主题包内置进软件」；数据结构与外部包完全一致，无需改动 UI 层。

**示例包**：`E:\new-address\qq8\themes\sunset.zip`（落日橙）、`ink.zip`（水墨黑，方头像+直角气泡）、`violet.zip`（葡萄紫，大圆角）。
## 应用内更新（1.2.0 起）

**流程**
1. 开发者侧：`powershell -ExecutionPolicy Bypass -File E:\new-address\qq8\pub-update.ps1 -VersionName 1.5.0 -VersionCode 6 -Note "更新说明"`（自动改版本号 → 构建 → 生成 `update/` 包 → adb 推到手机 → 重启应用）。
2. 手机侧：设置 → 通用 → 检查更新 → 弹窗显示「发现新版本 x.x.x / 当前版本 x.x.x / 更新说明」→ 立即更新 → 系统安装器「继续安装」→「允许本次安装」→ 完成。覆盖安装，聊天记录与主题设置全部保留。

**更新包位置**（应用自己可读，无需存储权限）
```
/sdcard/Android/data/com.qqstyle.im/files/update/update.apk
/sdcard/Android/data/com.qqstyle.im/files/update/update.json   {"versionCode":6,"versionName":"1.5.0","note":"..."}
```
内部 `files/update/` 同样支持（两处都扫，先内部后外部）。

**实现**
- `ui/Updater.java`：扫描 update 目录 → 比对 `versionCode` → 弹框 → 拷贝 apk 到 `cacheDir/apk/update.apk` → 通过自有 `ApkProvider`（`content://com.qqstyle.im.apks/update.apk`）交给系统安装器。
- `ApkProvider.java`：只暴露这一个 apk 文件，`exported=false` + `grantUriPermissions`，不给其他应用留读文件的入口。
- `AndroidManifest.xml`：`REQUEST_INSTALL_PACKAGES` 权限；`canRequestPackageInstalls()` 为 false 时跳「安装未知应用」授权页。
- 首次使用需在系统里允许「QQ风格」安装应用；荣耀/华为机还会弹一次「未经安全审核 → 继续安装 → 允许本次安装」，这是系统对非市场渠道应用的固定拦截，应用层无法跳过。

**版本记录**：1.1.0 主题包 → 1.2.0 应用内更新 → 1.3.0 更新通道实测 → 1.4.0 弹窗补系统步骤提示。