#!/usr/bin/env bash
# 只运行一次。这个 keystore 是 Cat Store 所有版本的签名身份：
# 丢失或重新生成都会导致老用户无法覆盖升级。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PROPS="$ROOT/keystore.properties"
KS="$ROOT/keystore/catstore-release.bin"
ALIAS="catstore"

KEYTOOL="${JAVA_HOME:+$JAVA_HOME/bin/}keytool"
if ! command -v "$KEYTOOL" >/dev/null 2>&1; then
    echo "找不到 keytool，请设置 JAVA_HOME 指向 JDK 17+" >&2
    exit 1
fi

if [ -f "$KS" ]; then
    echo "keystore 已存在：$KS"
    echo "为避免破坏升级签名，本脚本不会覆盖它。"
    exit 0
fi

gen_pass() {
    if command -v openssl >/dev/null 2>&1; then
        openssl rand -hex 18
    else
        date +%s%N | sha256sum | cut -c1-32
    fi
}

if [ -f "$PROPS" ]; then
    STORE_PASS="$(grep -E '^storePassword=' "$PROPS" | head -1 | cut -d= -f2-)"
    KEY_PASS="$(grep -E '^keyPassword=' "$PROPS" | head -1 | cut -d= -f2-)"
    ALIAS="$(grep -E '^keyAlias=' "$PROPS" | head -1 | cut -d= -f2-)"
else
    STORE_PASS="$(gen_pass)"
    KEY_PASS="$STORE_PASS"
    cat > "$PROPS" <<EOF
storeFile=keystore/catstore-release.bin
storePassword=$STORE_PASS
keyAlias=$ALIAS
keyPassword=$KEY_PASS
EOF
    echo "已生成 keystore.properties"
fi

mkdir -p "$ROOT/keystore" "$ROOT/signing"

"$KEYTOOL" -genkeypair \
    -keystore "$KS" \
    -storetype PKCS12 \
    -alias "$ALIAS" \
    -keyalg RSA \
    -keysize 4096 \
    -validity 10000 \
    -storepass "$STORE_PASS" \
    -keypass "$KEY_PASS" \
    -dname "CN=Cat Store, OU=Mobile, O=Cat Store, L=CN, C=CN"

FINGERPRINT="$("$KEYTOOL" -list -v -keystore "$KS" -storepass "$STORE_PASS" -alias "$ALIAS" \
    | grep -i "SHA256:" | head -1 | sed 's/.*SHA256: *//' | tr -d '[:space:]' | tr 'A-F' 'a-f')"

echo "$FINGERPRINT" > "$ROOT/signing/fingerprint.txt"
echo "签名 SHA-256: $FINGERPRINT"
echo "已写入 signing/fingerprint.txt"
echo
echo "请立刻备份 keystore/catstore-release.bin 与 keystore.properties。"
echo "CI 发布时把 keystore 转为 base64 放入 KEYSTORE_BASE64，密码放入仓库 Secrets。"
