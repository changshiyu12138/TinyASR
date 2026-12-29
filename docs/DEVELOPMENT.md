# 开发与实现说明

本文面向维护者与贡献者，记录架构、页面补丁、模型下载管线、构建与测试门禁、安全实现、已知限制及截图说明。面向用户的安装与功能概览见 [README.md](../README.md)。

## 1. 架构与源码结构

应用由 **原生 Android 壳（Java，无 Gradle）**、**加固与中文化后的 WebView 页面** 和 **TinyASR WASM 引擎（v1.6.2 带长录音补丁）** 三部分组成：

- `MainActivity` 启动本地虚拟 HTTPS 源（`appassets.androidplatform.net`），在 WebView 中加载 `assets/web/index.html`；页面内完成录音/文件解码、WASM 识别、时间轴渲染与 WAV 编码。
- `WebAssetServer` 提供本地页面、模型清单、模型下载与缓存管理；页面对模型的请求由原生代理到上游镜像，逐字节校验后写入 `filesDir/models/` 并回传给页面。
- 原生与页面通过受信 JS 桥和 `NativeBridge` 事件通信（日志、录音电平/状态、分享导入、重新转写结果、识别上下文等）。
- 模型不随 APK 分发，页面不包含模型文件；所有识别均在本机完成。

主要源码（v1.6.2，Java 共 18 个类、8,136 行；英文界面由 `UiLocale`/`UiText` 驱动）：

| 文件 | 职责 |
|---|---|
| `app/src/main/java/com/tinyasr/mobile/MainActivity.java` | WebView 宿主、权限与麦克风回退、文件选择与分享导入、剪贴板/编辑、菜单、诊断、许可与版本信息、录音库与转写版本、时间轴字幕、内置播放器、识别上下文、下载管理 UI、首启失败页与三步引导 |
| `WebAssetServer.java` | 本地资产与模型代理、清单校验、单飞下载、Range 续传、暂停/继续/取消、空间预检、缓存配额与清理、外部请求拦截 |
| `DownloadService.java` | v1.6.0 新增的 `dataSync` 前台服务：通知栏进度、暂停/继续/取消全部活动下载、自动启动与结束 |
| `BackgroundRecordingService.java` | 可选“后台继续录音”模式的 `microphone` 前台服务与通知（含停止动作） |
| `NativeMic.java` | WebView 音频不可用时的原生 `AudioRecord` 回退（音源/采样率协商、重采样、非阻塞读取与安全释放） |
| `DiagLog.java` | 单写线程 + 有界队列的异步日志、限频、滚动、脱敏展示与纯日志导出；v1.6.2 增加诊断报告生成与诊断包 ZIP 导出 |
| `DiagnosticPack.java` | v1.6.2 纯 Java 的确定性诊断 ZIP 构建（`report.txt` / `page-diagnostic.json` / `tinyasr.log`），可被 JVM 测试 |
| `AppSettings.java` | SharedPreferences 设置（后台策略、仅 Wi‑Fi、缓存上限、首启标记、识别上下文、自动保存与保留条数等） |
| `RecordingStore.java`、`RecordingProvider.java`、`RecordingNaming.java` | 录音库（WAV + JSON、校验、重命名、删除、导出/分享、时间轴 `segments`、schema 2 转写版本）；只读 `ContentProvider`；纯 JVM 命名规则 |
| `PcmResampler.java`、`ResumePlanner.java`、`QuotaPlanner.java`、`SubtitleFormatter.java`、`AllowedModels.java` | 纯逻辑/模型白名单：重采样、续传决策、LRU 淘汰、字幕格式化与合并、41 个官方模型文件名 |
| `UiText.java`、`UiLocale.java` | v1.6.1：界面语言解析（跟随系统/手动）、`values-en` 资源配置与原生映射（v1.6.2 共 497 条：489 条中文文案 + 8 条标点辅助）；纯 Java 的 `UiText.resolve/translate/t` 可被 JVM 测试 |

资源与工具：

- `app/src/main/assets/model-manifest.json`：41 个官方模型/组件的大小、SHA-256 与固定 Hugging Face revision。
- `app/src/main/assets/web/`：生成的 `index.html`（中文）与 `index_en.html`（English，v1.6.1）、v1.6.2 按上游 issue #72 补丁重编的 `tinyasr.wasm` 与 `tinyasr-relaxed.wasm`。
- `app/src/main/assets/licenses/`：由构建脚本同步的 GPL、第三方通知、`CHANGES`、`PRIVACY`、`CHANGELOG` 与上游许可。
- `tools/`：`prepare_web_assets.py`、`test_web_patch.py`、`e2e_web_test.py`、`run-java-tests.ps1`、`check_manifest.py`、`check_apk.py`、`package_apk.py`、`ci.ps1`、`build_model_manifest.py`、`generate_icons.py`、`gen_ui_text.py`、`web_i18n_en.json`、`ui_i18n_en.json`、`patches/tinyasr-session-overdue.patch`、`java-tests/`。
- 根目录：`build-apk.ps1`、`CHANGELOG.md`、`CHANGES.md`、`PRIVACY.md`、`THIRD_PARTY_NOTICES.md`、`LICENSE`、`TEST-REPORT.md`、`DEVICE-VALIDATION.md`、`OPTIMIZATION-PLAN.md`、`docs/screenshots/`。

## 2. 界面语言自动检测与双语 UI（v1.6.1）

