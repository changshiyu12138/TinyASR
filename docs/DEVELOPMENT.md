# 开发与实现说明

本文面向维护者与贡献者，记录架构、页面补丁、模型下载管线、构建与测试门禁、安全实现、已知限制及截图说明。面向用户的安装与功能概览见 [README.md](../README.md)。

## 1. 架构与源码结构

应用由 **原生 Android 壳（Java，无 Gradle）**、**加固与中文化后的 WebView 页面** 和 **官方 TinyASR WASM 引擎** 三部分组成：

- `MainActivity` 启动本地虚拟 HTTPS 源（`appassets.androidplatform.net`），在 WebView 中加载 `assets/web/index.html`；页面内完成录音/文件解码、WASM 识别、时间轴渲染与 WAV 编码。
- `WebAssetServer` 提供本地页面、模型清单、模型下载与缓存管理；页面对模型的请求由原生代理到上游镜像，逐字节校验后写入 `filesDir/models/` 并回传给页面。
- 原生与页面通过受信 JS 桥和 `NativeBridge` 事件通信（日志、录音电平/状态、分享导入、重新转写结果、识别上下文等）。
- 模型不随 APK 分发，页面不包含模型文件；所有识别均在本机完成。

主要源码（v1.6.0，Java 共 15 个类、约 7,200 行）：

| 文件 | 职责 |
|---|---|
| `app/src/main/java/com/tinyasr/mobile/MainActivity.java` | WebView 宿主、权限与麦克风回退、文件选择与分享导入、剪贴板/编辑、菜单、诊断、许可与版本信息、录音库与转写版本、时间轴字幕、内置播放器、识别上下文、下载管理 UI、首启失败页与三步引导 |
| `WebAssetServer.java` | 本地资产与模型代理、清单校验、单飞下载、Range 续传、暂停/继续/取消、空间预检、缓存配额与清理、外部请求拦截 |
| `DownloadService.java` | v1.6.0 新增的 `dataSync` 前台服务：通知栏进度、暂停/继续/取消全部活动下载、自动启动与结束 |
| `BackgroundRecordingService.java` | 可选“后台继续录音”模式的 `microphone` 前台服务与通知（含停止动作） |
| `NativeMic.java` | WebView 音频不可用时的原生 `AudioRecord` 回退（音源/采样率协商、重采样、非阻塞读取与安全释放） |
| `DiagLog.java` | 单写线程 + 有界队列的异步日志、限频、滚动、脱敏展示与导出 |
| `AppSettings.java` | SharedPreferences 设置（后台策略、仅 Wi‑Fi、缓存上限、首启标记、识别上下文、自动保存与保留条数等） |
| `RecordingStore.java`、`RecordingProvider.java`、`RecordingNaming.java` | 录音库（WAV + JSON、校验、重命名、删除、导出/分享、时间轴 `segments`、schema 2 转写版本）；只读 `ContentProvider`；纯 JVM 命名规则 |
| `PcmResampler.java`、`ResumePlanner.java`、`QuotaPlanner.java`、`SubtitleFormatter.java`、`AllowedModels.java` | 纯逻辑/模型白名单：重采样、续传决策、LRU 淘汰、字幕格式化与合并、41 个官方模型文件名 |

资源与工具：

- `app/src/main/assets/model-manifest.json`：41 个官方模型/组件的大小、SHA-256 与固定 Hugging Face revision。
- `app/src/main/assets/web/`：生成的 `index.html` 与未改动的 `tinyasr.wasm`、`tinyasr-relaxed.wasm`。
- `app/src/main/assets/licenses/`：由构建脚本同步的 GPL、第三方通知、`CHANGES`、`PRIVACY`、`CHANGELOG` 与上游许可。
- `tools/`：`prepare_web_assets.py`、`test_web_patch.py`、`e2e_web_test.py`、`run-java-tests.ps1`、`check_manifest.py`、`check_apk.py`、`package_apk.py`、`ci.ps1`、`build_model_manifest.py`、`generate_icons.py`、`java-tests/`。
- 根目录：`build-apk.ps1`、`CHANGELOG.md`、`CHANGES.md`、`PRIVACY.md`、`THIRD_PARTY_NOTICES.md`、`LICENSE`、`TEST-REPORT.md`、`DEVICE-VALIDATION.md`、`OPTIMIZATION-PLAN.md`、`docs/screenshots/`。

