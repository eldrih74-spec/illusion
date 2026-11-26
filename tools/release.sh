#!/usr/bin/env bash
# Выпуск новой версии: поднимает versionCode/versionName, коммитит, ставит тег и отправляет на GitHub.
# Пример:  bash tools/release.sh 1.3.1
set -euo pipefail
cd "$(dirname "$0")/.."
NEW="${1:-}"
[[ "$NEW" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Использование: bash tools/release.sh X.Y.Z"; exit 1; }
F=app/build.gradle.kts
CODE=$(grep -oE 'versionCode = [0-9]+' "$F" | grep -oE '[0-9]+')
OLD=$(grep -oE 'versionName = "[^"]+"' "$F" | cut -d'"' -f2)
grep -q "^## $NEW" CHANGELOG.md || { echo "Сначала опишите версию $NEW в CHANGELOG.md (заголовок '## $NEW')"; exit 1; }
[ -z "$(git status --porcelain -- app src 2>/dev/null | grep -v CHANGELOG || true)" ] || echo "ℹ️  Незакоммиченные изменения тоже войдут в выпуск."
NEXT=$((CODE + 1))
sed -i.bak -E "s/versionCode = [0-9]+/versionCode = $NEXT/; s/versionName = \"[^\"]+\"/versionName = \"$NEW\"/" "$F" && rm -f "$F.bak"
git add -A
git commit -m "Версия $NEW"
git tag "v$NEW"
git push
git push origin "v$NEW"
echo "✅ $OLD → $NEW (versionCode $CODE → $NEXT). Сборка: вкладка Actions на GitHub."
