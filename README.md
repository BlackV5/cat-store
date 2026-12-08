# Cat Store

精简的 GitHub 应用商店：检索仓库、锁定某个 Release 文件、按自定义镜像下载、校验签名后安装，后续版本只更新被锁定的那个文件。

单模块 Android 工程（Kotlin + Compose + Material 3）。能力只覆盖上述流程，不含账号、关注、评论、推荐流、静默安装、后台定时任务。

## 功能

- 检索 GitHub 仓库（匿名 API，无需登录），查看 Release 与 APK 资产
- 锁定指定 asset：在资产列表里挑选要锁定的文件，之后更新只解析同一文件；可随时解锁
- 自定义镜像：排序、启停、测速、失败回退直连，默认全部关闭；可选同时代理 GitHub API
- 导入：弹窗多选已安装应用（已在库的置灰不可选）→ 按名称自动匹配仓库 → 未匹配的进「待关联」逐个补
- 长按删除：应用库、导入结果与「待关联」列表都支持，删除前二次确认
- 安装前校验包名、versionCode、签名；阻止签名不一致与降级
- 关于页：自身版本检查（最新时按钮直接显示「已是最新」）、项目主页、第三方库与开源许可
- debug / release 共用同一签名，CI 校验签名漂移，Release 自动附变更内容

## 快速开始

环境：JDK 17、Android SDK 35。

```bash
./tools/init-signing.sh      # 只运行一次，生成统一签名
./gradlew assembleDebug
./gradlew assembleRelease    # R8 + 资源压缩
./tools/collect-artifact.sh  # 可选：输出 .apk.bin 与 SHA-256
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`keystore/` 与 `keystore.properties` 已被忽略，**务必离线备份**：丢失后已安装用户无法覆盖升级。

## 发布

`versionName = major.minor.patch`，`versionCode = major*10000 + minor*100 + patch`（1.0.1 → 10001，1.2.0 → 10200）。用脚本改，不手算：

```bash
./tools/bump-version.sh patch
git add version.properties && git commit -m "release: v1.0.1"
git tag v1.0.1 && git push origin main --tags
```

推 `v*` tag 触发 `.github/workflows/release.yml`：从 tag 取版本 → 拒绝会让 `versionCode` 倒退的 tag → 恢复 keystore → `assembleRelease` → `apksigner` 比对 `signing/fingerprint.txt` → `aapt2 dump badging` 核对版本号 → 取上一个 tag 到本 tag 的提交生成变更说明 → 上传 APK + `.sha256` 并创建 Release。

Release 的说明由 `git log <上个 tag>..<本 tag>` 的提交标题生成（最多 40 条），所以提交信息写清楚，发布页就有可读的变更内容；同一版本重跑会用新的说明覆盖旧说明。

需要 4 个 Secrets：`KEYSTORE_BASE64`（`base64 -w0 keystore/catstore-release.bin`）、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`，缺任意一个都会直接失败。

发布目标由 `app/src/main/java/com/blackv5/catstore/CatStoreInfo.kt` 的 `REPO_OWNER` / `REPO_NAME` 决定（当前为 `BlackV5/cat-store`），关于页的更新检查与项目链接都取自这里。

## 关键实现

### 锁定文件：稳定指纹

Komi Store 的锁定按文件名匹配，版本号进文件名后即失配。这里先把文件名归一化，再用指纹匹配：

1. 转小写；
2. 先屏蔽 ABI 片段（`arm64-v8a`、`x86_64` 等），避免其中的数字被替换；
3. 其余连续数字替换为 `#`。

```text
catstore-1.4.2-arm64-v8a.apk  ->  catstore-#.#.#-arm64-v8a.apk
catstore-1.5.0-arm64-v8a.apk  ->  catstore-#.#.#-arm64-v8a.apk   （匹配）
```

`UpdateResolver` 按**版本号从高到低**遍历 Release（发布时间只用于同版本排序），只接受含**同一指纹** asset 的版本，命中后只下载该文件；新版本没有这个文件时返回 `PinMissing` 并提示，**不会**自动换文件。

「是否是新版本」同时参考 GitHub tag、asset 文件名里的版本号和系统里实际安装的版本：日期 tag、`release-` 前缀、以及在别处升级过的应用都能正确判定。相同版本只有 SHA-256 变化才重新下载；系统真正报出目标 versionCode 之后才把「已是最新」写进库，否则保留旧记录等下一次检查。

### 镜像

内置四个前缀镜像（GHFast、GH-Proxy、GH-Proxy.org、GHProxy.net），默认全部关闭，其余用「自定义镜像」添加。它们是逐个用真实 Release 资源发起范围请求验证过后留下的；已停止解析或不再代理下载的 HiWiki、GitMirror、LLKK、moeyy 等预设已删除，升级时会自动从配置里清掉。

按顺序尝试已启用镜像，全部失败后回退直连。只接受 `https://`，明文流量已在 manifest 关闭。

镜像可单独开启「代理 GitHub API」：搜索、Release 等数据请求也先走该镜像，失败同样回退直连。只有 `{url}` 形式能包住 `api.github.com` 的完整地址，所以这种开关对路径模板无效（保存时会提示）。

### 导入

