# Создаёт постоянный ключ подписи «Иллюзии» и файл key.txt для секрета GitHub.
# Запуск из корня проекта (PowerShell):  powershell -ExecutionPolicy Bypass -File tools\make-keystore.ps1
# Файл сохранён в UTF-8 с BOM — иначе Windows PowerShell 5.1 неверно читает русский текст.
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
$utf8NoBom = New-Object System.Text.UTF8Encoding $false

if (Test-Path "illusion-release.jks") {
    Write-Host "illusion-release.jks уже существует — новый НЕ создаю (иначе обновления перестанут ставиться)." -ForegroundColor Red
    exit 1
}

# Ищем keytool: PATH → JAVA_HOME → Android Studio
$keytool = $null
$cmd = Get-Command keytool -ErrorAction SilentlyContinue
if ($cmd) { $keytool = $cmd.Source }
if (-not $keytool -and $env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\keytool.exe"))) {
    $keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe"
}
if (-not $keytool) {
    foreach ($p in @("C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe",
                     "$env:LOCALAPPDATA\Programs\Android Studio\jbr\bin\keytool.exe")) {
        if (Test-Path $p) { $keytool = $p; break }
    }
}
if (-not $keytool) {
    Write-Host "Не найден keytool. Установите Java 17 (https://adoptium.net, галочки Add to PATH и Set JAVA_HOME) и перезапустите PowerShell." -ForegroundColor Red
    exit 1
}
Write-Host "keytool: $keytool"

$p1 = Read-Host "Придумайте пароль ключа (минимум 6 символов, только латинские буквы и цифры)" -AsSecureString
$p2 = Read-Host "Повторите пароль" -AsSecureString
$pw  = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p1))
$pw2 = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p2))
if ($pw -ne $pw2) { Write-Host "Пароли не совпадают" -ForegroundColor Red; exit 1 }
if ($pw.Length -lt 6) { Write-Host "Слишком короткий пароль" -ForegroundColor Red; exit 1 }
if ($pw -notmatch '^[A-Za-z0-9]+$') { Write-Host "Используйте только латинские буквы и цифры" -ForegroundColor Red; exit 1 }

& $keytool -genkeypair -v -keystore illusion-release.jks -alias illusion -keyalg RSA -keysize 4096 -validity 36500 `
    -storepass $pw -keypass $pw -dname "CN=Illusion, O=Illusion, C=RU"
if ($LASTEXITCODE -ne 0 -or -not (Test-Path "illusion-release.jks")) {
    Write-Host "keytool завершился с ошибкой" -ForegroundColor Red; exit 1
}

# Без BOM — иначе Gradle не прочитает первую строку
$k1 = "storePassword"
$k2 = "keyPassword"
$props = @("storeFile=../illusion-release.jks", ("{0}={1}" -f $k1, $pw), "keyAlias=illusion", ("{0}={1}" -f $k2, $pw)) -join "`n"
[IO.File]::WriteAllText((Join-Path (Get-Location) "keystore.properties"), $props, $utf8NoBom)

$b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes((Join-Path (Get-Location) "illusion-release.jks")))
[IO.File]::WriteAllText((Join-Path (Get-Location) "key.txt"), $b64, $utf8NoBom)

Write-Host ""
Write-Host "Готово:" -ForegroundColor Green
Write-Host "  illusion-release.jks — ключ (СДЕЛАЙТЕ 2–3 РЕЗЕРВНЫЕ КОПИИ вместе с паролем!)"
Write-Host "  keystore.properties  — для локальной сборки"
Write-Host "  key.txt              — содержимое для секрета KEYSTORE_BASE64 (удалите после добавления)"