## 2. Web 页面生成与补丁

`tools/prepare_web_assets.py` 从上游 TinyASR 网页演示（`dkaraush/tinyasr`，当前固定基于 commit `39021c5`；默认读取与本仓库同级的 `tinyasr/web`，可用 `--src`、`--out` 覆盖）生成 Android 使用页：

- 仅打包单线程 WASM（Android 壳未启用跨域隔离，页面以单线程运行，不请求 `*-mt.wasm`）；**上游算法、WASM 二进制与模型内容未修改**。
- 当前生成页面约 91 KiB（v1.6.0 为 93,148 字节，SHA-256 `7186829cdc721cc9175259997a75a9c8e75a7222e278c27a8872bf67416607fe`）；`tinyasr.wasm` 与 `tinyasr-relaxed.wasm` 各约 0.88 MiB，原样复制。
- 补丁范围（详细逐项说明见 [CHANGES.md](../CHANGES.md)）：中文化、移动端样式与文本选择、强制浅色页面主题与原生深色模式配合、隐藏重复标题/不可用保存按钮、移除 Service Worker 分支、CSP、诊断事件转发、`openMic/closeMic` 三级麦克风回退、`setRecordingActive`、页面停止录音通知。
- 录音与字幕钩子：WAV 导出 helper（`__tinyasrRecordingMeta`、`__tinyasrStartWavPrep`、`__tinyasrWavStatus`、`__tinyasrWavChunk`、`__tinyasrClearWav`）、时间轴渲染覆盖与 helper（`__tinyasrTimelineData`、`__tinyasrGetTimelineEncoded`、`__tinyasrRecordingTimelineEncoded`）、播放时当前句自动滚动、`__tinyasrLastTranscription`/`__tinyasrGetLastTranscriptionEncoded`（重新转写完成/错误判定）、录音状态与文本 helper。
- 识别上下文：页面 `__tinyasrGetContext/SetContext` 把本机设置随 `start`、`replay`、`file` 消息传给 Worker；Worker 在创建会话/文件后调用 `tinyasr_session_set_context` 或 `tinyasr_file_set_context`（临时 UTF-8 字符串，`finally` 释放；空值传 NULL、score=0 用默认值），并回传字段长度与强度摘要。生产环境只通过 JS 桥读取本机设置，日志不记录正文。
- 下载错误处理（v1.6.0）：`fetchModelFile` 优先请求 `.gz` 并读取非 2xx 响应体；非 404（如空间不足 HTTP 507、仅 Wi‑Fi 503）直接抛出可读错误，不再回退请求未打包的明文模型；仅 404 时才回退 plain 并读取错误体。`getModel` 对存储/空间/Wi‑Fi/取消/无网络类错误不再追加“请检查网络后重试”。

**补丁契约测试** `tools/test_web_patch.py`：

- 两次独立生成到临时目录并比对字节一致，再与仓库内 `assets/web/index.html` 比对；
- 校验 **40 个必需标记 + 9 个禁止标记**（CSP、中文化文案、各 helper、时间轴覆盖、录音/上下文钩子、`await plain.text()` 等）；有 Node.js 时对 6 个脚本块执行 `node --check`；
- 上游升级后若需调整补丁，应同步更新标记与 `CHANGES.md`，先通过契约测试再运行 E2E。

**主机 E2E** `tools/e2e_web_test.py`：在桌面 Chrome 中用 Playwright 打开生成的页面，经真实 WASM 引擎转写英文/中文 TTS 音频，断言时间轴、自动滚动、`last-transcription`、不可解码文件的 `error` 状态、识别上下文在 `file`/`start`/`replay` 三路径生效及清空后的默认值。测试音频不随仓库分发：默认用 Windows SAPI 即时合成，也可通过 `--en-wav`、`--zh-wav` 提供；需要 `--models`（或默认同级 `tinyasr/models`）中的英语、中文语言包与基础组件。

## 3. 模型下载、校验与缓存

- **清单**：`assets/model-manifest.json` 固定 Hugging Face revision `fd84d0d9d53869464859e521b7e783ddae89f056`，共 41 个文件：
  - 38 个语言包 `<pack>.tzf.gz`（28.72–37.89 MiB，合计约 1.26 GiB）；
  - 3 个基础/可选组件：`silero_vad.onnx.gz`（1.85 MiB）、`tinylid.bin.gz`（3.70 MiB）、`tinypar.tpar.gz`（0.68 MiB）；合计约 6.23 MiB。
  清单由 `tools/build_model_manifest.py` 从官方快照生成，`tools/check_manifest.py` 校验白名单/清单一致性。
