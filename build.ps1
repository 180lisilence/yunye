$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
$root = $PSScriptRoot
$repo = Split-Path $root -Parent
# 构建机工具路径可用环境变量覆盖；缺省回退到本机默认安装位置。
$jdk = 'D:\TOOL\jdk'; if ($env:YUNYE_JDK) { $jdk = $env:YUNYE_JDK }
$bt  = 'D:\TOOL\Android\Sdk\build-tools\35.0.0'; if ($env:YUNYE_BT) { $bt = $env:YUNYE_BT }
$aj  = 'D:\Android\Sdk\platforms\android-34\android.jar'; if ($env:YUNYE_AJ) { $aj = $env:YUNYE_AJ }
$zx   = Join-Path $repo 'lib\zxing-core.jar'
# 签名口令优先取环境变量 YUNYE_KS_PASS，避免口令明文写死在脚本里；未设置时回退现有 keystore 口令以保持离线可构建。
$ksPass = '${YUNYE_KS_PASS}'; if ($env:YUNYE_KS_PASS) { $ksPass = $env:YUNYE_KS_PASS }
# 版本号唯一来源：AndroidManifest.xml
$ver  = ([regex]::Match((Get-Content (Join-Path $root 'AndroidManifest.xml') -Raw), 'android:versionName="([^"]+)"').Groups[1].Value)
$apk  = Join-Path $root ("YunYe-$ver.apk")

# aapt2 无法处理含非 ASCII（中文）的路径：此时把工程拷到 %TEMP% 下纯 ASCII 目录构建，产物再拷回。
$asciiOnly = ($root -match '^[\x20-\x7E]+$')
$workRoot = $root
$cleanupWork = $false
if (-not $asciiOnly) {
    $workRoot = Join-Path $env:TEMP ('yunye-build-' + [guid]::NewGuid().ToString('N').Substring(0,8))
    New-Item -ItemType Directory -Force -Path $workRoot | Out-Null
    foreach ($d in @('src', 'res')) {
        Copy-Item (Join-Path $root $d) (Join-Path $workRoot $d) -Recurse -Force
    }
    Copy-Item (Join-Path $root 'AndroidManifest.xml') $workRoot -Force
    Copy-Item (Join-Path $root 'qqstyle.keystore') $workRoot -Force -ErrorAction SilentlyContinue
    $cleanupWork = $true
    Write-Host "[0/6] 路径含非 ASCII，使用临时构建目录: $workRoot"
}

$out  = Join-Path $workRoot 'out'
$env:JAVA_HOME = $jdk
$env:Path = "$jdk\bin;$bt;$env:Path"
# d8 default heap OOMs here (MuMu/qemu hold several GB, pagefile commit errno=1455) -> cap to 1G
$heapMb = '1024'
$env:JAVA_OPTS = ('-Xmx' + $heapMb + 'm')
$env:_JAVA_OPTIONS = ('-Xmx' + $heapMb + 'm')
Write-Host ('[0/6] JAVA_OPTS ' + $env:JAVA_OPTS)

New-Item -ItemType Directory -Force -Path $out | Out-Null
Remove-Item -Recurse -Force (Join-Path $out 'gen'), (Join-Path $out 'classes'), (Join-Path $out 'dex'), (Join-Path $out 'res.zip'), (Join-Path $out 'base.apk') -ErrorAction SilentlyContinue

Write-Host '[1/6] aapt2 compile 资源'
& "$bt\aapt2.exe" compile --dir (Join-Path $workRoot 'res') -o (Join-Path $out 'res.zip')
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile 失败' }

Write-Host '[2/6] aapt2 link 生成 R.java 与基础 APK'
& "$bt\aapt2.exe" link -o (Join-Path $out 'base.apk') -I $aj --manifest (Join-Path $workRoot 'AndroidManifest.xml') --java (Join-Path $out 'gen') (Join-Path $out 'res.zip') --auto-add-overlay --min-sdk-version 24 --target-sdk-version 34
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link 失败' }

Write-Host '[3/6] javac 编译'
New-Item -ItemType Directory -Force -Path (Join-Path $out 'classes') | Out-Null
$srcs = Get-ChildItem (Join-Path $workRoot 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$srcs += (Get-ChildItem (Join-Path $out 'gen') -Recurse -Filter *.java | ForEach-Object { $_.FullName })
& "$jdk\bin\javac.exe" --release 8 -encoding UTF-8 -cp "$aj;$zx" -d (Join-Path $out 'classes') $srcs 2>&1 | Out-String | Write-Host
if ($LASTEXITCODE -ne 0) { throw 'javac 失败' }

Write-Host '[4/6] d8 生成 classes.dex'
New-Item -ItemType Directory -Force -Path (Join-Path $out 'dex') | Out-Null
$jar = Join-Path $out 'classes.jar'
if (Test-Path $jar) { Remove-Item -Force $jar }
& "$jdk\bin\jar.exe" cf $jar -C (Join-Path $out 'classes') .
& "$bt\d8.bat" --release --min-api 24 --lib $aj --output (Join-Path $out 'dex') $jar $zx 2>&1 | Out-String | Write-Host
if ($LASTEXITCODE -ne 0) { throw 'd8 失败' }

Write-Host '[5/6] 装包 + zipalign'
Copy-Item (Join-Path $out 'base.apk') (Join-Path $out 'unsigned.apk') -Force
& "$jdk\bin\jar.exe" uf (Join-Path $out 'unsigned.apk') -C (Join-Path $out 'dex') classes.dex
if ($LASTEXITCODE -ne 0) { throw 'jar 装 dex 失败' }
& "$bt\zipalign.exe" -f -p 4 (Join-Path $out 'unsigned.apk') (Join-Path $out 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'zipalign 失败' }

Write-Host '[6/6] 签名'
$ks = Join-Path $workRoot 'qqstyle.keystore'
if (-not (Test-Path $ks)) {
    & "$jdk\bin\keytool.exe" -genkeypair -keystore $ks -alias qqstyle -keyalg RSA -keysize 2048 -validity 3650 `
        -storepass $ksPass -keypass $ksPass -dname 'CN=QQStyle, O=Lab, C=CN' 2>&1 | Out-String | Write-Host
    if ($LASTEXITCODE -ne 0) { throw 'keytool 失败' }
}
$signed = Join-Path $out 'signed.apk'
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:$ksPass --key-pass pass:$ksPass --ks-key-alias qqstyle `
    --out $signed (Join-Path $out 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'apksigner 失败' }
Copy-Item $signed $apk -Force
& "$bt\apksigner.bat" verify --print-certs $apk 2>&1 | Select-Object -First 8

if ($cleanupWork) { Remove-Item -Recurse -Force $workRoot -ErrorAction SilentlyContinue }
Write-Host ("BUILD OK -> {0}  {1:N0} bytes" -f $apk, (Get-Item $apk).Length)
