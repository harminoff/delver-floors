# Makes test\game: a copy of Delver to run tests from, so the real game, its saves and its mods are never touched.
# It holds the game's jar (with the code mod loader already in it) and its Java, copied from the Steam install,
# options that make it windowed, silent and not held to a frame rate, and only this mod. It has no
# steam_appid.txt, so Steam stays off and no Workshop mod is found. Run it again to refresh the mod after a
# build; -Fresh also wipes the copy's saves.
#
# -WithHD also puts Delver HD in the copy's mods folder, taken from the built mod in its own repository (-HDDir;
# never from the Workshop or the real game). -HDName is the folder it goes in: the game loads mods in the order of
# their folders' names, so "HDDelver" comes after "DelverFloors" and "AHDDelver" before it. Without -WithHD, any
# Delver HD in the copy is taken out again.
#
#   .\tools\make-test-copy.ps1
#   .\tools\make-test-copy.ps1 -Fresh
#   .\tools\make-test-copy.ps1 -WithHD
#   .\tools\make-test-copy.ps1 -WithHD -HDName AHDDelver
param(
    [switch]$Fresh,
    [string]$GameDir = "C:\Program Files (x86)\Steam\steamapps\common\Delver",
    [switch]$WithHD,
    [string]$HDDir,
    [string]$HDName = 'HDDelver'
)
$ErrorActionPreference = 'Stop'
if ($WithHD -and -not $HDDir) {
    $hdRepo = & (Join-Path $PSScriptRoot 'find-repo.ps1') 'delver-texture-mods', 'Delver Texture Mods'
    if (-not $hdRepo) { throw 'Delver HD''s repository (delver-texture-mods) is not beside this one: pass -HDDir' }
    $HDDir = Join-Path $hdRepo 'dist\Workshop\HDDelver'
}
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
# Only this mod (and Delver HD with -WithHD): anything else in the copy's mods folder goes.
$keep = @('DelverFloors')
if ($WithHD) { $keep += $HDName }
Get-ChildItem (Join-Path $copy 'mods') -Directory | Where-Object { $keep -notcontains $_.Name } | Remove-Item -Recurse -Force
if ($WithHD) {
    if (-not (Test-Path -LiteralPath (Join-Path $HDDir 'java\main.txt'))) { throw "no built Delver HD in $HDDir (pass -HDDir)" }
    $hd = Join-Path $copy "mods\$HDName"
    if (Test-Path $hd) { Remove-Item -Recurse -Force $hd }
    New-Item -ItemType Directory $hd | Out-Null
    # The mod itself; not the DelverHD app that the Workshop copy carries beside it.
    Get-ChildItem -LiteralPath $HDDir | Where-Object { $_.Name -ne 'DelverHD' } | Copy-Item -Destination $hd -Recurse
    Write-Host "Put Delver HD from $HDDir in $((Resolve-Path $hd).Path)"
}
# With Delver HD, its filter is chosen too, as the DelverHD app does for players: much of its look is in the filter.
$filter = if ($WithHD) { ",`n`"enablePostProcessing`": true,`n`"postProcessFilter`": `"post_filter_HD`"" } else { '' }
[IO.File]::WriteAllText((Join-Path $copy 'save\options.txt'),
    "{`n`"fullScreen`": false,`n`"musicVolume`": 0,`n`"sfxVolume`": 0,`n`"fpsLimit`": 0,`n`"vsyncEnabled`": false$filter`n}`n")
& (Join-Path $PSScriptRoot 'build.ps1') -GameDir $GameDir -Install -InstallTo (Resolve-Path $copy).Path
