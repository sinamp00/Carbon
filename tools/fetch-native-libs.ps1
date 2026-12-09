# Downloads what Carbon needs but keeps out of git: the prebuilt network cores (sing-box,
# Xray, Lantern, Aether, hev) into app/src/main/jniLibs, and the third-party emoji font and
# theme logos, which are not ours to publish in the source tree.
# Usage: powershell -ExecutionPolicy Bypass -File tools/fetch-native-libs.ps1 [-Version 3.0.0]
param([string]$Version = "3.0.0")
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$base = "https://github.com/sinamp00/Carbon/releases/download/v$Version"
$items = @(
    @("carbon-native-libs-$Version.zip", (Join-Path $root "app/src/main")),
    @("carbon-assets-$Version.zip", $root)
)
foreach ($item in $items) {
    $zip = Join-Path $env:TEMP $item[0]
    Write-Host "Downloading $base/$($item[0])"
    Invoke-WebRequest -Uri "$base/$($item[0])" -OutFile $zip
    Expand-Archive -Path $zip -DestinationPath $item[1] -Force
}
Write-Host "Done: native libraries, emoji font and theme logos are in place."