- **检测与解析**（`UiLocale.java`、`UiText.java`）：偏好值保存在 `settings` SharedPreferences 的 `ui_language`（`auto` / `zh` / `en`，默认 `auto`）。`UiText.resolve(pref, systemLanguage)`：显式 `zh`/`en` 直接生效；`auto` 时系统语言以 `zh` 开头（简体/繁体中文）使用中文，其他任何语言（en、ja、fr 等）回退 English。`UiLocale.systemLanguage()` 始终读取 `Resources.getSystem()` 的全局配置，避免已被覆盖的 Activity 资源造成“跟随系统”误判。
- **应用语言**：`MainActivity`、`DownloadService`、`BackgroundRecordingService` 在 `attachBaseContext()` 调用 `UiLocale.wrap(base)`：设置 `UiText` 进程语言并用 `createConfigurationContext` 把资源 locale 设为 `zh_CN` 或 `en_US`（`values/strings.xml` 中文默认、`values-en/strings.xml` 英文）。`UiText.setLanguage` 在进入页面/服务线程前完成，`WebAssetServer`、`DiagLog`、`RecordingStore` 等通过 `UiText.t()` 使用同一语言。
- **原生文案**：所有中文 Java 字符串字面量由迁移脚本统一包裹为 `UiText.t("中文原文")`（涉及 `MainActivity`、`WebAssetServer`、`DownloadService`、`BackgroundRecordingService`、`DiagLog`、`RecordingStore`，v1.6.1 为 474 条中文文案 + 8 条标点辅助，v1.6.2 为 489 条中文文案 + 8 条标点辅助，映射表共 497 条）；`tools/ui_i18n_en.json` 保存中文原文到英文的映射，`tools/gen_ui_text.py` 生成 `UiText.java` 的静态 `EN` Map。中文模式直接返回原文，英文模式查表；未知键原样返回。新增中文界面字面量时必须同时加入 JSON 并重新生成 `UiText.java`（`tools/test_web_patch.py` 会检查未包裹字面量、缺失翻译、CJK 残留与格式占位符一致性）。
- **切换与重载**：菜单“界面语言（跟随系统 / 简体中文 / English）”调用 `showLanguageDialog()`；确认后 `applyUiLanguage()` 保存偏好、设置 `UiText` 语言并 `recreate()` Activity；页面随新语言重新加载。录音中、重新转写中或存在活动下载时拒绝切换并提示先结束；切换确认提示当前页面未保存的转写会丢失。模型缓存、设置、录音、识别上下文等数据不受影响；未新增权限与网络访问。
- **Web 页面双语**：`tools/prepare_web_assets.py` 先按原流程生成中文 `index.html`（v1.6.2：105,698 字节，SHA-256 `1090437650fadf9179f70825bf417bfb4285ed504b12a28614f394886bebaa4e`），再通过 `tools/web_i18n_en.json` 的 96 条有序替换生成英文 `index_en.html`（v1.6.2：105,399 字节，SHA-256 `c007d203f2ee217bccc82975dd764e6cab4e7b7b20c82972640e2597e6453fc9`）；英文页 `<html lang="en">`、无 CJK 字符，功能钩子/CSP/时间轴/上下文/错误响应体等同中文页。`WebAssetServer.WEB_ASSETS` 增加 `index_en.html`；`UiText.isEnglish()` 时 `/web/index.html` 实际提供英文页，中文模式仍提供中文页。
- **原生-页面状态前缀约定**：`MainActivity` 的 `NativeBridge.log` 用 `t("正在下载")`、`t("启动失败")`、`t("模型下载失败")` 识别页面状态。英文页对应输出 `Downloading …`、`Startup failed: …`、`Model download failed (…)`，中文页保持原中文前缀；两种语言下通知权限请求与首启失败页检测都成立（模拟器已验证英文失败页与重试）。
- **已知边界**：界面只提供简体中文与 English；English 模式下内置完整 `PRIVACY.md`/`CHANGELOG.md`/`CHANGES.md` 及许可正文仍为中文/上游原文（核心隐私摘要与界面操作已英文）。切换语言会重载页面；真实设备上的系统语言/区域、ROM 行为与英文全流程待验证。

## 2.1 长录音修复、引擎出错恢复与诊断包（v1.6.2）

- **长录音根因**：真实设备长中文录音的堆栈为 `tinyasr::model::Layer::forward` → `tinyasr::pool::zeros` → `alloc::raw_vec::capacity_overflow`。上游 issue #72 指出：实时 `Session` 的重解码间隔 `gap` 按上一次解码耗时增长；慢设备上一次全上下文解码耗时超过新增音频时，未提交区会不断累积（issue 复现 5 分钟约 1.1 GB），最终在编码器分配巨大临时缓冲时容量溢出。中文连续语音/较少停顿与移动端 WASM 较慢解码会放大。
- **引擎修补**：`tools/patches/tinyasr-session-overdue.patch` 对 `tinyasr/src/session.rs` 的 `Session::frame()` 增加 `overdue = pos - open0 >= CAP && pos - full_at >= CAP / 4`，在未提交区 ≥20 秒且距上次重解码新增 ≥5 秒时不再等待 `gap`，强制重解码让 `commit()` 按最长停顿/句末切回。仅修改这一条件，模型、API、输出格式与快速设备路径不变。补丁来自上游 issue #72 的建议（非上游已合并版本）。
- **WASM 重建**（仅单线程构建，APK 不打包 `*-mt.wasm`）：在 `tinyasr/web/wasm` 下用 stable Rust 1.95 + `rustup target add wasm32-unknown-unknown`：
  `RUSTFLAGS="-C target-feature=+simd128" cargo build --release --target wasm32-unknown-unknown --target-dir ../../target/wasm-fix`（输出 `tinyasr_web.wasm` → `web/tinyasr.wasm`，888,359 字节 / `695bb665…`）；`RUSTFLAGS="-C target-feature=+simd128,+relaxed-simd" ... --target-dir ../../target/wasm-fix-relaxed`（→ `web/tinyasr-relaxed.wasm`，884,445 字节 / `bda9254d…`）。不设置 nightly 专用的 `CARGO_PROFILE_RELEASE_TRIM_PATHS`（stable 不支持）。`prepare_web_assets.py` 原样复制这两个构建产物。
