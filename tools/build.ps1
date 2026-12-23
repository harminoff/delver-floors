# Compiles the mod's code (mod\DelverFloors\src) into mod\DelverFloors\java, where the code mod loader looks for
# it, and with -Install copies the whole mod into a game's mods folder (by default the test copy, test\game).
#
#   .\tools\build.ps1
#   .\tools\build.ps1 -Install
param(
    [switch]$Install,
    [string]$GameDir = "C:\Program Files (x86)\Steam\steamapps\common\Delver",
    [string]$InstallTo = (Join-Path $PSScriptRoot '..\test\game')
)
$ErrorActionPreference = 'Stop'
$mod = Join-Path $PSScriptRoot '..\mod\DelverFloors'
# Compiled against the game's own jar (the one without the loader is the game's classes as they came).
$jar = Join-Path $GameDir 'delver.jar.original'
if (-not (Test-Path -LiteralPath $jar)) { $jar = Join-Path $GameDir 'delver.jar' }
if (-not (Test-Path -LiteralPath $jar)) { throw "delver.jar not found in $GameDir (pass -GameDir)" }

$out = Join-Path $mod 'java'
$old = Join-Path $out 'delverfloors'
if (Test-Path $old) { Remove-Item -Recurse -Force $old }
$sources = Get-ChildItem -Recurse -Filter *.java (Join-Path $mod 'src') | ForEach-Object { $_.FullName }
# The game runs on its own Java 8, so the classes must be Java 8's.
& javac -nowarn -Xlint:-options --release 8 -encoding UTF-8 -cp $jar -d $out @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed with exit code $LASTEXITCODE" }
Write-Host "Built $out"

if ($Install) {
    $mods = Join-Path $InstallTo 'mods'
    if (-not (Test-Path $mods)) { throw "no mods folder in $InstallTo (run tools\make-test-copy.ps1 first)" }
    $target = Join-Path $mods 'DelverFloors'
    if (Test-Path $target) { Remove-Item -Recurse -Force $target }
    New-Item -ItemType Directory $target | Out-Null
    Copy-Item -Recurse (Join-Path $mod 'java') $target
    # The mod's own pictures, shapes and lists of them (the Adventure's town).
    Get-ChildItem -LiteralPath $mod -Filter *.png | Copy-Item -Destination $target
    foreach ($folder in 'meshes', 'data') { Copy-Item -Recurse (Join-Path $mod $folder) $target }
    Write-Host "Installed to $target"
}
