#!/usr/bin/env bash
# Создаёт постоянный ключ подписи «Иллюзии» и файл key.txt для секрета GitHub.
# Запуск из корня проекта:  bash tools/make-keystore.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -f illusion-release.jks ]; then
  echo "❗ illusion-release.jks уже существует — НЕ создаю новый (иначе обновления перестанут ставиться)."
  exit 1
fi
command -v keytool >/dev/null || { echo "Нет keytool. Установите JDK 17 или используйте jbr из Android Studio."; exit 1; }

read -rsp "Придумайте пароль ключа (минимум 6 символов): " PW; echo
read -rsp "Повторите пароль: " PW2; echo
[ "$PW" = "$PW2" ] || { echo "Пароли не совпадают"; exit 1; }
[ ${#PW} -ge 6 ] || { echo "Слишком короткий пароль"; exit 1; }
[[ "$PW" =~ ^[A-Za-z0-9]+$ ]] || { echo "Используйте только латинские буквы и цифры"; exit 1; }

keytool -genkeypair -v -keystore illusion-release.jks -alias illusion \
  -keyalg RSA -keysize 4096 -validity 36500 \
  -storepass "$PW" -keypass "$PW" -dname "CN=Illusion, O=Illusion, C=RU"

cat > keystore.properties <<EOF
storeFile=../illusion-release.jks
storePassword=$PW
keyAlias=illusion
keyPassword=$PW
EOF

if base64 --help 2>&1 | grep -q -- "-w"; then base64 -w0 illusion-release.jks > key.txt
else base64 -i illusion-release.jks | tr -d '\n' > key.txt; fi

echo
echo "✅ Готово:"
echo "   illusion-release.jks — ключ (СДЕЛАЙТЕ 2–3 РЕЗЕРВНЫЕ КОПИИ вместе с паролем!)"
echo "   keystore.properties  — для локальной сборки"
echo "   key.txt              — содержимое для секрета KEYSTORE_BASE64 (удалите после добавления)"
echo "Все три файла в .gitignore и в git не попадут."