- **页面出错恢复**：`worker-src` 的 `catch` 随错误附带 `diag`（WASM 内存字节数、sessionActive、modelCount）；`worker.onmessage` 路径调用 `window.__tinyasrEngineError(m.text, m.diag)`。注入脚本包装 `engineWorker`：识别 Worker 的 `error`/`messageerror` 也进入同一处理；LID Worker 的错误仅记录并停用语言检测。出错时（有录音）：`recording=null`、`closeMic`（含原生回退 `stopNativeMic` 与 `setRecordingActive(false)`）、未提交 `openW/tail` 并入当前转写并清除“识别中”、保留 `recAudio` 供回放/保存、调用原生 `onEngineError`、自动保存流程（若开启）；随后终止旧 Worker、`ready=false`、清空模型表，`__tinyasrRecoverEngine` 重新加载 WASM/VAD/tinypar 建 Worker；新 Worker `ready` 后恢复按钮并显示“识别引擎已恢复…”。恢复期间 Worker 再出错会延迟重试；文件转写出错同时把 `__tinyasrLastTranscription` 置为 `error` 并保留已有字符/时间轴。
- **页面诊断快照**：`window.__tinyasrDiagnosticSnapshot()` 返回 JSON（schema=1）：`page`（ready/dead/recovering/workerPresent/recoveryCount/fileMode）、`model`、`recording`（active/seconds/audioSeconds/audioSamples/audioChunks）、`transcript`（chars/timelineSegments/paragraphs，仅计数）、`engine`（lastError/lastWorker/recentErrors）、`lastTranscription`（state/lang/chars/error，仅计数）、JS 堆（若浏览器提供）与 UA。不包含转写正文或音频。`__tinyasrGetDiagnosticEncoded()` 返回 `encodeURIComponent(JSON)` 供原生读取。
- **原生诊断包**：`DiagLog.exportDiagnostics(context, pageSnapshot, appState)` 组合 `DiagnosticPack.buildZip()`（`report.txt`、`page-diagnostic.json`、`tinyasr.log`）；Android 10+ 经 MediaStore 写入 `下载/TinyASR/tinyasr-diagnostics-YYYYMMDD-HHmmss.zip`（MIME `application/zip`，无需存储权限），旧版本/失败回退外部 `files/logs/` 或内部 `logs/`。诊断日志对话框按钮“下载诊断/Download”先弹确认说明，再在 UI 线程通过 `evaluateJavascript(__tinyasrGetDiagnosticEncoded)` 取快照、I/O 线程打包保存。引擎出错时 `NativeBridge.onEngineError(message, wasRecording)` 弹原生摘要对话框，提供一键“下载诊断包/Download bundle”。报告与快照不包含转写正文。

## 3. Web 页面生成与补丁

`tools/prepare_web_assets.py` 从上游 TinyASR 网页演示（`dkaraush/tinyasr`，当前固定基于 commit `39021c5`；默认读取与本仓库同级的 `tinyasr/web`，可用 `--src`、`--out` 覆盖）生成 Android 使用页：