- **选择应用**：导入页只显示已选的条目，点「选择」弹出全屏列表（支持过滤、全选、逐个移除），每行带应用图标；已经入库的条目置灰不可选。选完确认后立刻开始匹配。
- **按名称匹配**：每个已选应用检索一次 GitHub → 从候选里改选或选「不关联」→ 勾选后导入；长按结果行可删除该条。
- **待关联**：没有仓库的条目集中列出，长按删除，点行或「关联」粘贴 `owner/repo` 或输入名称检索，校验通过才写入。

清单导入导出保留（`.catpack`）：逐项校验 owner/repo、包名、asset 名，重复跳过，坏文件不崩溃。签名不一致时一律禁止导入，不做“尽力安装”。

### 锁定文件的选择

应用库与仓库详情页的锁行点开后是资产列表（按 Release 分组，只列 APK，标注大小与 ABI，当前锁定的文件打勾），选中任意一个即锁定；再点「解锁」回到跟随最新 Release。不再由程序替你猜该锁哪个文件。

### 签名与升级

- `tools/init-signing.sh` 只生成一次 keystore（RSA 4096 / 10000 天，PKCS#12）；
- debug 与 release 共用同一签名，release 缺 keystore 时构建直接失败；
- 安装前比对已安装 / 库中记录 / 下载文件三方签名，不一致立即阻止。

详见 `signing/SIGNING.md`。

### 规避按后缀加密

运行时全程不产生 `.apk`：下载写 `filesDir/payloads/*.bin`；安装走 `PackageInstaller` 会话流式写入（无需 FileProvider）；导入的 APK 先复制为 `cacheDir/imports/*.bin`；清单用 `.catpack`；keystore 与发布产物用 `.bin`。

## 目录

```text
app/src/main/java/com/blackv5/catstore/
  domain/   指纹、版本比较、更新解析、模型
  data/     GitHub API、镜像、下载、APK 检查、安装、导入导出、持久化
  ui/       Compose 界面、主题、单一 ViewModel
signing/    签名说明与证书指纹
tools/      生成 keystore、改版本号、收集产物
.github/    发布工作流
```

## 已知环境限制

开发机若装有按扩展名加密的客户端（如 E-SafeNet/亿赛通），`.xml` 落盘即密文，AGP 自己写出的合并 manifest 会被 aapt2 读成 `not well-formed (invalid token)`。这不是工程问题，三种处理方式：

1. 在 CI 或无加密客户端的机器上构建（推荐）；
2. 把工程目录加入加密客户端白名单；
3. 本地临时自测：先跑一次让 manifest 生成，用不受影响的编辑器把明文写回同名路径，再 `./gradlew assembleDebug -x :app:processDebugManifestForPackage`。

`.apk`、`.dex`、`.jar`、`.json` 不受影响，运行时逻辑也不依赖该机制。

## 假设与约束

- 仅用匿名 API：搜索约 10 次/分钟，API 约 60 次/小时；库较大时「检查更新」可能限流，已逐项显示错误。
- 自动匹配每个应用消耗 1 次搜索，确认时每个仓库再消耗 1~2 次，建议分批导入。
- 仅支持公开仓库与 `.apk`；`.apks`、`.xapk`、`.aab` 不支持。
- 更新要求签名一致；原应用来自 Play 或其他渠道时会被阻止，需卸载重装。
- `applicationId` 为 `com.blackv5.catstore`（1.0.4 起从 `dev.catstore` 迁来）。包名与签名共同决定能否覆盖升级，因此 1.0.3 及更早的安装包无法直接升级到 1.0.4，需要卸载旧包后重装一次；此后的版本恢复正常覆盖升级。
- 镜像由第三方提供，可用性与隐私策略不受本项目控制。
- 不做静默安装，需授予「安装未知应用」并走系统确认；关于页只提示新版本，不自动安装。
- UI 未使用 Miuix / haze（版本与 API 变动快，无法本地验证），`ui/theme` 已隔离，可按需替换。

## 验收要点

- 搜索 → 详情 → 在资产列表里选中 `*-arm64-v8a.apk` 锁定 → 安装成功。
- 新版本换名后仍能匹配同一指纹；删除该文件时提示「锁定文件缺失」，不换文件、不误装。
- 启用坏镜像后能自动回退直连；开启「代理 GitHub API」后搜索与 Release 仍可用。
- 同包名不同签名、或 versionCode 更低的文件：安装前被阻止并显示摘要。
- 导入：弹窗可过滤、全选、逐个移除，已在库的条目置灰不可选；确认后导入页只显示已选条目；自动匹配能改选候选；「待关联」补仓库后卡片变为可安装。
- 长按应用库卡片、匹配结果或「待关联」条目可删除，应用库与待关联删除前弹出确认。
- Cat Store 自身也能在导入列表里被选中并加入应用库。
- 卡片上点锁定栏能列出多个 Release 的 APK，选中哪个就锁哪个；点「解锁」立即重新解析最新 Release 并刷新版本状态。
- 有更新时点「更新」下载的是新版本 asset，安装完成后卡片版本号与 Release 一致；同版本重复点更新会直接提示「已是最新版本」而不重复下载。
- 主页面按「可更新 / 已安装 / 待关联」分区，概览卡显示三类数量并提供「检查更新」「导入应用」两个入口。
- 导出清单 → 重装 → 导入可恢复，重复项跳过，坏 JSON 不崩溃。
- 同一 keystore 先装 debug 再装 release 可覆盖升级。
- 安装后 `filesDir/payloads` 中只有 `.bin`，没有 `.apk`。
