# Makes test\game: a copy of Delver to run tests from, so the real game, its saves and its mods are never touched.
# It holds the game's jar (with the code mod loader already in it) and its Java, copied from the Steam install,
# options that make it windowed, silent and not held to a frame rate, and only this mod. It has no
# steam_appid.txt, so Steam stays off and no Workshop mod is found. Run it again to refresh the mod after a
# build; -Fresh also wipes the copy's saves.
#
#   .\tools\make-test-copy.ps1
#   .\tools\make-test-copy.ps1 -Fresh
param(
    [switch]$Fresh,
    [string]$GameDir = "C:\Program Files (x86)\Steam\steamapps\common\Delver"
)
$ErrorActionPreference = 'Stop'
$copy = Join-Path $PSScriptRoot '..\test\game'
New-Item -ItemType Directory -Force (Join-Path $copy 'mods'), (Join-Path $copy 'save'), (Join-Path $PSScriptRoot '..\test\shots') | Out-Null
if (-not (Test-Path (Join-Path $copy 'delver.jar'))) {
    Copy-Item (Join-Path $GameDir 'delver.jar') $copy
    Copy-Item -Recurse (Join-Path $GameDir 'jre-x64-windows') $copy
    Write-Host "Copied the game to $((Resolve-Path $copy).Path)"
}
if ($Fresh) {
    Get-ChildItem (Join-Path $copy 'save') | Where-Object { $_.Name -ne 'options.txt' } | Remove-Item -Recurse -Force
    Write-Host "Wiped the test copy's saves"
}
$appid = Join-Path $copy 'steam_appid.txt'
if (Test-Path $appid) { Remove-Item -Force $appid }
# Only this mod: anything else in the copy's mods folder goes.
Get-ChildItem (Join-Path $copy 'mods') -Directory | Where-Object { $_.Name -ne 'DelverFloors' } | Remove-Item -Recurse -Force
[IO.File]::WriteAllText((Join-Path $copy 'save\options.txt'),
    "{`n`"fullScreen`": false,`n`"musicVolume`": 0,`n`"sfxVolume`": 0,`n`"fpsLimit`": 0,`n`"vsyncEnabled`": false`n}`n")
& (Join-Path $PSScriptRoot 'build.ps1') -GameDir $GameDir -Install -InstallTo (Resolve-Path $copy).Path