- 仅打包单线程 WASM（Android 壳未启用跨域隔离，页面以单线程运行，不请求 `*-mt.wasm`）；v1.6.1 前上游算法、WASM 与模型未修改；v1.6.2 对 `session.rs` 应用 issue #72 的 `overdue` 上限并重编两个单线程 WASM（见 §2.1），模型与其余算法未修改。
- 当前生成中文页面约 103 KiB（v1.6.2：105,698 字节，SHA-256 `1090437650fadf9179f70825bf417bfb4285ed504b12a28614f394886bebaa4e`）；英文页面 `index_en.html` 105,399 字节（SHA-256 `c007d203f2ee217bccc82975dd764e6cab4e7b7b20c82972640e2597e6453fc9`），由 `tools/web_i18n_en.json` 的 96 条有序替换从中文页生成并在 `prepare_web_assets.py` 中做“无 CJK 残留”断言；`tinyasr.wasm` 888,359 字节、`tinyasr-relaxed.wasm` 884,445 字节（v1.6.2 原样复制已重编的 `tinyasr/web` 产物）。
- 补丁范围（详细逐项说明见 [CHANGES.md](../CHANGES.md)）：中文化、移动端样式与文本选择、强制浅色页面主题与原生深色模式配合、隐藏重复标题/不可用保存按钮、移除 Service Worker 分支、CSP、诊断事件转发、`openMic/closeMic` 三级麦克风回退、`setRecordingActive`、页面停止录音通知。
- 录音与字幕钩子：WAV 导出 helper（`__tinyasrRecordingMeta`、`__tinyasrStartWavPrep`、`__tinyasrWavStatus`、`__tinyasrWavChunk`、`__tinyasrClearWav`）、时间轴渲染覆盖与 helper（`__tinyasrTimelineData`、`__tinyasrGetTimelineEncoded`、`__tinyasrRecordingTimelineEncoded`）、播放时当前句自动滚动、`__tinyasrLastTranscription`/`__tinyasrGetLastTranscriptionEncoded`（重新转写完成/错误判定）、录音状态与文本 helper。
- 识别上下文：页面 `__tinyasrGetContext/SetContext` 把本机设置随 `start`、`replay`、`file` 消息传给 Worker；Worker 在创建会话/文件后调用 `tinyasr_session_set_context` 或 `tinyasr_file_set_context`（临时 UTF-8 字符串，`finally` 释放；空值传 NULL、score=0 用默认值），并回传字段长度与强度摘要。生产环境只通过 JS 桥读取本机设置，日志不记录正文。
- 英文页面（v1.6.1）：标题/按钮/动态状态/错误/模型显示名等全部界面文案翻译为英文；语言列表使用英文语言名（保留各语言原生名称），模型下拉使用英文组合名；`zh` 语言名显示为 `Chinese`。JavaScript 代码逻辑、DOM id、事件、CSP 与原生桥保持不变。
- 下载错误处理（v1.6.0）：`fetchModelFile` 优先请求 `.gz` 并读取非 2xx 响应体；非 404（如空间不足 HTTP 507、仅 Wi‑Fi 503）直接抛出可读错误，不再回退请求未打包的明文模型；仅 404 时才回退 plain 并读取错误体。`getModel` 对存储/空间/Wi‑Fi/取消/无网络类错误不再追加“请检查网络后重试”。

**补丁契约测试** `tools/test_web_patch.py`：

- 两次独立生成到临时目录并比对字节一致，再与仓库内 `assets/web/index.html` 比对；
- 校验中文页 **50 个必需标记 + 10 个禁止标记**（CSP、中文化文案、各 helper、时间轴覆盖、录音/上下文/出错恢复/诊断快照钩子、`await plain.text()` 等）与英文页 **18 个必需标记 + 无 CJK**；有 Node.js 时对中英文页各 6 个脚本块执行 `node --check`；另检查原生 i18n 映射表（497 条，含 489 条中文文案与 8 条标点辅助）覆盖全部中文 Java 字面量、全部已用 `UiText.t()` 包裹、译文非空无 CJK、`%s/%d/%.2f` 占位符一致；
- 上游升级后若需调整补丁，应同步更新标记与 `CHANGES.md`，先通过契约测试再运行 E2E。

**主机 E2E** `tools/e2e_web_test.py`：在桌面 Chrome 中用 Playwright 打开生成的页面，经真实 WASM 引擎转写英文/中文 TTS 音频，断言时间轴、自动滚动、`last-transcription`、不可解码文件的 `error` 状态、识别上下文在 `file`/`start`/`replay` 三路径生效及清空后的默认值；v1.6.2 还检查诊断快照（仅计数/无正文）、模拟引擎错误后的自动恢复（Worker 重建、恢复次数、状态文案）以及恢复后真实 WASM 再次转写成功。测试音频不随仓库分发：默认用 Windows SAPI 即时合成，也可通过 `--en-wav`、`--zh-wav` 提供；需要 `--models`（或默认同级 `tinyasr/models`）中的英语、中文语言包与基础组件。

