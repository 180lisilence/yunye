# 一条命令"推送新版本"：改版本号 -> 构建 -> 放到 update/ -> adb 推到手机 -> 重启应用
# 用法：
#   powershell -ExecutionPolicy Bypass -File <本目录>\pub-update.ps1 -VersionName 1.5.0 -VersionCode 6
#   powershell -ExecutionPolicy Bypass -File <本目录>\pub-update.ps1 -VersionName 1.5.0 -VersionCode 6 -Note "修了 xx"
# 之后用户在手机上：设置 -> 检查更新 -> 立即更新 -> 系统界面点"继续安装"->"允许本次安装"，即完成升级，数据保留。

param(
    [Parameter(Mandatory = $true)][string]$VersionName,
    [Parameter(Mandatory = $true)][int]$VersionCode,
    [string]$Note = "常规更新：体验与稳定性优化。",
    [string]$Device = "A2LV6R1A11001684"
)

$ErrorActionPreference = 'Continue'
$tools = $PSScriptRoot
$root = Split-Path $tools -Parent   # qqbase/
$repo = Split-Path $root -Parent    # 工程根
$out  = Join-Path $repo 'update'
$adb  = 'D:\Android\Sdk\platform-tools\adb.exe'; if ($env:YUNYE_ADB) { $adb = $env:YUNYE_ADB }
$manifest = Join-Path $root 'AndroidManifest.xml'
$build = Join-Path $root 'build.ps1'

# 1) 版本号写进 manifest
$s = [IO.File]::ReadAllText($manifest)
$s = [regex]::Replace($s, 'android:versionCode="\d+"', "android:versionCode=`"$VersionCode`"")
$s = [regex]::Replace($s, 'android:versionName="[^"]*"', "android:versionName=`"$VersionName`"")
[IO.File]::WriteAllText($manifest, $s, (New-Object Text.UTF8Encoding($false)))
Write-Host "[1/5] manifest 版本号 -> $VersionName ($VersionCode)"

# 2) build.ps1 产物名跟着版本走
$b = [IO.File]::ReadAllText($build)
$b = [regex]::Replace($b, 'YunYe-[0-9.]+\.apk', "YunYe-$VersionName.apk")
[IO.File]::WriteAllText($build, $b, (New-Object Text.UTF8Encoding($false)))

# 3) 构建
& powershell -NoProfile -ExecutionPolicy Bypass -File $build 2>&1 | Select-String 'BUILD OK|失败|error'
if ($LASTEXITCODE -ne 0) { throw '构建失败，已中止推送' }
$apk = Join-Path $root "YunYe-$VersionName.apk"
if (-not (Test-Path $apk)) { throw "未找到产物 $apk" }

# 4) 组装更新包
New-Item -ItemType Directory -Force -Path $out | Out-Null
Copy-Item $apk (Join-Path $out 'update.apk') -Force
$json = [ordered]@{ versionCode = $VersionCode; versionName = $VersionName; note = $Note } | ConvertTo-Json
[IO.File]::WriteAllText((Join-Path $out 'update.json'), $json, (New-Object Text.UTF8Encoding($false)))
Write-Host "[2/5] 更新包已生成：$apk"

# 5) 推到手机的应用私有外部目录
& $adb -s $Device shell mkdir -p /sdcard/Android/data/com.qqstyle.im/files/update | Out-Null
& $adb -s $Device push (Join-Path $out 'update.apk') '/sdcard/Android/data/com.qqstyle.im/files/update/update.apk' 2>&1 | Out-Null
& $adb -s $Device push (Join-Path $out 'update.json') '/sdcard/Android/data/com.qqstyle.im/files/update/update.json' 2>&1 | Out-Null
Write-Host "[3/5] 已推送更新包到手机"
& $adb -s $Device shell am force-stop com.qqstyle.im
& $adb -s $Device shell am start -n com.qqstyle.im/.SplashActivity | Out-Null
Write-Host "[4/5] 已重启应用"
Write-Host "[5/5] 完成。手机上：设置 -> 检查更新 -> 立即更新 -> 继续安装 -> 允许本次安装"