- **来源**：依次尝试 `https://hf-mirror.com/TelegramMessenger/TinyASR/resolve/<revision>/models/<file>` 与 `https://huggingface.co/TelegramMessenger/TinyASR/resolve/<revision>/models/<file>`；不使用 GitHub raw。
- **完整性**：下载写入 `.part` 的同时计算 SHA-256；大小或哈希与清单不符即丢弃并尝试下一源；通过后原子改名并写入 `<file>.verified`。已有缓存大小/哈希不符会重新下载；旧版本无 `.verified` 的缓存在首次使用时完整校验并补写标记。启动时清理残留 `.part`。
- **重试**：对 429/5xx/连接中断等瞬时错误逐源退避重试（1.5 s 起），再切换下一个源；不可重试错误直接失败并给出可读中文原因。
- **单飞与并发**：同一文件的并发请求只下载一次，其余等待后复用；清理缓存会取消在途下载并等待其退出，期间新模型请求快速失败，避免清理与下载竞争。
- **触发**：首次准备时下载基础组件（约 6.23 MiB；页面按需请求）；点击录音/选择语言/自动检测到新语种时按需请求对应语言包；文件转写使用的组件同样按需请求。未使用语言不下载。
- **缓存与配额**：模型存放在应用私有目录 `filesDir/models/`（含 `.verified`）；可设置 60/150/300/600/1200 MiB 或不限制（默认 300）；超出按 LRU 淘汰语言包，基础组件与在途下载受保护；支持按项删除与清除全部（同时清理 `.part`/`.verified`）。卸载应用自动清除。
- **下载控制（v1.3.0 起）**：取消保留 `.part`；`Range` + `If-Range`/ETag 断点续传，源不支持或内容变化则从头下载；仅 Wi‑Fi 开关在移动网络下暂停语言包下载。
- **暂停/继续（v1.6.0）**：`DlState` 新增 `PAUSED`（“已暂停”）；`DownloadHandle` 用 `paused`/`pauseLock` 让读取循环等待，继续后沿**同一连接**恢复，取消会关闭连接并唤醒等待。新增 `pauseDownload()`、`resumeDownload()`、`isPaused()`、`hasActiveDownloads()`、`getCurrent()`。下载管理器活动项提供“暂停/继续”与“取消”。
- **空间预检（v1.6.0）**：`serveModel()` 在网络下载前用 `StatFs(modelsDir)` 检查可用空间；要求 `可用字节 ≥ 文件大小 + 16 MiB`，不足返回 HTTP 507 与中文提示（所需/可用 MiB）并写日志。服务端错误（无网络、仅 Wi‑Fi、缓存清理中、等待中断、取消、一般失败、无法创建缓存目录）均为可读中文，页面 `fetchModelFile` 直接显示响应体。
- **通知栏进度（v1.6.0，`DownloadService`）**：`dataSync` 前台服务，通知渠道 `tinyasr_downloads`（IMPORTANCE_LOW、静音、无角标）、通知 ID 43。`serveModel()` 在通过预检后调用 `ensureRunning()`；服务每 500 ms 轮询活动下载，单文件显示 `name  got/total MiB (pct%)` 与进度条，多文件显示聚合数量；动作常量 `DOWNLOAD_PAUSE_ALL`、`DOWNLOAD_RESUME_ALL`、`DOWNLOAD_CANCEL_ALL` 通过 PendingIntent 发回同一 Service，统一作用于全部活动下载；点击通知打开 `MainActivity`；无活动下载时移除通知并 `stopSelf`。通知标题在全部暂停时为“模型下载已暂停”，否则为“正在下载模型”。
- **权限**：Manifest 声明 `INTERNET`、`ACCESS_NETWORK_STATE`、`RECORD_AUDIO`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE_DATA_SYNC` 共 7 项。Android 13+ 首次收到 `page-download/page-status` 且消息以“正在下载”开头时请求 `POST_NOTIFICATIONS`（每进程一次）；拒绝后下载仍由应用内面板管理，只是不显示通知。下载期间切后台不暂停 WebView（`handleLeavingForeground`/`pauseWebView` 检查 `hasActiveDownloads()`）。
- **边界**：通知动作为全部活动任务聚合；暂停保持上游连接，若暂停期间网络中断/超时，继续可能失败并需重新发起（保留 `.part` 可续传）；前台服务受 Android 后台启动限制，强停/进程被杀会中断下载；Android 15 对 `dataSync` 前台服务有累计时长限制。相关验证与真机待办见 `TEST-REPORT.md` 与 `DEVICE-VALIDATION.md`。

## 4. 录音、版本与字幕数据

- **录音生命周期**：默认切后台/锁屏停止录音并释放 `AudioRecord`；可选“继续录音（前台服务）”。录音前申请音频焦点，被来电/闹钟/其他应用抢占或耳机拔出时停止；录音期间保持屏幕常亮。
- **WAV 保存**：页面已有 WAV 编码器按 512 KiB 分片交给原生，写入应用私有 `files/recordings/rec-*.wav`（单声道、16 kHz、16-bit PCM，约 32 KB/秒），配套同名 `.json`；默认不自动保存，可开启结束后自动保存并设置保留 10/50/100（默认）/300 条或不限制。
- **转写版本（schema 2）**：每条录音最多 10 个修订（`revisions`：`id/createdAt/source/lang/transcript/segments`，`current` 指向当前版本），顶层 `transcript`/`segments` 镜像当前版本以兼容旧版本；无 `revisions` 的旧 `.json` 视为 1 个“录音时转写”版本并在首次操作时无损迁移；重命名只改 `name`，不丢版本与音频。单修订正文 ≤200,000 字符、`segments` ≤4,000 条；超过 10 个版本丢弃最旧版本。
- **重新转写**：把已保存 WAV 复制到缓存并交给页面按当前语言/模型设置重新识别，结果作为新版本追加；失败/超时（180 秒）/静音不改旧版本；当前页面结果会被替换；录音进行中禁止重新转写。
- **录音库播放**：`MediaPlayer` 播放应用保存的 16 kHz 单声道 PCM WAV，显示进度与逐句时间轴；点击句子跳转、播放中高亮并自动滚动当前句；旧录音无时间轴也可播放。
- **字幕**：`SubtitleFormatter` 生成 `mm:ss`/`h:mm:ss`、SRT/VTT 与带时间轴文本；单片段导出到公共“下载/TinyASR/”，不申请存储权限（Android 10+ 经 MediaStore；Android 8–9 回退到应用专属外部目录）。`SubtitleFormatter.mergeWithOffsets(paras, 500)` 提供多片段合并（按片段顺序累加、段间固定 500 ms，不做静音对齐）；批量 ZIP 含 `part-NN.srt/.vtt` 与说明。字幕文件通过 `RecordingProvider` 的 `/subtitles/<name>` 路径分享，文件写在 `cacheDir/subtitles/`（临时缓存，系统可清理）。单文件 SRT/VTT 仅导出当前片段；带时间轴文本包含全部片段。
- **识别上下文**：`AppSettings` 保存标题/说明/相关文本/强度；上限分别为 2,000/10,000/10,000 字符，强度范围 0.5–3.0（默认 1.5，非法值拒绝），输入与读取双重 trim/限制；仅保存在本机 SharedPreferences，不写入录音 `.json`，不上传。

## 5. 安全与隐私实现

- `AndroidManifest.xml`：`allowBackup=false`、`usesCleartextTraffic=false`；仅 7 项权限；`RecordingProvider` 为 `exported=false`、`grantUriPermissions=true` 且仅暴露白名单路径。
- **WebView 加固**：本地页面带 CSP（Meta + 响应头）；WebAssetServer 拦截非本地/非模型主机的页面请求并记录，外部链接仅用系统浏览器打开；`allowFileAccess=false`、file URL 跨域/保存表单/定位/数据库关闭、开启 Safe Browsing；release 不启用 WebView 调试；JS 桥仅保留必要方法并校验受信页面；复制文本在 Android 13+ 标记为敏感剪贴板内容。
- **模型与网络**：仅从固定 revision 的官方模型源下载；下载与缓存均校验 SHA-256；外部模型请求只允许清单内文件；不自动上传任何数据。
- **本地数据**：音频、转写与时间轴只存于应用私有目录（除非用户主动导出/分享）；诊断日志异步落盘、显示时清理控制字符，保存前说明包含/不包含内容；识别上下文字段只通过 JS 桥在本机传给 WASM 引擎。
- **构建安全**：签名密钥与口令不进入仓库或文档，仅通过环境变量/参数提供；APK 发布校验验证签名与证书指纹、精确权限集、provider 与包内文档一致性。

## 6. 构建、测试与发布门禁

**环境要求**：JDK 17+（`javac`/`jar`）、Android SDK `platforms;android-35` 与 `build-tools;35.0.0`（`ANDROID_HOME` 或脚本 `-Sdk`）、Python 3、Node.js（可选，用于 `node --check`）、Windows PowerShell 5.1（构建/CI 脚本）；主机 E2E 需要 Chrome、Playwright 与模型目录；Windows 上 E2E 可用 SAPI 合成测试音频。无 Gradle。

**构建** `build-apk.ps1`（默认版本 1.6.0 / versionCode 13，可用 `-VersionName`、`-VersionCode` 覆盖）：

1. 将根目录 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`CHANGES.md`、`PRIVACY.md`、`CHANGELOG.md` 同步到 `assets/licenses/`（`tinyasr-LICENSE.txt` 为 GPL 文本）；
2. `aapt2` 编译/链接资源与 Manifest → `javac --release 11` → `d8 --min-api 26` 生成 `classes.dex` → 写入未签名 APK，`zipalign` 对齐，`apksigner` 签名（v1+v2+v3，校验 v2/v3）并输出 SHA-256；
3. 签名参数来自 `TINYASR_KS_PATH`、`TINYASR_KS_PASS`、`TINYASR_KEY_ALIAS` 环境变量或 `-KsPath/-KsPass/-KeyAlias`；缺少则报错退出；
4. `package_apk.py` 写入 `classes.dex` 时固定 ZIP 条目时间为 1980-01-01，配合确定性 RSA/SHA-384 签名实现同机同工具链可复现。

**CI 门禁** `tools/ci.ps1`（`-CheckRepro` 追加第二次构建逐阶段比较；支持 `-SkipE2e`、`-SkipBuild`、`-SkipApkCheck`、`-SkipPatchTest`、`-ModelsDir`、`-VersionName`、`-VersionCode`）：

1. 页面补丁契约 `tools/test_web_patch.py`：确定性重生成、页面一致、40 必需 + 9 禁止标记、6 个脚本块语法检查；
2. `tools/run-java-tests.ps1`：**110 项 JVM 断言**（`PcmResamplerTest` 9、`ResumePlannerTest` 23、`QuotaPlannerTest` 8、`RecordingNamingTest` 30、`SubtitleTest` 40）+ `check_manifest.py`；
3. 主机 E2E `tools/e2e_web_test.py`：中英文真实 WASM 转写、时间轴/自动滚动/`last-transcription`/`error`/识别上下文三路径与清空；
4. APK 构建；`-CheckRepro` 时比较两次构建的 `app-unsigned.apk`、`app-with-dex.apk`、`app-aligned.apk`、`classes.dex` 与最终 APK 是否 identical；
5. `tools/check_apk.py`：包名/versionName/versionCode、精确 7 项权限、必需类（含 `DownloadService`）、`RecordingProvider`（名称/authority/exported/grantUriPermissions）、`apksigner` v2+v3 与证书指纹、`zipalign -c -p 4`、无模型文件（按扩展名检查）、必需资产、包内页面/模型清单/5 份文档与仓库逐字节一致、包内 CHANGELOG 当前版本行匹配。

v1.6.0 最终结果：`CI_OK`、`PATCH_TEST_OK`、`JAVA_TESTS_OK`、`E2E_OK`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`；最终 APK 874,926 字节 / `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480`。注意：发布门禁通过不包含真机验证；新增功能若无对应自动化断言，需在 `TEST-REPORT.md` 记录手工/模拟器实测及未验证项。