## 4. 模型下载、校验与缓存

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
- **空间预检（v1.6.0；v1.6.1 修复）**：`serveModel()` 在网络下载前确保 `modelsDir` 存在（`mkdirs()`），再用 `StatFs(modelsDir)` 检查可用空间；要求 `可用字节 ≥ 文件大小 + 16 MiB`，不足返回 HTTP 507 与可读提示（所需/可用 MiB）并写日志。v1.6.0 首次安装时目录尚未创建会导致 `StatFs` 抛异常并跳过预检；v1.6.1 在预检前创建目录，首次下载也会检查。服务端错误（无网络、仅 Wi‑Fi、缓存清理中、等待中断、取消、一般失败、无法创建缓存目录）均为可读文本（中文或英文，取决于界面语言），页面 `fetchModelFile` 直接显示响应体。
- **通知栏进度（v1.6.0，`DownloadService`）**：`dataSync` 前台服务，通知渠道 `tinyasr_downloads`（IMPORTANCE_LOW、静音、无角标）、通知 ID 43。`serveModel()` 在通过预检后调用 `ensureRunning()`；服务每 500 ms 轮询活动下载，单文件显示 `name  got/total MiB (pct%)` 与进度条，多文件显示聚合数量；动作常量 `DOWNLOAD_PAUSE_ALL`、`DOWNLOAD_RESUME_ALL`、`DOWNLOAD_CANCEL_ALL` 通过 PendingIntent 发回同一 Service，统一作用于全部活动下载；点击通知打开 `MainActivity`；无活动下载时移除通知并 `stopSelf`。通知标题在全部暂停时为“模型下载已暂停”，否则为“正在下载模型”。
- **权限**：Manifest 声明 `INTERNET`、`ACCESS_NETWORK_STATE`、`RECORD_AUDIO`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE_DATA_SYNC` 共 7 项。Android 13+ 首次收到 `page-download/page-status` 且消息以“正在下载”开头时请求 `POST_NOTIFICATIONS`（每进程一次）；拒绝后下载仍由应用内面板管理，只是不显示通知。下载期间切后台不暂停 WebView（`handleLeavingForeground`/`pauseWebView` 检查 `hasActiveDownloads()`）。
- **边界**：通知动作为全部活动任务聚合；暂停保持上游连接，若暂停期间网络中断/超时，继续可能失败并需重新发起（保留 `.part` 可续传）；前台服务受 Android 后台启动限制，强停/进程被杀会中断下载；Android 15 对 `dataSync` 前台服务有累计时长限制。相关验证与真机待办见 `TEST-REPORT.md` 与 `DEVICE-VALIDATION.md`。

## 5. 录音、版本与字幕数据

- **录音生命周期**：默认切后台/锁屏停止录音并释放 `AudioRecord`；可选“继续录音（前台服务）”。录音前申请音频焦点，被来电/闹钟/其他应用抢占或耳机拔出时停止；录音期间保持屏幕常亮。
- **WAV 保存**：页面已有 WAV 编码器按 512 KiB 分片交给原生，写入应用私有 `files/recordings/rec-*.wav`（单声道、16 kHz、16-bit PCM，约 32 KB/秒），配套同名 `.json`；默认不自动保存，可开启结束后自动保存并设置保留 10/50/100（默认）/300 条或不限制。
- **转写版本（schema 2）**：每条录音最多 10 个修订（`revisions`：`id/createdAt/source/lang/transcript/segments`，`current` 指向当前版本），顶层 `transcript`/`segments` 镜像当前版本以兼容旧版本；无 `revisions` 的旧 `.json` 视为 1 个“录音时转写”版本并在首次操作时无损迁移；重命名只改 `name`，不丢版本与音频。单修订正文 ≤200,000 字符、`segments` ≤4,000 条；超过 10 个版本丢弃最旧版本。
- **重新转写**：把已保存 WAV 复制到缓存并交给页面按当前语言/模型设置重新识别，结果作为新版本追加；失败/超时（180 秒）/静音不改旧版本；当前页面结果会被替换；录音进行中禁止重新转写。
- **录音库播放**：`MediaPlayer` 播放应用保存的 16 kHz 单声道 PCM WAV，显示进度与逐句时间轴；点击句子跳转、播放中高亮并自动滚动当前句；旧录音无时间轴也可播放。
- **字幕**：`SubtitleFormatter` 生成 `mm:ss`/`h:mm:ss`、SRT/VTT 与带时间轴文本；单片段导出到公共“下载/TinyASR/”，不申请存储权限（Android 10+ 经 MediaStore；Android 8–9 回退到应用专属外部目录）。`SubtitleFormatter.mergeWithOffsets(paras, 500)` 提供多片段合并（按片段顺序累加、段间固定 500 ms，不做静音对齐）；批量 ZIP 含 `part-NN.srt/.vtt` 与说明。字幕文件通过 `RecordingProvider` 的 `/subtitles/<name>` 路径分享，文件写在 `cacheDir/subtitles/`（临时缓存，系统可清理）。单文件 SRT/VTT 仅导出当前片段；带时间轴文本包含全部片段。
- **识别上下文**：`AppSettings` 保存标题/说明/相关文本/强度；上限分别为 2,000/10,000/10,000 字符，强度范围 0.5–3.0（默认 1.5，非法值拒绝），输入与读取双重 trim/限制；仅保存在本机 SharedPreferences，不写入录音 `.json`，不上传。

## 6. 安全与隐私实现

- `AndroidManifest.xml`：`allowBackup=false`、`usesCleartextTraffic=false`；仅 7 项权限；`RecordingProvider` 为 `exported=false`、`grantUriPermissions=true` 且仅暴露白名单路径。
- **WebView 加固**：本地页面带 CSP（Meta + 响应头）；WebAssetServer 拦截非本地/非模型主机的页面请求并记录，外部链接仅用系统浏览器打开；`allowFileAccess=false`、file URL 跨域/保存表单/定位/数据库关闭、开启 Safe Browsing；release 不启用 WebView 调试；JS 桥仅保留必要方法并校验受信页面；复制文本在 Android 13+ 标记为敏感剪贴板内容。
- **模型与网络**：仅从固定 revision 的官方模型源下载；下载与缓存均校验 SHA-256；外部模型请求只允许清单内文件；不自动上传任何数据。
- **本地数据**：音频、转写与时间轴只存于应用私有目录（除非用户主动导出/分享）；诊断日志异步落盘、显示时清理控制字符，保存前说明包含/不包含内容；识别上下文字段只通过 JS 桥在本机传给 WASM 引擎；界面语言偏好 `ui_language` 仅保存在本机 `settings`，不参与网络请求。
- **构建安全**：签名密钥与口令不进入仓库或文档，仅通过环境变量/参数提供；APK 发布校验验证签名与证书指纹、精确权限集、provider 与包内文档一致性。

## 7. 构建、测试与发布门禁

**环境要求**：JDK 17+（`javac`/`jar`）、Android SDK `platforms;android-35` 与 `build-tools;35.0.0`（`ANDROID_HOME` 或脚本 `-Sdk`）、Python 3、Node.js（可选，用于 `node --check`）、Windows PowerShell 5.1（构建/CI 脚本）；主机 E2E 需要 Chrome、Playwright 与模型目录；Windows 上 E2E 可用 SAPI 合成测试音频。无 Gradle。

**构建** `build-apk.ps1`（默认版本 1.6.2 / versionCode 15，可用 `-VersionName`、`-VersionCode` 覆盖）：

1. 将根目录 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`CHANGES.md`、`PRIVACY.md`、`CHANGELOG.md` 同步到 `assets/licenses/`（`tinyasr-LICENSE.txt` 为 GPL 文本）；
2. `aapt2` 编译/链接资源与 Manifest → `javac --release 11` → `d8 --min-api 26` 生成 `classes.dex` → 写入未签名 APK，`zipalign` 对齐，`apksigner` 签名（v1+v2+v3，校验 v2/v3）并输出 SHA-256；
3. 签名参数来自 `TINYASR_KS_PATH`、`TINYASR_KS_PASS`、`TINYASR_KEY_ALIAS` 环境变量或 `-KsPath/-KsPass/-KeyAlias`；缺少则报错退出；
4. `package_apk.py` 写入 `classes.dex` 时固定 ZIP 条目时间为 1980-01-01，配合确定性 RSA/SHA-384 签名实现同机同工具链可复现。

**CI 门禁** `tools/ci.ps1`（`-CheckRepro` 追加第二次构建逐阶段比较；支持 `-SkipE2e`、`-SkipBuild`、`-SkipApkCheck`、`-SkipPatchTest`、`-ModelsDir`、`-VersionName`、`-VersionCode`）：

1. 页面补丁契约 `tools/test_web_patch.py`：确定性重生成、页面一致、50 必需 + 10 禁止标记、英文 18 标记、6 个脚本块语法检查；
2. `tools/run-java-tests.ps1`：**166 项 JVM 断言**（`PcmResamplerTest` 9、`ResumePlannerTest` 23、`QuotaPlannerTest` 8、`RecordingNamingTest` 30、`SubtitleTest` 40、`DiagnosticPackTest` 23、`UiTextTest` 33）+ `check_manifest.py`；
3. 主机 E2E `tools/e2e_web_test.py`：中英文真实 WASM 转写、时间轴/自动滚动/`last-transcription`/`error`/识别上下文三路径与清空、v1.6.2 诊断快照与模拟引擎错误后的恢复重转写；
4. APK 构建；`-CheckRepro` 时比较两次构建的 `app-unsigned.apk`、`app-with-dex.apk`、`app-aligned.apk`、`classes.dex` 与最终 APK 是否 identical；
5. `tools/check_apk.py`：包名/versionName/versionCode、精确 7 项权限、必需类（含 `DownloadService`、`UiText`、`UiLocale`、`DiagnosticPack`）、`RecordingProvider`（名称/authority/exported/grantUriPermissions）、`apksigner` v2+v3 与证书指纹、`zipalign -c -p 4`、无模型文件（按扩展名检查）、必需资产（含中文页与 `index_en.html`）、包内页面/英文页/模型清单/5 份文档与仓库逐字节一致、英文页无 CJK、包内 CHANGELOG 当前版本行匹配。

v1.6.2 最终结果：`CI_OK`、`PATCH_TEST_OK`、`JAVA_TESTS_OK`、`E2E_OK`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`；最终 APK **961,012 字节 / `bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861`**（33 条目）。注意：发布门禁通过不包含真机验证；新增功能若无对应自动化断言，需在 `TEST-REPORT.md` 记录手工/模拟器实测及未验证项。

