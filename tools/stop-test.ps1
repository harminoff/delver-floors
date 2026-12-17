# Closes the test game that tools\run-test.ps1 started (the process in test\game.pid), and nothing else: the process
# must be Java run from the test copy (test\game\jre-x64-windows), so a process number used again by another program,
# the user's own Delver say, is never stopped.
$ErrorActionPreference = 'Stop'
$pidFile = Join-Path $PSScriptRoot '..\test\game.pid'
if (-not (Test-Path $pidFile)) { Write-Host "No test game recorded"; return }
$gameDir = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\test\game')).TrimEnd('\') + '\'
$id = [int](Get-Content $pidFile)
$p = Get-Process -Id $id -ErrorAction SilentlyContinue
$path = if ($p) { try { $p.Path } catch { $null } } else { $null }
if ($p -and $p.ProcessName -match '^java' -and $path -and $path.StartsWith($gameDir, [StringComparison]::OrdinalIgnoreCase)) {
    Stop-Process -Id $id -Force
    # Gone before this returns, so a game started next can have the dev server's port (a game started while this
    # one was dying once found the port taken and answered nothing).
    try { Wait-Process -Id $id -Timeout 30 -ErrorAction Stop } catch { }
    Write-Host "Stopped the test game, process $id"
} elseif ($p) {
    Write-Host "Process $id is not the test game ($($p.ProcessName), $(if ($path) { $path } else { 'its path unknown' })): left alone"
} else {
    Write-Host "The test game (process $id) is not running"
}
Remove-Item -Force $pidFile
