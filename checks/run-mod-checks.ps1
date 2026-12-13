param(
    [Parameter(Mandatory)] [string] $Sdk,
    [Parameter(Mandatory)] [string] $Jdk,
    [Parameter(Mandatory)] [string] $AndroidJson
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root 'build/mod-checks'
$platform = Join-Path $Sdk 'platforms/android-36/android.jar'
$aapt = Join-Path $Sdk 'build-tools/36.0.0/aapt2.exe'
$classes = Join-Path $build 'classes'
$generated = Join-Path $build 'generated'
$resources = Join-Path $build 'res.zip'
$classpath = "$AndroidJson;$platform"
New-Item -ItemType Directory -Force $build, $classes, $generated | Out-Null
& $aapt compile --dir "$root/android/res" -o $resources
if ($LASTEXITCODE) { throw 'Resource compilation failed' }
& $aapt link -I $platform --manifest "$root/android/AndroidManifest.xml" --java $generated -o "$build/test.apk" $resources
if ($LASTEXITCODE) { throw 'Resource linking failed' }
$sources = @(Get-ChildItem -LiteralPath "$root/android/src", $generated -Recurse -Filter '*.java' -File | ForEach-Object FullName)
& "$Jdk/bin/javac.exe" -encoding UTF-8 --release 8 -classpath $classpath -d $classes @sources "$PSScriptRoot/ModChecks.java"
if ($LASTEXITCODE) { throw 'Test compilation failed' }
& "$Jdk/bin/java.exe" -cp "$classes;$classpath" akt.studio.tiktok.ModChecks
if ($LASTEXITCODE) { throw 'Mod checks failed' }
