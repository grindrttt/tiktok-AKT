param(
    [Parameter(Mandatory)] [string] $HostApk,
    [Parameter(Mandatory)] [string] $Sdk,
    [Parameter(Mandatory)] [string] $Jdk,
    [Parameter(Mandatory)] [string] $Python,
    [string] $Output = (Join-Path $PSScriptRoot '../build/TikTok-AKT-1.0.0-host.apk'),
    [string] $Key
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$build = New-Item -ItemType Directory -Force (Join-Path $root 'build')
$scratch = New-Item -ItemType Directory -Path (Join-Path $build.FullName ('host-' + [guid]::NewGuid().ToString('N')))
$classes = New-Item -ItemType Directory (Join-Path $scratch.FullName 'classes')
$dexDir = New-Item -ItemType Directory (Join-Path $scratch.FullName 'dex')
$android = (Resolve-Path "$Sdk/platforms/android-36/android.jar").Path
$tools = (Resolve-Path "$Sdk/build-tools/36.0.0").Path
$base = (Resolve-Path -LiteralPath $HostApk).Path
$sdkJava = (Resolve-Path -LiteralPath $Jdk).Path
$icon = Join-Path $root 'android/res/drawable-nodpi/akt.png'
$demo = Join-Path $root 'android/res/raw/akt_demo.mp4'
$compiled = Join-Path $scratch.FullName 'akt.jar'
$unsigned = Join-Path $scratch.FullName 'unsigned.apk'
$aligned = Join-Path $scratch.FullName 'aligned.apk'
$signed = Join-Path $scratch.FullName 'signed.apk'
if (!$Key) { $Key = Join-Path $build.FullName 'akt-host-testing.jks' }

function Run([string] $Program, [string[]] $ArgList) {
    & $Program @ArgList
    if ($LASTEXITCODE) { throw "Tool failed ($LASTEXITCODE): $Program" }
}

$previousJava = $env:JAVA_HOME
try {
    $env:JAVA_HOME = $sdkJava
    $expectedBase = 'AAB40C29EE7686D49585BE0CCE5794C6514B8E9B30BA53E30F8DC48D6588DD48'
    if ((Get-FileHash -LiteralPath $base).Hash -ne $expectedBase) { throw 'Unsupported host APK SHA-256' }
    $sources = @('AktAssets','AktJournal','AktIcon','AktUi','AppPrefs','DemoActivity','EmbedProbe','Engine',
        'FocusTimer','GlyphEngine','ModActivity','ModRegistry','ModState','RuleEditor','SegmentControls') |
        ForEach-Object { Join-Path $root "android/src/akt/studio/tiktok/$_.java" }
    $hostSources = Get-ChildItem (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java' -File | ForEach-Object FullName
    Run "$sdkJava/bin/javac.exe" (@('-encoding', 'UTF-8', '--release', '8', '-classpath', $android, '-d', $classes.FullName) + @($sources) + @($hostSources))
    Run "$sdkJava/bin/jar.exe" @('cf', $compiled, '-C', $classes.FullName, '.')
    Run "$tools/d8.bat" @('--lib', $android, '--min-api', '23', '--output', $dexDir.FullName, $compiled)
    Run $Python @("$PSScriptRoot/patch_apk.py", '--host', $base, '--dex', "$($dexDir.FullName)/classes.dex",
        '--icon', $icon, '--demo', $demo, '--output', $unsigned)
    Run "$tools/zipalign.exe" @('-P', '16', '-f', '4', $unsigned, $aligned)
    if (!(Test-Path -LiteralPath $Key)) {
        Run "$sdkJava/bin/keytool.exe" @('-genkeypair', '-keystore', $Key, '-alias', 'androiddebugkey',
            '-storepass', 'android', '-keypass', 'android', '-dname', 'CN=TikTok AKT Local Test',
            '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000')
    }
    Run "$tools/apksigner.bat" @('sign', '--ks', $Key, '--ks-key-alias', 'androiddebugkey',
        '--ks-pass', 'pass:android', '--v4-signing-enabled', 'false', '--out', $signed, $aligned)
    Run "$tools/apksigner.bat" @('verify', '--verbose', '--print-certs', $signed)
    Run "$tools/zipalign.exe" @('-P', '16', '-c', '4', $signed)
    $outputPath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output)
    if (Test-Path -LiteralPath $outputPath) { throw "Output already exists: $outputPath" }
    Copy-Item -LiteralPath $signed -Destination $outputPath
    "Built: $outputPath"
} finally {
    $env:JAVA_HOME = $previousJava
    $actual = (Resolve-Path -LiteralPath $scratch.FullName -ErrorAction SilentlyContinue).Path
    $buildPrefix = $build.FullName.TrimEnd('\') + '\'
    if ($actual -and $actual.StartsWith($buildPrefix, [StringComparison]::OrdinalIgnoreCase) -and $scratch.Name -match '^host-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $actual -Recurse -Force
    }
}
