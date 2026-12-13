param(
    [string] $Sdk = $env:ANDROID_HOME,
    [string] $Jdk = $env:JAVA_HOME,
    [string] $BuildDir = (Join-Path $PSScriptRoot 'build'),
    [string] $Apk = '',
    [string] $SigningKey = ''
)

$ErrorActionPreference = 'Stop'
if (-not $Sdk) { throw 'Set ANDROID_HOME or pass -Sdk with the Android SDK path.' }
if (-not $Jdk) { throw 'Set JAVA_HOME or pass -Jdk with the JDK 17 path.' }
$sdkPath = (Resolve-Path -LiteralPath $Sdk).Path
$jdkPath = (Resolve-Path -LiteralPath $Jdk).Path
$tools = Join-Path $sdkPath 'build-tools/36.0.0'
$android = Join-Path $sdkPath 'platforms/android-36/android.jar'
$BuildDir = [IO.Path]::GetFullPath($BuildDir)
if (-not $Apk) { $Apk = Join-Path $BuildDir 'TikTok-AKT-0.3.0.apk' }
$Apk = [IO.Path]::GetFullPath($Apk)
$createdKey = -not $SigningKey
if ($createdKey) { $SigningKey = Join-Path $BuildDir 'debug.jks' }
$SigningKey = [IO.Path]::GetFullPath($SigningKey)
if (-not $createdKey -and -not (Test-Path -LiteralPath $SigningKey -PathType Leaf)) {
    throw "Signing key not found: $SigningKey"
}
if (-not (Test-Path -LiteralPath $android -PathType Leaf)) { throw 'Android SDK Platform 36 is required.' }
if (-not (Test-Path -LiteralPath "$tools/aapt2.exe" -PathType Leaf)) { throw 'Android Build Tools 36.0.0 is required.' }

function Invoke-BuildTool($Executable, $ToolArguments) {
    & $Executable @ToolArguments
    if ($LASTEXITCODE -ne 0) { throw "Build tool failed: $Executable ($LASTEXITCODE)" }
}

# Each build compiles into its own scratch directory so old classes cannot enter the new APK.
$tempRoot = Join-Path $BuildDir ('compile-' + [guid]::NewGuid().ToString('N'))
$classes = Join-Path $tempRoot 'classes'
$java = Join-Path $tempRoot 'generated'
$resources = Join-Path $tempRoot 'res.zip'
$base = Join-Path $tempRoot 'base.apk'
$unsigned = Join-Path $tempRoot 'unsigned.apk'
$staged = Join-Path $tempRoot 'signed.apk'
$previousJava = $env:JAVA_HOME
try {
    $env:JAVA_HOME = $jdkPath
    New-Item -ItemType Directory -Force -Path $BuildDir, $classes, $java, ([IO.Path]::GetDirectoryName($Apk)) | Out-Null
    Invoke-BuildTool "$tools/aapt2.exe" @('compile', '--dir', "$PSScriptRoot/android/res", '-o', $resources)
    Invoke-BuildTool "$tools/aapt2.exe" @('link', '-I', $android, '--manifest', "$PSScriptRoot/android/AndroidManifest.xml",
        '--java', $java, '-o', $base, $resources)
    $sources = @(Get-ChildItem -LiteralPath "$PSScriptRoot/android/src", $java -Recurse -Filter '*.java' -File | ForEach-Object FullName)
    Invoke-BuildTool "$jdkPath/bin/javac.exe" (@('-encoding', 'UTF-8', '--release', '8', '-classpath', $android, '-d', $classes) + $sources)
    $compiled = Join-Path $tempRoot 'compiled.jar'
    Invoke-BuildTool "$jdkPath/bin/jar.exe" @('cf', $compiled, '-C', $classes, '.')
    Invoke-BuildTool "$tools/d8.bat" @('--lib', $android, '--min-api', '26', '--output', $tempRoot, $compiled)
    Invoke-BuildTool "$jdkPath/bin/jar.exe" @('uf', $base, '-C', $tempRoot, 'classes.dex')
    Invoke-BuildTool "$tools/zipalign.exe" @('-f', '4', $base, $unsigned)
    if (-not (Test-Path -LiteralPath $SigningKey -PathType Leaf)) {
        Invoke-BuildTool "$jdkPath/bin/keytool.exe" @('-genkeypair', '-keystore', $SigningKey, '-alias', 'androiddebugkey',
            '-storepass', 'android', '-keypass', 'android', '-dname', 'CN=Android Debug', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000')
    }
    Invoke-BuildTool "$tools/apksigner.bat" @('sign', '--ks', $SigningKey, '--ks-key-alias', 'androiddebugkey',
        '--ks-pass', 'pass:android', '--v4-signing-enabled', 'false', '--out', $staged, $unsigned)
    Invoke-BuildTool "$tools/apksigner.bat" @('verify', '--verbose', $staged)
    Copy-Item -LiteralPath $staged -Destination $Apk -Force
    Write-Output "Built: $Apk"
} finally {
    $env:JAVA_HOME = $previousJava
    # Delete only the scratch directory created inside this build directory.
    if (Test-Path -LiteralPath $tempRoot -PathType Container) {
        $actual = (Resolve-Path -LiteralPath $tempRoot).Path
        $allowed = (Resolve-Path -LiteralPath $BuildDir).Path.TrimEnd('\', '/') + [IO.Path]::DirectorySeparatorChar
        if ($actual.StartsWith($allowed, [StringComparison]::OrdinalIgnoreCase) -and
            ([IO.Path]::GetFileName($actual) -match '^compile-[0-9a-f]{32}$')) {
            Remove-Item -LiteralPath $actual -Recurse -Force
        }
    }
}
