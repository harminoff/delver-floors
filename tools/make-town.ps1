<#
Draws the town's pictures and makes its buildings (tools\town\*.py), into mod\DelverFloors: dfo_town*.png, dfo_folk.png, dfo_things.png and
meshes\dfo. Needs Python with Pillow. What it makes is kept in the repository, so only a change to the scripts needs it run.
#>
$ErrorActionPreference = 'Stop'
$mod = Join-Path (Split-Path $PSScriptRoot) 'mod\DelverFloors'
foreach ($step in @(@('pictures.py', $mod), @('things.py', $mod), @('buildings.py', (Join-Path $mod 'meshes\dfo')))) {
    & python -B (Join-Path $PSScriptRoot "town\$($step[0])") $step[1]
    if ($LASTEXITCODE -ne 0) { throw "$($step[0]) failed" }
}
