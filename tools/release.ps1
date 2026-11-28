# Выпуск новой версии: поднимает versionCode/versionName, коммитит, ставит тег и отправляет на GitHub.
# Пример:  powershell -ExecutionPolicy Bypass -File tools\release.ps1 1.3.1
# Файл сохранён в UTF-8 с BOM — иначе Windows PowerShell 5.1 неверно читает русский текст.
param([Parameter(Mandatory=$true)][string]$Version)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
if ($Version -notmatch '^\d+\.\d+\.\d+$') { Write-Host "Формат версии: X.Y.Z" -ForegroundColor Red; exit 1 }
$changelog = [IO.File]::ReadAllText((Join-Path (Get-Location) "CHANGELOG.md"), [Text.Encoding]::UTF8)
if ($changelog -notmatch "(?m)^## $([regex]::Escape($Version))\s*$") {
    Write-Host "Сначала опишите версию $Version в CHANGELOG.md (заголовок '## $Version')" -ForegroundColor Red; exit 1
}
$f = Join-Path (Get-Location) "app\build.gradle.kts"
$t = [IO.File]::ReadAllText($f, [Text.Encoding]::UTF8)
$code = [int]([regex]::Match($t, 'versionCode = (\d+)').Groups[1].Value)
$t = [regex]::Replace($t, 'versionCode = \d+', "versionCode = $($code + 1)")
$t = [regex]::Replace($t, 'versionName = "[^"]+"', "versionName = `"$Version`"")
[IO.File]::WriteAllText($f, $t, (New-Object System.Text.UTF8Encoding $false))
git add -A
git commit -m "Version $Version"
if ($LASTEXITCODE -ne 0) { Write-Host "git commit не удался" -ForegroundColor Red; exit 1 }
git tag "v$Version"
git push
git push origin "v$Version"
Write-Host "Готово: версия $Version (versionCode $($code + 1)). Сборка: вкладка Actions на GitHub." -ForegroundColor Green
