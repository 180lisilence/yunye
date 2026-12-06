param(
  [Parameter(Mandatory=$true)][string]$VersionName,
  [Parameter(Mandatory=$true)][int]$VersionCode,
  [string]$Note = "",
  [switch]$SkipDevice,
  [string]$AppNo = "8",
  [int]$MinCode = 0,
  [switch]$NoPush
)
$ErrorActionPreference = 'Continue'
$root = $PSScriptRoot
$repo = Split-Path $root -Parent
$manifest = Join-Path $root 'AndroidManifest.xml'
$adb = 'D:\Android\Sdk\platform-tools\adb.exe'; if ($env:YUNYE_ADB) { $adb = $env:YUNYE_ADB }
$dev = 'A2LV6R1A11001684'
$py  = 'E:\tool\pythonpath\python.exe'; if ($env:YUNYE_PY) { $py = $env:YUNYE_PY }

# 1) 版本号唯一入口：Manifest
$s = [IO.File]::ReadAllText($manifest)
$s = [regex]::Replace($s, 'android:versionCode="\d+"', "android:versionCode=`"$VersionCode`"")
$s = [regex]::Replace($s, 'android:versionName="[^"]+"', "android:versionName=`"$VersionName`"")
[IO.File]::WriteAllText($manifest, $s, (New-Object Text.UTF8Encoding($false)))
Write-Host "[1/5] 版本 -> $VersionName ($VersionCode)"

# 2) 构建
& powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $root 'build.ps1')
if ($LASTEXITCODE -ne 0) { throw '构建失败' }
$apk = Join-Path $root "YunYe-$VersionName.apk"
if (-not (Test-Path $apk)) { throw "找不到产物 $apk" }

# 3) 装机
if (-not $SkipDevice) {
  & $adb -s $dev push $apk /data/local/tmp/yunye.apk | Out-Null
  & $adb -s $dev shell pm install -r -d /data/local/tmp/yunye.apk
  Write-Host "[2/5] 已安装到真机"
}

# 4) 上传 APK + version.json + 源码包，5) 推 GitHub
& $py (Join-Path $repo 'work\release.py') $VersionName $VersionCode $Note $(if($NoPush){'0'}else{'1'}) $AppNo $MinCode
if ($LASTEXITCODE -ne 0) { throw '发布脚本失败' }
Write-Host "[5/5] done"