**发布与归档**：提升版本号（`build-apk.ps1` 默认值与文档）→ 更新 `CHANGELOG.md`、`CHANGES.md`、`PRIVACY.md`（如涉及权限/数据变更）→ 运行 `ci.ps1 -CheckRepro` → 将旧 APK/`.idsig` 移入 `dist/old/`（该目录不入库）→ 提交当前 APK 并更新 `README.md`、`TEST-REPORT.md`、`DEVICE-VALIDATION.md`、`OPTIMIZATION-PLAN.md`。**最终 CI 之后不要修改会打进 APK 的文档**（`CHANGELOG`/`PRIVACY`/`CHANGES` 及其 `assets/licenses` 副本），否则需重新构建并复验。

## 7. 已知限制与验证边界

- **真机验证尚未执行**：开发环境无实体设备；现有证据来自 Android 15（API 35）ATD 模拟器（WebView 124、主机静音模式 `-no-audio`、USB 调试 root）、桌面 Chrome E2E 与 JVM 单测。47 项真机清单（包括 v1.6.0 新增 8 项 D-D1～D-D8）全部待验证，见 [DEVICE-VALIDATION.md](../DEVICE-VALIDATION.md)。
- **v1.6.0 下载/首启边界**：通知栏暂停/继续/取消为全部活动下载的聚合操作；通知动作在模拟器上通过 `am startservice` 发送与通知 PendingIntent 相同的 service action 验证，**未实际点按通知栏按钮**；`POST_NOTIFICATIONS` 拒绝/重新授权流程、通知“取消下载”动作、应用切后台/锁屏后的持续下载未在模拟器上完整覆盖；真实磁盘不足（HTTP 507 分支）未在设备上制造；暂停期间断网/超时后继续可能失败；应用被强停/进程被杀会中断下载；前台服务受后台启动限制；Android 15 `dataSync` 前台服务有累计 6 小时/24 小时限制；失败页“重试”重新加载页面，会丢失当前页面未保存的转写结果；失败页“网络设置”按钮、引导“跳过/查看功能清单”单独分支在模拟器上未单独走查；通知权限被拒时下载不显示通知但应用内面板可用为代码路径。
- **模拟器镜像限制**：`aosp_atd` 镜像无 DocumentsUI 文件选择器、无系统状态栏/SystemUI、无声音输出，且 `-no-audio` 下采集为静音（峰值约 7）。因此文件选择器交互、实际听感、外放/蓝牙/耳机路由、真实语音识别、通知栏界面截图与第三方分享接收未在设备侧验证；文件转写（包括分享导入）由设备侧真实 TTS WAV 与桌面 Chrome E2E 覆盖。
- **WASM panic（待排查）**：有真实设备截图显示，在约 20 秒中文语音、自动检测为中文后出现 `RuntimeError: unreachable`，堆栈指向 `tinyasr::model::Layer::forward` → `tinyasr::pool::zeros` → `alloc::raw_vec::capacity_overflow`（WASM 函数索引与 APK 内 `tinyasr.wasm` 的 name 段一致）。这是上游 WASM 引擎内部编码器前向路径的 Rust panic，不是网络/磁盘/Java/JS 错误；本地未复现、根因待上游定位，v1.6.0 未修复。应用侧在 Worker 报错后尚未自动停止录音、释放麦克风、复位“录音中”状态或重建 Worker，错误堆栈会直接显示在结果区，这也是待修复项。排查时请收集完整诊断日志、设备/Android/WebView 版本，并尝试清空识别上下文、手动选中文、缩短录音做 A/B。
- **识别上下文**：仅验证保存/读取、三路径调用真实 WASM `set_context`、清空后默认与无崩溃；对专名、同音词的准确率增益尚未量化，需按 `DEVICE-VALIDATION.md` D-C3 用 5–10 个专名样本人工对比；模拟器对话框用 ASCII 字段验证，中文标题仅在 Chrome E2E 中经页面 hook 验证。上下文修改对下一次识别生效，不改变正在进行的会话；空内容不启用偏置；不写入录音 `.json` 或导出文件。
- **可复现构建**：只在同一台 Windows 机器、同一 JDK / Android SDK / Python 环境且使用同一 RSA/SHA-384 签名密钥时验证两次构建一致；换机器、工具版本或使用 ECDSA/DSA 等随机化签名后可能不同，需重新验证并记录哈希。
- **系统兼容**：系统 WebView 过旧（< Chromium 91）不支持 WASM SIMD / `DecompressionStream`，页面启动失败；鸿蒙/卓易通从未在实体机验证，原生 `AudioRecord` 回退已在模拟器复现 `NotReadableError: Could not start audio source` 后验证静音重开与释放；Android 8–9 公共目录不可写时的导出回退路径未在设备验证（测试机为 Android 15，API 29+ 经 MediaStore 导出已验证）。
- **导出/分享/播放**：录音库保存与播放验证了文件校验、时长、进度推进、跳句、暂停/续播与完成，但无声音输出，实际听感与蓝牙/耳机路由待真机；`.txt` 与字幕文本在无第三方文本应用的 ATD 上由系统自动交给 Bluetooth；`.srt`/`.vtt` 文件分享只显示系统选择器（无接收应用）；WAV 分享面板已验证。
- **版本/数据上限**：单修订正文 200,000 字符、时间轴 4,000 条、每条录音最多 10 个版本、重新转写 180 秒超时；重新转写会替换页面结果；不含翻译；页面不保留多轮转写历史，需及时复制或保存；旧录音无时间轴数据时不提供字幕导出；批量 ZIP/合并 SRT 仅作用于页面时间轴；合并按固定 500 ms 间隔、不做静音对齐。
- **版本信息与模型源**：应用内版本更新为离线内置 `CHANGELOG.md`，未接入在线检查更新；模型仅从固定 revision 的 `hf-mirror.com` 与 `huggingface.co` 获取，若所在网络均不可达，需在 `WebAssetServer.MODEL_SOURCES` 增加可达官方镜像并重新发布；仍为单线程 WASM，v2.0 才评估原生 Rust 引擎或多线程 WASM。