**发布与归档**：提升版本号（`build-apk.ps1` 默认值与文档）→ 更新 `CHANGELOG.md`、`CHANGES.md`、`PRIVACY.md`（如涉及权限/数据变更）→ 运行 `ci.ps1 -CheckRepro` → 将旧 APK/`.idsig` 移入 `dist/old/`（该目录不入库）→ 提交当前 APK 并更新 `README.md`、`TEST-REPORT.md`、`DEVICE-VALIDATION.md`、`OPTIMIZATION-PLAN.md`。**最终 CI 之后不要修改会打进 APK 的文档**（`CHANGELOG`/`PRIVACY`/`CHANGES` 及其 `assets/licenses` 副本），否则需重新构建并复验。

## 8. 已知限制与验证边界

- **真机验证尚未执行**：开发环境无实体设备；现有证据来自 Android 15（API 35）ATD 模拟器（WebView 124、主机静音模式 `-no-audio`、USB 调试 root）、桌面 Chrome E2E 与 JVM 单测。57 项真机清单（包括 v1.6.0 新增 8 项 D-D1～D-D8、v1.6.1 新增 5 项 D-I1～D-I5 与 v1.6.2 新增 5 项 D-E1～D-E5）全部待验证，见 [DEVICE-VALIDATION.md](../DEVICE-VALIDATION.md)。
- **v1.6.0 下载/首启边界**：通知栏暂停/继续/取消为全部活动下载的聚合操作；通知动作在模拟器上通过 `am startservice` 发送与通知 PendingIntent 相同的 service action 验证，**未实际点按通知栏按钮**；`POST_NOTIFICATIONS` 拒绝/重新授权流程、通知“取消下载”动作、应用切后台/锁屏后的持续下载未在模拟器上完整覆盖；真实磁盘不足（HTTP 507 分支）未在设备上制造；暂停期间断网/超时后继续可能失败；应用被强停/进程被杀会中断下载；前台服务受后台启动限制；Android 15 `dataSync` 前台服务有累计 6 小时/24 小时限制；失败页“重试”重新加载页面，会丢失当前页面未保存的转写结果；失败页“网络设置”按钮、引导“跳过/查看功能清单”单独分支在模拟器上未单独走查；通知权限被拒时下载不显示通知但应用内面板可用为代码路径。
- **模拟器镜像限制**：`aosp_atd` 镜像无 DocumentsUI 文件选择器、无系统状态栏/SystemUI、无声音输出，且 `-no-audio` 下采集为静音（峰值约 7）。因此文件选择器交互、实际听感、外放/蓝牙/耳机路由、真实语音识别、通知栏界面截图与第三方分享接收未在设备侧验证；文件转写（包括分享导入）由设备侧真实 TTS WAV 与桌面 Chrome E2E 覆盖。
- **v1.6.1 界面语言边界**：仅简体中文与 English 两种界面；其他系统语言回退 English。手动选择后优先于系统语言；切换确认会重载 Activity 与页面，未保存的页面转写会丢失；录音中、重新转写中或存在活动下载时禁止切换。English 模式下的完整 `PRIVACY.md`、`CHANGELOG.md`、`CHANGES.md` 与许可通知正文仍为中文/上游原文；模拟器已验证英文界面主流程、文件转写、首启失败页与重试、主要对话框、手动切换与“跟随系统”，但真实设备的系统语言/区域、输入法/系统组件语言混用、ROM 定制与英文界面全流程仍待验证。
- **长录音 WASM 崩溃（v1.6.2 已修补，待真机复验）**：此前真机长中文录音出现 `RuntimeError: unreachable`，堆栈指向 `tinyasr::model::Layer::forward` → `tinyasr::pool::zeros` → `alloc::raw_vec::capacity_overflow`。根因与上游 issue #72 一致（慢设备未提交区随 `gap` 无界增长，内存与解码耗时持续上升，最终在编码器临时缓冲容量溢出）；v1.6.2 在 `session.rs` 应用 `overdue` 上限重编 WASM，并在页面侧实现出错停录、释放麦克风、保留文字、Worker 重建与原生一键诊断包。模拟器/主机 E2E 验证了重建后的引擎功能与页面恢复流程，但本环境无真实麦克风，**真实长中文录音稳定性与极慢设备行为仍待 D-E1 真机验证**；若极慢设备仍发生内存不足，可能中止并仍触发恢复流程。
- **诊断包与恢复边界**：诊断快照仅含状态/计数/错误堆栈，不含转写正文或音频；`report.txt` 含设备标识（厂商/型号/系统属性/WebView/UA）与日志中的文件名等，分享前请确认。模拟器通过调试构建的 `__tinyasrSimulateEngineError` 验证了中英文错误弹窗、恢复、诊断 ZIP 下载与内容；实体机真实引擎崩溃的自动保存、原生 AudioRecord 释放与「识别中」文字合并仍待 D-E2/D-E5，Android 8–9 诊断包回退待 D-E3。
- **识别上下文**：仅验证保存/读取、三路径调用真实 WASM `set_context`、清空后默认与无崩溃；对专名、同音词的准确率增益尚未量化，需按 `DEVICE-VALIDATION.md` D-C3 用 5–10 个专名样本人工对比；模拟器对话框用 ASCII 字段验证，中文标题仅在 Chrome E2E 中经页面 hook 验证。上下文修改对下一次识别生效，不改变正在进行的会话；空内容不启用偏置；不写入录音 `.json` 或导出文件。
- **可复现构建**：只在同一台 Windows 机器、同一 JDK / Android SDK / Python 环境且使用同一 RSA/SHA-384 签名密钥时验证两次构建一致；换机器、工具版本或使用 ECDSA/DSA 等随机化签名后可能不同，需重新验证并记录哈希。
- **系统兼容**：系统 WebView 过旧（< Chromium 91）不支持 WASM SIMD / `DecompressionStream`，页面启动失败；鸿蒙/卓易通从未在实体机验证，原生 `AudioRecord` 回退已在模拟器复现 `NotReadableError: Could not start audio source` 后验证静音重开与释放；Android 8–9 公共目录不可写时的导出回退路径未在设备验证（测试机为 Android 15，API 29+ 经 MediaStore 导出已验证）。
- **导出/分享/播放**：录音库保存与播放验证了文件校验、时长、进度推进、跳句、暂停/续播与完成，但无声音输出，实际听感与蓝牙/耳机路由待真机；`.txt` 与字幕文本在无第三方文本应用的 ATD 上由系统自动交给 Bluetooth；`.srt`/`.vtt` 文件分享只显示系统选择器（无接收应用）；WAV 分享面板已验证。
- **版本/数据上限**：单修订正文 200,000 字符、时间轴 4,000 条、每条录音最多 10 个版本、重新转写 180 秒超时；重新转写会替换页面结果；不含翻译；页面不保留多轮转写历史，需及时复制或保存；旧录音无时间轴数据时不提供字幕导出；批量 ZIP/合并 SRT 仅作用于页面时间轴；合并按固定 500 ms 间隔、不做静音对齐。
- **版本信息与模型源**：应用内版本更新为离线内置 `CHANGELOG.md`，未接入在线检查更新；模型仅从固定 revision 的 `hf-mirror.com` 与 `huggingface.co` 获取，若所在网络均不可达，需在 `WebAssetServer.MODEL_SOURCES` 增加可达官方镜像并重新发布；仍为单线程 WASM，v2.0 才评估原生 Rust 引擎或多线程 WASM。

