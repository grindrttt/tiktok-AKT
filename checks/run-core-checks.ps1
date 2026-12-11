param([string] $Jdk = $env:JAVA_HOME)

$ErrorActionPreference = 'Stop'
if (-not $Jdk) { throw 'Set JAVA_HOME or pass -Jdk with the JDK 17 path.' }
$root = Split-Path -Parent $PSScriptRoot
$classes = Join-Path $root 'build/core-checks'
$java = Join-Path (Resolve-Path -LiteralPath $Jdk).Path 'bin'
$source = Join-Path $root 'android/src/akt/studio/tiktok'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$names = @('ClipLink', 'Clip', 'CollectionViewState', 'FocusTimer', 'GlyphEngine')
$files = $names | ForEach-Object { Join-Path $source "$_.java" }
& "$java/javac.exe" -encoding UTF-8 --release 8 -d $classes @files "$PSScriptRoot/CoreChecks.java"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& "$java/java.exe" -cp $classes akt.studio.tiktok.CoreChecks
exit $LASTEXITCODE