## 8. 操作截图说明

`docs/screenshots/` 中的 6 张 PNG 均为 v1.6.0 最终 APK 在 Android 15（API 35）`aosp_atd` 模拟器上以 `adb shell screencap -p` 直接抓取的 1080×1920 原始画面（`wm density 420`、浅色主题、未做界面合成/拼接）：

| 文件 | 内容与生成方式 |
|---|---|
| `01-home.png` | 清空数据后联网启动，基础组件准备就绪的主界面 |
| `02-transcription.png` | 通过 `ACTION_SEND` 分享导入一段本机用 Windows SAPI（Microsoft Zira）合成的 17.3 秒英文 TTS WAV；应用自动检测 English（81%）、下载并校验 `en-ru-uk.tzf.gz`（33,400,935 字节）、完成文件转写（239 字 / 4 句，时间轴 00:00–00:16），结果区滚动到顶部 |
| `03-download-active.png` | 删除 `en-ru-uk.tzf.gz` 缓存后再次分享导入同一 WAV，触发真实下载；在下载管理器中截取“35% 11.2/31.9 MiB”、可“暂停/取消”的进度界面 |
| `04-download-paused.png` | 在上述下载中点击“暂停”，截取“已暂停 15.0/31.9 MiB”、可“继续/取消”的状态；随后恢复并完成下载与校验 |
| `05-onboarding.png` | `pm clear` 后联网启动，在首次引导第 1/3 步截取（准备模型、网络/存储提示与下载管理入口） |
| `06-failure.png` | 再次 `pm clear` 并关闭 Wi‑Fi/移动数据后启动，页面启动失败触发“首次准备未完成”原生对话框；先跳过覆盖其上的首启引导以露出失败页，再截取错误摘要、建议与“网络设置 / 离线说明 / 重试” |

补充说明：

- 截图仅使用应用自身的 UI 与本地合成/公开测试内容（TTS 英文示例、公开模型），不含个人数据或真实录音。
- `aosp_atd` 镜像默认关闭 HWUI 绘制，直接 `screencap` 可能得到全黑 PNG；在 root 模拟器上执行 `adb shell setprop debug.hwui.drawing_enabled 1` 并重启应用后即可正常截图。本机截图为浅色主题（`cmd uimode night no`），分辨率为 1080×1920（`wm size 1080x1920`、`wm density 420`）。
- 该 ATD 镜像不含系统状态栏/通知栏，故截图不展示通知栏下载进度；通知栏行为（通知 ID 43、`tinyasr_downloads` 渠道、ONGOING/FOREGROUND_SERVICE 标志、暂停/继续动作与自动清除）由 `dumpsys notification`、`dumpsys activity services` 与日志在 `TEST-REPORT.md` 中记录。
- 截图更新流程：启动同一 AVD 并安装当前 APK → 按上表流程操作 → `adb exec-out screencap -p > docs/screenshots/<name>.png` → 检查画面无剪贴板/通知/个人数据 → 更新本节与 README 说明。若未来版本改动界面，请重新截取对应图片并保持 README 描述与实际画面一致。