## 9. 操作截图说明

`docs/screenshots/` 中的 11 张 PNG 均为 Android 15（API 35）`aosp_atd` 模拟器上以 `adb shell screencap -p` 直接抓取的 1080×1920 原始画面（`wm density 420`、浅色主题、未做界面合成/拼接）。其中 `01-home.png`–`06-failure.png` 采集自 v1.6.0 最终 APK（v1.6.1 中文界面与页面未变，仅菜单新增界面语言项，故继续有效）；`07-home-en.png`–`11-failure-en.png` 采集自 v1.6.1（924,148 字节；截图采集后最终版仅同步英文标点与文档，画面未变）：

| 文件 | 内容与生成方式 |
|---|---|
| `01-home.png` | 清空数据后联网启动，基础组件准备就绪的主界面 |
| `02-transcription.png` | 通过 `ACTION_SEND` 分享导入一段本机用 Windows SAPI（Microsoft Zira）合成的 17.3 秒英文 TTS WAV；应用自动检测 English（81%）、下载并校验 `en-ru-uk.tzf.gz`（33,400,935 字节）、完成文件转写（239 字 / 4 句，时间轴 00:00–00:16），结果区滚动到顶部 |
| `03-download-active.png` | 删除 `en-ru-uk.tzf.gz` 缓存后再次分享导入同一 WAV，触发真实下载；在下载管理器中截取“35% 11.2/31.9 MiB”、可“暂停/取消”的进度界面 |
| `04-download-paused.png` | 在上述下载中点击“暂停”，截取“已暂停 15.0/31.9 MiB”、可“继续/取消”的状态；随后恢复并完成下载与校验 |
| `05-onboarding.png` | `pm clear` 后联网启动，在首次引导第 1/3 步截取（准备模型、网络/存储提示与下载管理入口） |
| `06-failure.png` | 再次 `pm clear` 并关闭 Wi‑Fi/移动数据后启动，页面启动失败触发“首次准备未完成”原生对话框；先跳过覆盖其上的首启引导以露出失败页，再截取错误摘要、建议与“网络设置 / 离线说明 / 重试” |
| `07-home-en.png` | v1.6.1 最终 APK，系统 `en-US`、偏好默认“跟随系统”：启动后自动显示 English 主界面（Ready） |
| `08-transcription-en.png` | 最终 APK 在 English 界面下分享导入同一段 17.3 秒英文 TTS WAV；自动检测 English（81%），加载 `en-ru-uk.tzf.gz` 后完成英文转写（239 字 / 4 句，`Done (English): about 6.0× faster than real time…`），结果区滚动到顶部 |
| `09-language-en.png` | English 菜单 → Language：对话框列出“Follow system / Simplified Chinese / English”，默认选中 Follow system；用于展示手动切换入口 |
| `10-onboarding-en.png` | 最终 APK `pm clear` 后在 `en-US` 系统首次启动自动显示的 English 三步引导（1/3） |
| `11-failure-en.png` | 最终 APK 再次 `pm clear` 并断网启动：页面输出 `Startup failed: …`，自动弹出英文“First-time setup incomplete”失败页（先跳过英文首启引导以露出）；按钮已缩短为 NETWORK / OFFLINE / RETRY，单行完整显示；恢复网络后点 RETRY 成功下载三项基础组件到“Ready” |

