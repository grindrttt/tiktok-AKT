param(
    [Parameter(Mandatory)] [string] $Sdk,
    [Parameter(Mandatory)] [string] $Jdk,
    [Parameter(Mandatory)] [string] $BuildDir,
    [Parameter(Mandatory)] [string] $Apk
)
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = (Resolve-Path -LiteralPath $Jdk).Path
$tools = Join-Path $Sdk 'build-tools/36.0.0'
$platform = Join-Path $Sdk 'platforms/android-36/android.jar'
$BuildDir = [IO.Path]::GetFullPath($BuildDir)
$Apk = [IO.Path]::GetFullPath($Apk)
$classes = Join-Path $BuildDir 'classes'
$base = Join-Path $BuildDir 'base.apk'
$unsigned = Join-Path $BuildDir 'unsigned.apk'
$resources = Join-Path $BuildDir 'res.zip'
$key = Join-Path $BuildDir 'debug.jks'
New-Item -ItemType Directory -Force -Path $BuildDir, $classes | Out-Null

function Invoke-Tool($Path, $Arguments) {
    & $Path @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build tool failed: $Path ($LASTEXITCODE)" }
}

Invoke-Tool "$tools/aapt2.exe" @('compile', '--dir', "$PSScriptRoot/android/res", '-o', $resources)
Invoke-Tool "$tools/aapt2.exe" @('link', '-I', $platform, '--manifest', "$PSScriptRoot/android/AndroidManifest.xml", '-A', "$PSScriptRoot/public", '-o', $base, $resources)
Invoke-Tool "$env:JAVA_HOME/bin/javac.exe" @('--release', '8', '-classpath', $platform, '-d', $classes, "$PSScriptRoot/android/src/akt/studio/tiktok/MainActivity.java")
$compiled = @(Get-ChildItem -LiteralPath $classes -Filter '*.class' -Recurse | ForEach-Object FullName)
Invoke-Tool "$tools/d8.bat" (@('--lib', $platform, '--min-api', '26', '--output', $BuildDir) + $compiled)
Invoke-Tool "$env:JAVA_HOME/bin/jar.exe" @('uf', $base, '-C', $BuildDir, 'classes.dex')
Invoke-Tool "$tools/zipalign.exe" @('-f', '4', $base, $unsigned)
if (-not (Test-Path -LiteralPath $key)) {
    Invoke-Tool "$env:JAVA_HOME/bin/keytool.exe" @('-genkeypair', '-keystore', $key, '-alias', 'androiddebugkey', '-storepass', 'android', '-keypass', 'android', '-dname', 'CN=Android Debug', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000')
}
Invoke-Tool "$tools/apksigner.bat" @('sign', '--ks', $key, '--ks-pass', 'pass:android', '--v4-signing-enabled', 'false', '--out', $Apk, $unsigned)
Invoke-Tool "$tools/apksigner.bat" @('verify', '--verbose', $Apk)
