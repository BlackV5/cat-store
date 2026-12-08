#!/usr/bin/env bash
# 把 release APK 复制成 .apk.bin，避免开发环境按后缀处理二进制文件。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="$(grep -E '^versionName=' "$ROOT/version.properties" | cut -d= -f2)"
SRC="$ROOT/app/build/outputs/apk/release/app-release.apk"

if [ ! -f "$SRC" ]; then
    echo "找不到 $SRC，请先运行 ./gradlew assembleRelease" >&2
    exit 1
fi

mkdir -p "$ROOT/dist"
OUT="$ROOT/dist/cat-store-${VERSION}-release.apk.bin"
cp "$SRC" "$OUT"

if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$OUT" | cut -d' ' -f1 > "$OUT.sha256"
elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$OUT" | cut -d' ' -f1 > "$OUT.sha256"
fi

echo "已输出 $OUT"
[ -f "$OUT.sha256" ] && echo "SHA-256: $(cat "$OUT.sha256")"
