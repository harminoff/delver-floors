# Closes the test game that tools\run-test.ps1 started (the process in test\game.pid), and nothing else.
$ErrorActionPreference = 'Stop'
$pidFile = Join-Path $PSScriptRoot '..\test\game.pid'
if (-not (Test-Path $pidFile)) { Write-Host "No test game recorded"; return }
$id = [int](Get-Content $pidFile)
$p = Get-Process -Id $id -ErrorAction SilentlyContinue
if ($p -and $p.ProcessName -match '^java') {
    Stop-Process -Id $id -Force
    Write-Host "Stopped the test game, process $id"
} else {
    Write-Host "The test game (process $id) is not running"
}
Remove-Item -Force $pidFile
