# 对上游 Web 页面的修改说明（CHANGES）

依据 GNU GPL v3 §5(a)，本文件记录本应用对上游受 GPL 许可文件的修改。

- 修改者：TinyASR Android 项目（非官方 Android 封装）
- 修改日期：2026-12-28 ～ 2026-12-29
- 原始文件：`tinyasr/web/index.html`，来自 https://github.com/dkaraush/tinyasr 提交 `39021c5`（main 分支）
- 原始文件位置：上游仓库 `web/index.html`；本应用修改产物位于 `app/src/main/assets/web/index.html`（简体中文）与 `app/src/main/assets/web/index_en.html`（English）
- 可复现的修改脚本：`tools/prepare_web_assets.py` 对上游 `web/index.html` 逐项应用补丁、注入附加脚本/CSS 并写出中文产物；再由 `tools/web_i18n_en.json` 的 96 条有序替换把中文产物转换为英文产物（英文页不新增网络/算法逻辑）
- 原始文件本身在本仓库/分发包中未直接附带；请从上游仓库按上述提交获取原始版本以便对比。

## 修改内容

1. **标题与界面中文化**：页面 `lang=zh-CN`、标题、按钮（开始录音/停止/选择音频或视频/清空/选择语言等）、提示、动态状态、错误与无声音提示改为简体中文；模型下拉框与模型名显示改为中文名称映射；保留官方语言名称与功能逻辑。
2. **移动端样式**：增加小屏内边距/触控高度/转写区文本选择样式；强制浅色主题以与原生界面一致；隐藏网页内重复的 h1 与副标题（由原生界面显示标题/副标题）。
3. **内容安全策略（CSP）**：新增 `<meta http-equiv="Content-Security-Policy">`，只允许本页资源、内联脚本/样式、blob: worker/音频与 wasm 执行。
4. **隐藏“保存音频”按钮**：WebView 不支持页面原有的 blob `<a download>` 保存方式，故以 `display:none` 保持隐藏，避免无效按钮。
5. **移除 Service Worker 分支**：不再注册上游 `sw.js`（本封装固定使用单线程 WASM，不启用跨源隔离/多线程）。
6. **复制/粘贴辅助**：注入 `window.__tinyasrGetPlainText()` 与 `window.__tinyasrGetTextEncoded()`，按上游 `spans()` 的相同规则拼接最终转写/未完成转写文本，供原生“复制转写/编辑粘贴”使用。
7. **诊断转发**：注入 `window.__tinyasrLog`、全局 `error`/`unhandledrejection` 监听器，以及 `#status`、`#dl`、`#lid` 的 MutationObserver；把页面状态与错误转发到原生诊断日志（下载进度数字折叠，避免刷屏）。原页面未捕获的异常不会阻止页面继续运行。
8. **麦克风回退包装**：重写全局 `openMic` / `closeMic`：
   - 依次尝试 WebView `getUserMedia(raw 约束)` → `getUserMedia(默认处理)`，失败时停止已取得但未使用的音轨；
   - 两者均失败或不可用时，调用原生桥 `tinyasrAndroid.startNativeMic()`，由 `window.__tinyasrOnNativeMicChunk(base64 float32)` 接收原生 AudioRecord PCM 并送入原有 `onChunk` 处理链路；
   - 返回与页面静音重开逻辑兼容的伪 stream/ctx；`closeMic` 识别 native 标记并调用 `stopNativeMic()`；
   - 新增 `setRecordingActive(true/false)` 通知原生层保持屏幕常亮/状态；新增 `__tinyasrNativeStopRecording(msg)` 供原生在应用切后台/锁屏时停止录音并复位页面 UI。
