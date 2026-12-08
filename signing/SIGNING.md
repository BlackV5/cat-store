# 统一签名与升级约束

Cat Store 的所有构建（debug、release、CI）必须使用同一个 keystore。Android 只允许同包名、同签名的 APK 覆盖安装；换签名后用户会看到“应用未安装”，只能卸载重装，数据丢失。

## 文件

| 文件 | 作用 | 是否提交 |
| --- | --- | --- |
| `keystore/catstore-release.bin` | PKCS#12 签名密钥（`.bin` 后缀避免开发环境按后缀处理二进制） | 私有仓库可提交；公开仓库放 Secrets |
| `keystore.properties` | store/key 密码与别名 | 同上 |
| `signing/fingerprint.txt` | 证书 SHA-256，CI 用它拒绝签名漂移 | 提交 |

## 首次生成（只做一次）

```bash
export JAVA_HOME=/path/to/jdk17
./tools/init-signing.sh
```

脚本会：

1. 生成 RSA 4096 / 10000 天的 PKCS#12 keystore；
2. 写入 `keystore.properties` 与 `signing/fingerprint.txt`；
3. 如果 keystore 已存在则拒绝覆盖。

生成后立刻备份这两个文件。**不要**为了“重新开始”删除 keystore。

## 构建行为

`app/build.gradle.kts` 检测到 `keystore.properties` 与 keystore 文件后：

- `release` 使用该签名；
- `debug` 也使用同一签名（便于真机验证覆盖升级）；
- release 构建缺少签名时直接失败，不会静默退回 debug 签名；
- 每次 release 前必须递增 `version.properties` 的 `versionCode`，否则系统会拒绝升级。

## CI

`.github/workflows/release.yml` 需要四个 Secrets：

- `KEYSTORE_BASE64`：`base64 -w0 keystore/catstore-release.bin`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

构建后工作流会用 `apksigner verify --print-certs` 读取证书 SHA-256，与 `signing/fingerprint.txt` 比较；不一致立即失败。

## 手动校验

```bash
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

输出的 `Signer #1 certificate SHA-256 digest` 应与 `signing/fingerprint.txt` 一致。

## 应用内的签名保护

安装前 `ApkInstaller` 流程会：

1. 读取下载 APK 的签名；
2. 与已安装版本、库中记录的签名比较；
3. 不一致直接阻止安装，并显示两边的短摘要；
4. 再检查包名与 `versionCode`，避免下错文件或降级。

所以即使 Release 资产被替换，用户也不会在不知情的情况下覆盖安装。
