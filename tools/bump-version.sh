#!/usr/bin/env bash
# 修改 version.properties，并按 major*10000 + minor*100 + patch 计算 versionCode。
#
#   tools/bump-version.sh 1.0.1     # 设置具体版本
#   tools/bump-version.sh patch     # 在当前版本上加一位
#   tools/bump-version.sh minor
#   tools/bump-version.sh major
#
# 只改文件、不提交。执行后会打印后续的 git / 打标签命令。
set -euo pipefail

cd "$(dirname "$0")/.."

FILE="version.properties"
[ -f "$FILE" ] || { echo "找不到 $FILE" >&2; exit 1; }

CURRENT="$(grep -E '^versionName=' "$FILE" | head -1 | cut -d= -f2 | tr -d '[:space:]')"
CURRENT="${CURRENT:-1.0.0}"

TARGET="${1:-}"
[ -n "$TARGET" ] || { echo "用法：tools/bump-version.sh <1.0.1|patch|minor|major>" >&2; exit 1; }

IFS='.' read -r MAJOR MINOR PATCH <<<"$CURRENT"
MAJOR="${MAJOR:-1}"; MINOR="${MINOR:-0}"; PATCH="${PATCH:-0}"

case "$TARGET" in
  major) MAJOR=$((MAJOR + 1)); MINOR=0; PATCH=0 ;;
  minor) MINOR=$((MINOR + 1)); PATCH=0 ;;
  patch) PATCH=$((PATCH + 1)) ;;
  *)
    if ! echo "$TARGET" | grep -Eq '^[0-9]+\.[0-9]+\.[0-9]+$'; then
      echo "版本号必须形如 1.0.1：$TARGET" >&2
      exit 1
    fi
    IFS='.' read -r MAJOR MINOR PATCH <<<"$TARGET"
    ;;
esac

if [ "$MINOR" -gt 99 ] || [ "$PATCH" -gt 99 ]; then
  echo "minor / patch 最多两位，否则 versionCode 会冲突" >&2
  exit 1
fi

CODE=$((MAJOR * 10000 + MINOR * 100 + PATCH))
NAME="${MAJOR}.${MINOR}.${PATCH}"

if [ "$CODE" -le 0 ]; then
  echo "versionCode 计算异常：$CODE" >&2
  exit 1
fi

printf 'versionCode=%s\nversionName=%s\n' "$CODE" "$NAME" > "$FILE"

echo "版本已更新：$CURRENT -> $NAME（versionCode $CODE）"
echo
echo "接着执行："
echo "  git add version.properties && git commit -m \"release: v$NAME\""
echo "  git tag v$NAME && git push origin main --tags"