9. **录音 WAV 导出给原生录音库（v1.4.0）**：注入 `window.__tinyasrRecordingMeta()`（返回当前录音的样本数、秒数、语种）、`window.__tinyasrStartWavPrep()`（复用页面自身的 `wav(recAudio)` 生成当前录音的 WAV 并保存在内存）、`window.__tinyasrWavStatus()`（返回 `idle/empty/preparing/ready/unsupported/error` 与字节数）、`window.__tinyasrWavChunk(offset, length)`（按 512 KiB 分片返回 base64，供原生分批拉取）、`window.__tinyasrClearWav()`。在页面 `stopMic()` 中新增一次 `tinyasrAndroid.onRecordingStopped()` 调用，由原生根据“录音结束后自动保存”设置决定是否保存；点击网页“保存音频”仍保持隐藏，保存统一走原生录音库。
10. **转写时间轴显示与字幕 helper（v1.4.1）**：注入脚本覆盖页面 `renderFrozen()` 与 `show()`：把 `paras`/`openW`/`tail` 中的词（上游输出 `{text,start,end}`，单位秒）按句末标点（`.?!。！？…`）、≥0.9 s 停顿、14 s 或 120 字上限分段；每段渲染为一行，左侧为“开始 → 结束”时间按钮（`mm:ss`），右侧为可点击的词（保留上游 `.w.click`、`data-t`、`data-p` 与 `#player` 回放逻辑），播放时监听 `#player` 的 `timeupdate` 高亮当前句；未提交词渲染为“识别中”行。新增 `window.__tinyasrTimelineData()`、`__tinyasrGetTimelineEncoded()`（全部片段 JSON：`paragraphs[].segments[{startMs,endMs,text}]`）与 `__tinyasrRecordingTimelineEncoded()`（当前录音的最后一段），供原生“转写时间轴”菜单与录音库字幕使用；`__tinyasrGetPlainText()` / `__tinyasrGetTextEncoded()` 与词级点击回放逻辑保持不变。页面 `#resultInfo` 增加“时间轴 · 点击时间回放”提示，并新增时间轴样式（含深色模式变量）。原生新增 `SubtitleFormatter` 生成 SRT/VTT 与带时间轴文本；保存录音时把时间轴写入 `.json` 的 `segments`（仅本机）。
11. **播放时结果区自动滚动（v1.4.2）**：在 `#player` 的 `timeupdate` 处理中，若当前句（`.tl-seg.active`）不在 `#out` 的可视范围内（`getBoundingClientRect` 判断），则调整 `#out.scrollTop` 使当前句进入可见区（顶部留约 10 px）；视口尺寸变化或用户手动滚动后仍会跟随当前句。其余页面逻辑与 v1.4.1 相同（内置播放器、底部“时间轴”按钮与字幕文本分享均为原生代码，未再修改页面）。
12. **文件转写结果状态钩子（v1.5.0）**：在 `transcribeFile` 开始时把 `window.__tinyasrLastTranscription` 设为 `{state:"busy"}`，在 `onWorker` 的 `filedone` 分支写入 `{state:"done", lang, text, timeline}`（复用 `__tinyasrGetPlainText()` 与时间轴 helper），在 `m.type === "error"` 分支与 `transcribeFile` 的 `catch` 中写入 `{state:"error", error}`；helper 新增 `window.__tinyasrGetLastTranscriptionEncoded()` 返回 `encodeURIComponent(JSON.stringify(...))`，并在 `__tinyasrImportSharedFile` 的失败回调中把状态置为 `error`。其余页面逻辑与 v1.4.2 相同。
13. **识别上下文（热词/术语）偏置（v1.5.1）**：注入 `window.__tinyasrGetContext()`（优先返回 `window.__tinyasrSetContext()` 设置的测试用覆盖值，否则通过原生桥 `tinyasrAndroid.getRecognitionContext()` 读取本机设置）并在 `worker.postMessage` 的 `start` / `replay` / `file` 三条消息附带 `context`；`worker-src` 增加 `contextPtr` / `applyContext`，在 `newSession()`（`start` 与 `replay`）及 `tinyasr_file_new()`（`file`）之后调用 `tinyasr_session_set_context` / `tinyasr_file_set_context`（UTF-8 临时 C 字符串，空字段传 NULL，score=0 使用引擎默认，`finally` 释放），并回传 `{type:"context", kind, titleChars, descriptionChars, captionChars, score}`；页面 `onWorker` 处理该消息并记录 `window.__tinyasrLastContext` 与诊断日志（只记字符数/强度，不记正文）。WASM 二进制与识别算法未改。
14. **下载错误提示与错误响应体（v1.6.0）**：重写 `fetchModelFile` 的错误分支：先读取 `.gz` 响应的可读错误体；若 `.gz` 请求不是 404 则直接抛出（不再回退请求未打包的明文 `.onnx/.tzf` 文件），仅 404 时再回退并同样读取错误体；`getModel` 的下载失败提示对含“存储/空间/storage/Wi‑Fi/wifi/取消/cancel/无网络/no network”的错误不再追加“请检查网络后重试”。其余页面逻辑与 v1.5.1 相同。
15. **界面语言与英文页面（v1.6.1）**：`prepare_web_assets.py` 从同一上游页面生成 `index_en.html`：把 `lang` 改为 `en`，标题/按钮/提示/状态/错误/模型显示名等全部界面文案转换为英文（`tools/web_i18n_en.json`）；功能补丁（CSP、麦克风回退、诊断转发、时间轴与字幕 helper、结果状态钩子、识别上下文、下载错误体读取、分享导入等）与中文页相同。新增原生界面语言检测与手动切换（`UiLocale`/`UiText`）及 `values-en` 字符串资源；`WebAssetServer` 按界面语言选择中/英文页面。未修改上游算法、WASM 二进制或模型。
16. **未修改内容（截至 v1.6.1）**：上游识别算法、模型文件与 `web/tinyasr*.wasm` 在 v1.6.1 前均保持上游提交 `39021c5` 的原始内容。**v1.6.2 起对 WASM 的长录音补丁见第 17 项。**
17. **WASM 长录音补丁与重编（v1.6.2）**：上游 `tinyasr/src/session.rs` 在 v1.6.2 应用一处补丁（`tools/patches/tinyasr-session-overdue.patch`）：在 `Session::frame()` 的实时重解码条件中加入 `overdue = pos - open0 >= CAP && pos - full_at >= CAP / 4`，当未提交区达到 20 秒且新增音频达到 5 秒时不再等待随上次解码耗时增长的 `gap`，强制重解码让 `commit` 切回。该修补对应上游 issue #72（慢设备未提交区、解码耗时与内存无界增长），不改变模型、API、输出格式或快速设备的解码路径。使用上游 `web/build.sh` 的单线程命令（`wasm32-unknown-unknown`，stable Rust 1.95，`-C target-feature=+simd128` 与 `+simd128,+relaxed-simd`）重编并替换：`tinyasr.wasm` 888,359 字节 / `695bb665c40e18a30579fcbe01fa753fda687ef22933d332fdd4cddfb3967df5`；`tinyasr-relaxed.wasm` 884,445 字节 / `bda9254db19b906ba47c950614d88dbb570094cb3e3a6da029bf3a999e2bfc67`（原 885,977 / 881,201 字节）。仅打包单线程构建；未改 `tinyasr-mt*`。
18. **引擎错误恢复与诊断快照（v1.6.2）**：`worker-src` 的 `catch` 随 `{type:"error"}` 附带 `diag`（WASM 内存字节数、是否存在活跃 session、已加载模型数）；`onWorker` 的 error 分支调用 `window.__tinyasrEngineError(m.text, m.diag)`；Android 注入脚本包装 `engineWorker`，为识别 Worker 增加 `error`/`messageerror` 监听（语言检测 Worker 错误仅记录并停用 LID），并接管 `worker.onmessage`。`__tinyasrEngineError` 停止录音（`recording=null`、`closeMic`、清计时/按钮/录音标记）、把未提交的 `openW`/`tail` 并入当前转写并结束“识别中”、创建回放 URL、通过 `tinyasrAndroid.onEngineError(message, wasRecording)` 通知原生弹窗；随后终止旧 Worker、`ready=false`、清空模型加载表，`__tinyasrRecoverEngine` 重新获取 WASM/VAD/tinypar 并创建 Worker，ready 后恢复按钮并提示。新增 `window.__tinyasrDiagnosticSnapshot()`、`__tinyasrGetDiagnosticEncoded()`（页面就绪/引擎/恢复次数/录音秒数与采样数/转写字数/时间轴段数/最近错误/Worker 内存字节数等，不含转写正文与音频）与 `__tinyasrSimulateEngineError()` 测试钩子。其余页面逻辑与 v1.6.1 相同。

## 本应用新增代码的许可

本应用新增的原生壳与工具代码（`app/src/main/java/com/tinyasr/mobile/*.java`、`tools/*.py`、`build-apk.ps1`）同样以 **GPL-3.0-or-later** 发布，以与上游 tinyasr 及衍生 Web 页面保持一致。完整许可证见 `LICENSE`（与上游 GPL-3.0 文本相同）及 `tinyasr-LICENSE.txt`。

## 对应源码获取

如需与 APK 精确对应的源码：请使用本项目目录（含生成后的 `app/src/main/assets/web/index.html`、`index_en.html`、`tools/prepare_web_assets.py`、`tools/web_i18n_en.json`、`tools/ui_i18n_en.json`、`app/src/main/assets/model-manifest.json`）或发布页附带的 `TinyASR-Android-<version>-source.zip`；上游对应源码为 https://github.com/dkaraush/tinyasr 提交 `39021c5`，并应用本仓库的 `tools/patches/tinyasr-session-overdue.patch` 以生成 APK 中的 WASM。重建命令见 `docs/DEVELOPMENT.md`。