补充说明：

- 截图仅使用应用自身的 UI 与本地合成/公开测试内容（TTS 英文示例、公开模型），不含个人数据或真实录音。v1.6.1 英文截图同时验证了系统语言自动检测（en-US）、手动切换（模拟器另验证 zh↔en）、英文失败页与重试。
- `aosp_atd` 镜像默认关闭 HWUI 绘制，直接 `screencap` 可能得到全黑 PNG；在 root 模拟器上执行 `adb shell setprop debug.hwui.drawing_enabled 1` 并重启应用后即可正常截图。本机截图为浅色主题（`cmd uimode night no`），分辨率为 1080×1920（`wm size 1080x1920`、`wm density 420`）。中文/English 切换可在模拟器用 `setprop persist.sys.locale zh-CN`/`en-US` 并重启验证（清空数据或“跟随系统”时）；或通过菜单手动覆盖。
- 该 ATD 镜像不含系统状态栏/通知栏，故截图不展示通知栏下载进度；通知栏行为（通知 ID 43、`tinyasr_downloads` 渠道、ONGOING/FOREGROUND_SERVICE 标志、暂停/继续动作与自动清除）由 `dumpsys notification`、`dumpsys activity services` 与日志在 `TEST-REPORT.md` 中记录。
- 截图更新流程：启动同一 AVD 并安装当前 APK → 按上表流程操作（English 截图使用系统 `en-US` 或菜单手动选择 English）→ `adb exec-out screencap -p > docs/screenshots/<name>.png` → 检查画面无剪贴板/通知/个人数据 → 更新本节与 README 说明。若未来版本改动界面，请重新截取对应图片并保持 README 描述与实际画面一致。
