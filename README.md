# TinyASR 安卓版 v1.6.0（非官方 Android 客户端，GPL-3.0-or-later）

基于 [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) 官方 WebAssembly 引擎与网页演示封装的原生 Android 应用：**离线语音转文字**、**自动检测语言并按需下载模型（APK 不内置模型）**、**一键复制转写 / 编辑粘贴**、**其他应用分享音频直接转写**、**录音计时与电平**、**深色模式**、**模型缓存管理**、**诊断日志**、**原生录音回退（鸿蒙 / 卓易通）**、**录音文件管理（保存 WAV / 录音库 / 分享 / 导出 / 重命名 / 删除 / 自动保存）**、**转写时间轴与字幕（句级起止时间 / 点击回放 / SRT、VTT 导出与分享）**、**内置录音播放器（逐句时间轴跳转）**、**转写版本 / 重新转写已保存 WAV**、**批量字幕（全部片段 ZIP / 合并 SRT）与字幕文件分享**、**识别上下文（热词 / 术语偏置）**、**下载通知与暂停/继续、剩余空间检查**、**首启失败页与三步引导**，以及 **版本更新信息 / 开源许可 / 隐私政策** 查看。

> 非官方客户端，与 Telegram 及上游作者无隶属或背书关系。本应用与其分发的 TinyASR 引擎/模型均适用 **GPL-3.0-or-later**；第三方组件（Silero VAD、Whisper-tiny encoder、YODAS v3 等）通知见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 安装包（当前交付）

- **APK**：`dist/TinyASR-Android-1.6.0.apk`
- **版本**：1.6.0（versionCode 13）；与 1.1.x 使用同一签名证书，可直接覆盖安装并保留模型缓存、设置、已保存录音、时间轴、转写版本与已保存的识别上下文
- **大小 / SHA-256**：874,926 字节（0.83 MiB）/ `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480`（同一源码两次构建字节一致）
- **包名**：`com.tinyasr.mobile`
- **签名证书 SHA-256**：`b2f7280033e7a71af466f9129d1d3188e5d1d2434ffaf0508fcaec12994f65c7`（本地自签，v2+v3 验证通过）
- **系统要求**：Android 8.0+（minSdk 26，targetSdk 35）；系统 WebView 需支持 WebAssembly SIMD 与 `DecompressionStream`（Chromium/WebView 91+，建议 110+）
- **权限**：`INTERNET`、`ACCESS_NETWORK_STATE`、`RECORD_AUDIO`；可选后台录音模式另需 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`（默认“停止录音”时不会使用）；v1.6.0 新增 `FOREGROUND_SERVICE_DATA_SYNC`（仅模型/组件下载期间运行 dataSync 前台服务并显示进度通知）。`allowBackup=false`、`usesCleartextTraffic=false`，无存储权限

## v1.6.0 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **下载通知（前台服务）**：模型/组件下载时启动 `DownloadService`（`dataSync` 前台服务），通知栏显示进度（单文件文件名 + MiB/百分比；多文件聚合），提供 **暂停 / 继续 / 取消下载** 动作；点击通知返回应用。完成后通知与服务自动移除。
- **下载暂停 / 继续**：下载管理器每个活动任务新增“暂停 / 继续”按钮；暂停保留上游连接与 `.part`、进度冻结，继续后同一连接恢复；取消/断线仍可依靠 `.part` 断点续传。应用切后台时不再暂停页面（WebView 保持读取 fetch 响应），下载由前台服务保持运行。
- **剩余空间前置检查**：开始网络下载前检查缓存分区可用空间，要求“文件大小 + 16 MiB”安全余量；不足时返回 HTTP 507 与中文可读提示，记录日志并弹提示；页面优先显示 `.gz` 请求的错误响应体，无网络/仅 Wi‑Fi/存储不足等错误不再误加“请检查网络后重试”。
- **首启失败页**：页面启动失败或模型下载失败时弹出原生“首次准备未完成 / 模型、组件准备失败”对话框，显示错误摘要与建议，并提供 **重试**（重新加载页面）、**网络设置**（系统无线设置）、**离线说明**（首次准备、下载与存储、离线使用与隐私）。
- **三步首启引导**：① 准备模型/网络/存储与下载管理；② 麦克风权限与 WebView/原生采集回退；③ 开始使用、分享导入、隐私与后台策略；支持“下一步 / 跳过 / 完成”，完成后可“查看功能清单”，只显示一次。
- **权限**：仅新增 `FOREGROUND_SERVICE_DATA_SYNC`（下载通知前台服务）。首次下载且尚未授予通知权限时会请求 `POST_NOTIFICATIONS`（Android 13+）；拒绝通知权限时下载仍可继续，只是不显示通知。
- **验证**：`test_web_patch.py` 必需标记 **40** + 9 禁止，页面 93,148 字节 / `7186829c…`；JVM **110 项断言**；E2E 原有断言全部通过；`tools/ci.ps1 -CheckRepro` 通过（两次构建一致，最终 APK **874,926 字节** / `9644ca76…`，32 条目、7 权限、v2+v3 签名、`APK_CHECK_OK`）。模拟器实测：下载 `en-ru-uk.tzf.gz`（33,400,935 字节）时通知栏显示 7%→94% 与“暂停/取消下载”，暂停后变“继续/取消下载”，继续后 100% 并自动移除通知与服务；应用内暂停/继续同样通过；清空数据断网启动出现“首次准备未完成”失败页，离线说明与三步引导（1/3→2/3→3/3→完成）正常；恢复 Wi‑Fi 后“重试”重新加载并下载基础组件到“准备就绪”。
- **真机 47 项**（新增下载通知/暂停/存储不足/首启失败页等 8 项）仍待实体设备：见 [DEVICE-VALIDATION.md](DEVICE-VALIDATION.md)。

## v1.5.1 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **识别上下文（热词 / 术语偏置）**：菜单新增“识别上下文（热词 / 术语）”，可填写 **关键词 / 人名 / 术语**（最高优先级）、**补充说明**、**相关文本** 与 **偏置强度 0.5–3.0**（默认 1.5）。仅保存在本机 SharedPreferences、只传给本机 WASM 引擎，**不上传**；空内容不启用偏置；保存后菜单显示“· 已设置”，支持“清空已保存”；非法强度会被拒绝且不关闭对话框。
- **三条引擎路径生效**：下一次**录音开始**（start）、自动检测切换语言后的**重放**（replay）、**文件转写 / 分享导入 / 重新转写**（file）时，页面把当前设置随消息发给识别 Worker；Worker 在创建会话/文件后立即调用 `tinyasr_session_set_context` / `tinyasr_file_set_context`（UTF-8 临时字符串，`finally` 释放；空值传 NULL、score=0 用引擎默认）。**不修改 WASM 二进制**。上下文修改对下一次识别生效，不改变正在进行的会话。
- **诊断日志**：页面读取设置时记录 `[ctx] page read recognition context; titleChars=…, descriptionChars=…, captionChars=…, score=…`；Worker 应用后记录 `[context] engine applied; kind=file|session, …`。**只记录字符数与强度，不记录上下文正文**。
- **上限**：关键词 2,000 字符、补充说明 10,000 字符、相关文本 10,000 字符（输入框与读取双重限制/trim）；强度越界回退默认 1.5；应用仅做本地表单校验与回退。
- **验证**：`test_web_patch.py` 必需标记 **39**（新增 `__tinyasrGetContext`/`__tinyasrSetContext`/`tinyasr_file_set_context`/`tinyasr_session_set_context`）；页面 92,748 字节 / `4e23fe22…`。Chrome E2E：设置标题 10 字 / 说明 8 字 / 相关文本 8 字 / score=2.0，中英文文件转写后断言 `kind=file`，直接向 Worker 发 `start` 与 `replay` 断言 `kind=session`（真实 WASM set_context 调用），清空后默认空上下文；原有时间轴/自动滚动/结果状态断言全部通过。JVM 断言仍为 **110 项**。`tools/ci.ps1 -CheckRepro` 通过（两次构建一致，最终 APK **866,734 字节** / `c9a93c7c…`）。
- **模拟器实测**（Android 15 ATD、`-no-audio`）：非法强度 `9.0` 被拒绝且对话框保留；保存标题 `TinyASR alpha beta`（18 字）/说明 `offline speech test`（19 字）/相关文本 `hello context`（13 字）/强度 `2.0` 后菜单显示“已设置”；强制停止并重启、覆盖安装后字段仍保留；分享导入真实英文 TTS WAV 时日志 `[ctx] page read recognition context; titleChars=18, descriptionChars=19, captionChars=13, score=2.0` 与 `[context] engine applied; kind=file, titleChars=18, descriptionChars=19, captionChars=13, score=2`；“清空已保存”后菜单不再显示“已设置”。识别准确率增益需人工专名样本对比，见已知限制。
- **真机 39 项**（新增识别上下文 4 项）仍待实体设备：见 [DEVICE-VALIDATION.md](DEVICE-VALIDATION.md)。

## v1.5.0 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **转写版本（录音元数据 schema 2）**：每条录音最多保留最近 **10** 个转写版本（`revisions` + `current`），顶层 `transcript`/`segments` 始终镜像当前版本。旧版 `.json`（无 `revisions`）自动视为 1 个“录音时转写”版本，首次重新转写/切换/清理时无损迁移；重命名只改 `name`，版本不丢失。
- **重新转写已保存 WAV**（录音库 → 重新转写（WAV））：确认后把 WAV 复制到缓存并交由内置页面按当前语言/模型设置在本机识别，结果作为新版本追加（保留旧版本与音频）。有不可取消进度框；静音/无文字、解码失败、超时（180 秒）或保存失败都会提示且不修改旧版本。**当前页面上的转写结果会被替换**。正在录音时禁止重新转写。
- **转写版本管理**（录音库 → 转写版本（N））：显示时间、来源（录音时转写 / 重新转写）、语种、字数与句数；点击非当前版本即可切换，录音库/字幕/文本分享随当前版本更新；“删除旧版本（保留当前）”仅保留当前版本。
- **批量字幕**（底部“时间轴”）：新增“导出全部片段字幕 ZIP”（每片段 `part-NN.srt` + `part-NN.vtt` + `README.txt`）与“导出合并字幕 SRT”（按片段顺序把后续片段平移到前段结束 + 500 ms，连续编号）。时间轴菜单现为 6 项。
- **字幕文件分享**（时间轴 / 录音库 → 分享字幕…）：可分享 SRT/VTT 文本或 `.srt`/`.vtt` 文件；文件写入缓存 `cache/subtitles/`，经只读 `RecordingProvider` 的新路径 `/subtitles/` 以 `EXTRA_STREAM` + 临时读取授权分享（MIME `application/x-subrip` / `text/vtt`）。**未新增权限**。
- **页面钩子**：文件转写开始/完成/出错时维护 `window.__tinyasrLastTranscription`，并暴露 `__tinyasrGetLastTranscriptionEncoded()`，供原生重新转写判断完成/失败（记录于 CHANGES.md）。
- **验证**：JVM **110 项断言**（`SubtitleTest` 40 项，新增合并偏移 9 项）；Chrome E2E 新增 `last-transcription` 完成状态与不可解码文件的 `error` 状态断言；`tools/ci.ps1 -CheckRepro` 通过（两次构建一致，APK **858,542 字节** / `e25e10b4…`）。Android 15 模拟器实测：预置真实 TTS 英文 WAV 重新转写成功（97 字 / 3 句，作为第 2 个版本追加）、旧/新版本切换、重命名保留版本、删除旧版本、静音录音失败不改旧数据、ZIP（`part-01.srt` / `part-01.vtt` / `README.txt`）与合并 SRT（3 条 cue）、字幕文件分享写入缓存并拉起系统选择器。真机 35 项仍待实体设备（[DEVICE-VALIDATION.md](DEVICE-VALIDATION.md)）。

## v1.4.3 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

**本版没有界面/功能改动（应用代码与 1.4.2 相同），重点是发布工程与可复现构建。**

- **一条命令的发布门禁**：`powershell -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1`（`-SkipE2e` / `-SkipBuild` / `-SkipApkCheck` / `-CheckRepro`）。本版以 `-CheckRepro` 运行通过：Web 补丁契约 `PATCH_TEST_OK`（页面 SHA-256 `80194fcf…`、89,092 字节）→ JVM **101 项断言** + `MANIFEST_CHECK_OK` → Chrome E2E `E2E_OK` → APK 构建 → **再次构建并逐阶段比较（全部 identical）** → `APK_CHECK_OK`。
- **Web 补丁契约测试** `tools/test_web_patch.py`：从上游页面在临时目录生成两次并验证字节级一致、与已提交的 `assets/web/index.html` 比对；检查 33 个必需标记（CSP/中文化/各 `__tinyasr*` helper/时间轴渲染与自动滚动/关键 DOM 与隐藏保存按钮）与 9 个禁止的上游英文残留；有 Node 时对 6 个脚本块执行 `node --check`。`prepare_web_assets.py` 新增 `--src/--out`。
- **APK 发布校验** `tools/check_apk.py`：包名/版本名/版本码、精确权限集合、`RecordingProvider`（authority/未导出/临时授权）、`apksigner` v2+v3 与证书指纹、`zipalign -c -p 4`、无模型文件、必需资产与 dex 类、包内页面/模型清单/5 份文档与仓库一致、包内 CHANGELOG 当前版本行。
- **可复现构建（N-01 修复）**：`tools/package_apk.py` 写入 `classes.dex` 时不再带入文件当前 mtime，改用固定 1980-01-01；当前签名为 RSA/SHA-384（PKCS#1 v1.5 确定性）。实测同一源码两次构建的 `app-unsigned.apk`、`app-with-dex.apk`、`app-aligned.apk`、`classes.dex` 与**最终签名 APK** 哈希全部一致（v1.4.3：`014cbe66…`）。
- **真机验证清单**：新增 `DEVICE-VALIDATION.md`（30 项：真实麦克风中/英文、真实语音自动保存 `.json` 含 `transcript`/`segments`、MediaPlayer 实际出声与路由、第三方分享接收、后台继续/通知、Android 8–9 回退、鸿蒙/卓易通等），当前环境无实体设备，状态均为“待验证”。

## v1.4.2 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **录音库内置播放器**（“录音文件 → 播放 / 时间轴”）：不再依赖第三方播放器，直接播放保存的 WAV；支持播放/暂停/重新播放、拖动进度、`当前时间 / 总时长`。有 `segments` 的录音显示逐句时间轴，**点击句子跳到该处播放**，播放中**高亮当前句**并自动滚动；旧版无时间轴录音也可正常播放并显示说明。
- **字幕文本分享**：时间轴菜单与录音库字幕菜单新增“分享 SRT 字幕文本 / 分享 VTT 字幕文本”（系统分享面板，纯文本，无需文件或权限）。
- **主界面底部新增“时间轴”按钮**：底部栏为 复制转写 / 编辑·粘贴 / 时间轴 / 模型缓存，一键打开“转写时间轴”菜单。
- **结果播放跟随**：转写结果播放时自动把当前句滚入结果区可见范围（手动滚动后仍跟随）。
- **验证**：模拟器内置播放 22,080 ms 与 26,304 ms 录音完整播放；点击第 2 句跳到 1,500 ms 并切换高亮（日志 `player active row=1`）；暂停/续播位置正确；字幕分享日志记录文件名/字节/句数；Chrome E2E 增加中英文“播放自动滚动当前句”断言并通过。
- **归档说明（v1.4.3 发布时）**：v1.4.2 原始交付 APK（`108ed6b4…`）在可复现性实验的等源重建中被覆盖且无法恢复；`dist/old/TinyASR-Android-1.4.2.apk` 为修复打包时间戳后由**同一 1.4.2 源码**重建的可复现版本（SHA-256 `a33a99b6…`），功能与 1.4.2 相同。请使用 v1.4.3。

## v1.4.1 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **转写结果改为时间轴显示**：按句/停顿分段，每句显示“开始 → 结束”时间（`mm:ss`，超过 1 小时显示 `h:mm:ss`）；点击时间或文字从该处回放，播放时高亮当前句；识别中的文字显示为独立“识别中”行；深色模式与窄屏已适配。全文纯文本复制、编辑/粘贴、字数统计不变。
- **“菜单 → 转写时间轴”**：复制带时间轴文本（`[mm:ss - mm:ss] 句子`，全部片段）；导出 **SRT / VTT 字幕**（当前片段，毫秒精度）到“下载/TinyASR/”，不新增存储权限。
- **录音库字幕**：保存录音时把该录音的时间轴（`segments`）一并写入 `.json`；列表显示“含转写/时间轴”；操作新增“导出字幕（SRT / VTT）”（可复制带时间轴文本或导出 `<显示名>.srt|.vtt`），重命名保留时间轴。旧版录音无时间轴数据时不显示该操作。
- **测试**：新增 `SubtitleTest`（31 项断言）；`tools/run-java-tests.ps1` 共 **101 项断言**（重采样 9 + 续传 23 + 淘汰 8 + 录音命名 30 + 字幕格式化 31）+ 模型清单检查；主机 Playwright E2E 增加时间轴断言（中英文分句、时间标签、点击跳转回放并高亮、识别中行、录音时间轴 helper）并通过。

## v1.4.0 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **保存录音为 WAV**（“菜单 → 录音文件 → 保存本次录音”）：复用页面已有 WAV 编码器，原生按 512 KiB 分片拉取并校验字节数，写入应用私有目录 `files/recordings/`（单声道 16 kHz、16-bit PCM，约 32 KB/秒）。文件名形如 `rec-20261229-112631-en-22s.wav`，同名 `.json` 记录显示名称、语种、时长与转写文本（若有）。**默认不自动保存**。
- **录音库**（“菜单 → 录音文件”）：列表显示名称、时长、大小、语种与“含转写”标记；支持**播放 / 分享录音（WAV）/ 分享转写文本（.txt）/ 导出到“音乐/TinyASR”/ 重命名 / 删除**；可只保留最近 10/50/200 条或删除全部。
- **自动保存与保留条数**（“菜单 → 录制与后台设置 → 录音文件设置”）：可开启“录音结束后自动保存”，并设置保留 10 / 50 / 100（默认）/ 300 条或不限制，超出时自动删除最旧录音。
- **分享与导出**：内置只读 `RecordingProvider`（`content://com.tinyasr.mobile.files/recordings/<文件>`，`exported=false`，拒绝路径穿越）仅向所选应用临时授权；Android 10+ 经 MediaStore 导出到公共 `音乐/TinyASR`，**不新增存储权限**（Android 8–9 公共目录不可写时回退到应用专属外部目录）。
- **测试**：新增 `RecordingNamingTest`（30 项断言）；`tools/run-java-tests.ps1` 共 **70 项断言**（重采样 9 + 续传 23 + 淘汰 8 + 录音命名 30）+ 模型清单一致性检查，全部通过。
- **修复**：“录音文件设置”改为可见可点的按钮列表（修复说明文字挤掉选项的问题）；删除日志记录实际释放字节数；分享意图补充 `ClipData` 以显示预览。

## v1.3.0 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **下载与缓存管理**（“菜单 → 下载与缓存”，底部“模型缓存”同一入口）：
  - 实时显示每个模型的下载进度（%/已下载/总量/来源）、失败原因；列表变化才刷新。
  - **取消下载**（保留 `.part` 供续传）与**断点续传**（`Range` + `If-Range`/ETag，源不支持或内容变化自动从头）。
  - **按项删除**缓存文件，显示释放空间。
  - **缓存上限**：60/150/300/600/1200 MiB 或不限制（默认 300）；超出按 LRU 淘汰语言包，**基础组件永不淘汰**，在途下载不淘汰。
  - **仅 Wi‑Fi 下载**开关（移动网络下暂停并在切回 Wi‑Fi 后继续）。
- **首启引导**：首次打开三步说明，可直接查看功能清单；只显示一次。
- **下载健壮性**：对 429/408/5xx 指数退避重试（每源最多 3 次）后再切换官方源。
- **自动化测试**：`tools/run-java-tests.ps1` 一条命令跑 40 项断言（重采样 9 + 续传决策 23 + 缓存淘汰 8）+ 模型清单一致性检查，均通过。

## v1.2.1 更新（详见 [CHANGELOG.md](CHANGELOG.md)，或应用内“菜单 → 功能与更新”）

- **新增：切后台录音策略可选**（应用内“菜单 → 录音设置”）：
  - **停止录音（默认）**：切后台/锁屏立即停止采集并释放麦克风，已转写文字保留，返回后点“开始录音”可继续追加。
  - **继续录音（前台服务）**：切后台后继续录音与转写，状态栏常驻通知（含“停止录音”动作）；Android 14+ 使用 `microphone` 类型前台服务。
  - 两种模式都会因**音频焦点被抢占**（来电/闹钟/其他播放）、**耳机拔出**、**手动停止**而立即终止录音并释放麦克风。
- **新增：应用内“功能与更新”**：顶部按钮改为 **“菜单”**，集中“功能与更新 / 诊断日志 / 录音设置 / 模型缓存 / 开源许可与声明 / 隐私政策”。其中“功能与更新”可离线查看：
  - **版本更新信息**：应用内 `CHANGELOG.md`（当前版本 + 全部历史版本）；
  - **功能清单**：语音转写 / 结果使用 / 体验与隐私 / 模型与诊断四组能力；
  - **后台录音说明**：解释两种策略差异、自动停止条件、为何后台录音依赖前台服务，并显示当前设置。
- 策略持久化（SharedPreferences），切换时写诊断日志；菜单标题显示当前版本。

## v1.2.0 更新（详见 [CHANGELOG.md](CHANGELOG.md) 或应用内“菜单 → 功能与更新 → 版本更新信息”）

- **新增：从其他应用分享音频/视频直接转写**：在文件管理器/微信等应用里选择“分享 → TinyASR 语音转写”，自动复制文件并开始识别（支持 `EXTRA_STREAM`、`clipData`、`data` 三种 URI 来源；单文件 ≤300 MiB）。读取被拒时提示改用“选择音频/视频…”。
- **新增：录音状态条**：录音中显示红色脉冲点、`录音中 mm:ss` 计时与实时输入电平；未录音时显示“未录音”。
- **新增：结果字数**：转写结果上方显示“转写结果 / N 字”，随转写实时更新（与复制内容长度一致）。
- **新增：深色模式**：`values-night` 主题 + 页面跟随系统深色；切换系统主题时界面与页面同步，状态栏图标自动反色。
- **新增：音频焦点与耳机拔出保护**：录音前申请独占瞬时焦点，被来电/闹钟/其他应用打断即停止录音；耳机拔出（`ACTION_AUDIO_BECOMING_NOISY`）也会停止并提示。
- **新增：麦克风权限引导**：拒绝后弹窗说明用途，提供“重新授权 / 去设置 / 取消”；已永久拒绝时直达系统设置页；并抑制页面重试导致的重复系统权限框。
- **新增：保存日志前隐私确认**：明确列出日志包含（设备、系统属性、WebView、错误）与不包含（转写正文、音频）的内容。
- **改进：页面布局**：录音按钮独占整行（≥56dp、圆角、阴影），语言选择独占整行，“选择音频/视频”“清空”并排；小屏不再拥挤换行。
- **改进：关于页状态行**：显示麦克风权限、当前主题（深/浅）与模型缓存占用。
- **改进：文件选择器兜底**：无 DocumentsUI 时退回 `ACTION_GET_CONTENT`，仍不可用则提示改用分享导入。
- **新增版本更新信息功能**：应用内“菜单 → 功能与更新 → 版本更新信息”显示当前版本号（读取自安装包）与各版本更新日志；关于页同时展示上游版本、许可、源码说明与隐私摘要。
- **版权/隐私合规**：应用内“关于 / 开源许可与声明”可查看 GPL-3.0 许可证、第三方组件通知、对上游 Web 页面的修改说明（CHANGES）、隐私政策；README 改为非官方声明；仓库不再保存签名密钥/口令；移除 Microsoft TTS 测试音频（E2E 改为运行时合成）。
- **下载完整性与缓存**：固定 Hugging Face revision `fd84d0d9d53869464859e521b7e783ddae89f056`；下载及缓存按内置 `model-manifest.json` 校验字节数 + SHA-256，校验通过才原子落盘并写 `.verified` 标记；旧缓存首次使用也会校验；同一文件并发请求单飞等待；支持取消；清理缓存会先取消并等待在途下载；启动时清理残留 `.part`；`clearCache` 不再被在途下载回填。
- **录音生命周期**：应用切后台/锁屏（`onPause`/`onStop`）自动停止录音并释放 `AudioRecord`，页面复位；录音期间保持屏幕常亮；原生采集改为非阻塞读取并在采集线程退出后才释放 `AudioRecord`，消除释放竞态。
- **诊断日志**：改为单写线程 + 有界队列异步落盘；页面日志限频（20 行/秒）；查看/复制/保存改后台线程（保存时提示“正在保存日志…”）；崩溃堆栈同步落盘；显示时清理控制字符；仍支持查看、复制、保存到 `下载/TinyASR/tinyasr-log-时间.txt`、清空。
- **WebView 加固**：CSP（`Content-Security-Policy`，Meta + 响应头）；拦截并记录任何非本地主机的页面请求（外部链接仅通过系统浏览器打开）；显式关闭 file URL 跨域/保存表单/定位/数据库，开启 Safe Browsing；JS 桥仅保留 `log/startNativeMic/stopNativeMic/setRecordingActive`，并校验受信页面；移除未使用桥方法；复制文本在 Android 13+ 标记为敏感剪贴板内容。
- **界面小改**：隐藏网页中与原生顶栏重复的标题/副标题；模型下拉框与下载/加载状态使用中文模型名（38 个映射）；右上角“诊断”按钮 48dp 高；副标题标注“非官方客户端”。
- **工程**：版本号仅读自 `PackageManager`；构建脚本版本当时默认 1.2.1 / 5（v1.6.0 现为 1.6.0 / 13），签名参数仅从 `TINYASR_KS_PATH` / `TINYASR_KS_PASS` / `TINYASR_KEY_ALIAS` 环境变量或显式参数读取，**不再自动生成或保存密钥**；构建时自动同步许可/隐私/更新日志文档到 assets；`OPTIMIZATION-PLAN.md` 作为**实施台账**记录逐条问题的状态（v1.2.1 时统计 52 条：24 已完成 / 23 部分完成 / 5 待办；v1.6.0 当前为 28 已完成 / 21 部分完成 / 3 待办）与剩余路线（下载管理器、首启引导、测试与 CI、历史/导出、v2.0 原生引擎）。

## 功能清单

| 功能 | 说明 |
|---|---|
| 实时录音转写 | “● 开始录音”→ 授权麦克风 → 说话 → “■ 停止”；官方 WASM 引擎流式出字并在停止后用完整上下文二次解码 |
| 自动检测语言 | 默认“自动检测语言（推荐）”：tinylid 在说话中识别语种并自动下载/切换语言包 |
| 手动选择语言/模型 | 中文下拉框列出 37 个可选语言包（对应 38 个模型文件，`en-fa` 含在页面逻辑中），按需下载 |
| 转写音频/视频 | “选择音频/视频…”调用系统文件选择器，在 WebView 内解码并转写 |
| 分享导入 | 其他应用“分享”音频/视频到本应用 → 自动导入并开始转写（v1.2.0） |
| 识别上下文 / 热词偏置 | 菜单 →“识别上下文（热词 / 术语）”：关键词/人名/术语、补充说明、相关文本与偏置强度 0.5–3.0（默认 1.5）；仅本机保存与使用、不上传；对下一次录音、语言切换重放、文件转写/重新转写生效（v1.5.1） |
| 录音状态 | 录音计时、输入电平条、静音提示（v1.2.0） |
| 深色模式 | 跟随系统深/浅色，界面与页面同步（v1.2.0） |
| 后台录音策略 | 切后台时“停止录音”（默认）或“继续录音（前台服务 + 通知）”（v1.2.1） |
| 功能与更新查询 | 菜单内查看版本更新信息、功能清单、后台录音说明（v1.2.1） |
| 下载管理 | 进度/取消/暂停/继续/断点续传/按项删除/缓存上限/仅 Wi‑Fi；系统通知栏进度与暂停/继续/取消；下载前剩余空间检查（v1.3.0 / v1.6.0） |
| 首启引导 | 首次打开三步引导（准备模型/麦克风/开始使用，v1.3.0→v1.6.0 分步改进）；首启或模型下载失败时原生失败页（重试 / 网络设置 / 离线说明，v1.6.0） |
| 录音文件保存 | 录音保存为 WAV（16 kHz 单声道 16-bit）到应用私有目录；默认手动保存，可开启停止后自动保存（v1.4.0） |
| 录音库 | 内置播放器（逐句时间轴、点击跳句、高亮当前句）/ 重新转写（WAV）与转写版本（最多 10 个，切换 / 删除旧版）/ 分享 WAV 与 .txt / 导出到“音乐/TinyASR” / 重命名 / 删除 / 清理；可设保留条数（默认 100，超出自动删最旧）；可导出与分享字幕（v1.4.0–v1.5.0） |
| 转写版本 / 重新转写 | 对已保存 WAV 重新转写并追加为新版本（旧版本与音频保留，当前页面结果会被替换）；最多保留 10 个版本，可切换当前版本或删除旧版本；旧 `.json` 自动迁移（v1.5.0） |
| 转写时间轴 | 结果按句显示起止时间，点击时间/文字回放，播放中高亮当前句并自动滚动到可见区；“识别中”实时行；底部“时间轴”按钮（v1.4.1 / v1.4.2） |
| 字幕导出 / 分享 | 菜单或底部“时间轴”：复制带时间轴文本、导出当前片段 SRT / VTT 到“下载/TinyASR”、分享字幕（文本或 `.srt`/`.vtt` 文件）、导出全部片段字幕 ZIP、导出按片段顺序合并的 SRT（段间 500 ms）；录音库条目支持复制 / 导出 / 分享字幕（v1.4.1 / v1.4.2 / v1.5.0） |
| 内置录音播放 | 录音库“播放 / 时间轴”：MediaPlayer 播放 WAV、进度条、逐句时间轴点击跳转与高亮、旧录音兼容（v1.4.2） |
| 发布门禁 / 可复现构建 | `tools/ci.ps1` 一条命令跑补丁契约（40 必需 + 9 禁止标记）、110 项断言、E2E、构建与 APK 校验；`-CheckRepro` 验证两次构建字节一致；`DEVICE-VALIDATION.md` 真机清单（47 项待执行）（v1.4.3–v1.6.0） |
| 复制转写 | 底部“复制转写”一键把全文（含段落）写入剪贴板，Android 13+ 标为敏感内容 |
| 编辑 / 粘贴 | “编辑 / 粘贴”弹窗中粘贴剪贴板、编辑后“复制全部”；转写区文字也可长按选择 |
| 模型缓存 | 底部“模型缓存”查看文件与占用；可“清除全部”（同时清理 `.verified`/`.part`） |
| 诊断日志 | 右上角“菜单 → 诊断日志”：查看/复制/保存/清空日志；含设备、系统属性、WebView 版本、权限、下载、麦克风回退、页面状态、JS 错误等；弹窗内另有“关于”入口 |
| 关于 / 版本更新 | 菜单 → 功能与更新：版本号、非官方声明、上游与许可、隐私摘要；“版本更新信息”查看 CHANGELOG；“开源许可与声明”查看 GPL、第三方通知、修改说明、隐私政策 |
| 原生录音回退 | WebView `getUserMedia` 失败时依次重试 raw / 默认参数，仍失败则用 `AudioRecord` 采集（首选 `MIC`、16 kHz），送入同一识别引擎 |
| 离线使用 | 组件与语言包缓存后断网可用；首次/新语种需联网 |

> 本应用只做语音转文字，不含机器翻译；不保存多轮转写历史（请及时复制）。转写结果按句带起止时间显示；字幕（SRT/VTT）仅在您点击导出时写入“下载/TinyASR”。录音默认只在内存中用于识别/回放；只有点击“保存本次录音”或开启“录音结束后自动保存”后，才以 WAV 写入应用私有目录 `files/recordings/`，同时把该录音的时间轴（`segments`）写入同名 `.json`。分享由只读 `RecordingProvider` 仅向所选应用临时授权；导出在 Android 10+ 经 MediaStore 写入公共目录（不新增存储权限）。

## 模型下载与缓存（APK 不内置任何模型）

- APK 仅含：Web 页面（约 88 KB，90,289 字节）、单线程 WASM 引擎 `tinyasr.wasm` / `tinyasr-relaxed.wasm`（未压缩约 1.8 MB，压缩后约 0.58 MB）、原生壳代码、图标、模型清单与许可文档；**没有任何 `.tzf/.gz/.onnx/.bin/.tpar` 模型文件**（32 个 APK 条目，已扫描验证）。
- 官方 41 个模型/组件白名单（`AllowedModels.java`，由上游树生成）：
  - 38 个语言包 `<pack>.tzf.gz`（28.72–37.89 MiB，全部下载共约 1.26 GiB；解压后 33.01–47.54 MiB）；
  - 3 个基础/可选组件：`silero_vad.onnx.gz`（1.85 MiB）、`tinypar.tpar.gz`（0.68 MiB）、`tinylid.bin.gz`（3.70 MiB）。
- **来源（固定 revision，不再使用 GitHub raw）**：
  1. `https://hf-mirror.com/TelegramMessenger/TinyASR/resolve/fd84d0d9d53869464859e521b7e783ddae89f056/models/<file>`
  2. 回退 `https://huggingface.co/TelegramMessenger/TinyASR/resolve/<同一 revision>/models/<file>`
- **完整性**：`assets/model-manifest.json` 保存 41 个文件的期望大小与 SHA-256（由 `tools/build_model_manifest.py` 从官方 HF 固定快照生成）。下载时同时写入 `.part` 并计算 SHA-256，大小或哈希不符即删除 `.part` 并尝试下一源；通过后原子改名并写 `<file>.verified`。已有缓存若大小不符或哈希不符会自动删除重下；旧版本缓存无 `.verified` 时首次使用会完整校验后补写。
- **并发/取消/清理**：同一文件同时请求只下载一次，其余等待后复用；清缓存会取消在途下载并最多等待 6 秒，期间新模型请求快速返回 503；清完后再请求会重新下载；启动时删除残留 `.part`。
- **触发时机**：启动时自动请求 3 个基础组件；点击录音/选择语言/自动检测到新语种时按需请求语言包；未使用语言不下载。
- **存入位置**：应用私有目录 `filesDir/models/`（含模型与 `.verified` 标记）；页面“模型缓存”可查看/清除；卸载自动清除。
- **内容/离线**：缓存后离线可用；未缓存且无网络/上游不可达时提示失败并写诊断日志（不会静默使用不可信文件）。

## 使用说明（鸿蒙 / 卓易通排查）

1. 安装 `dist/TinyASR-Android-1.6.0.apk`（可直接覆盖 1.1.x–1.5.1；旧缓存、设置、已保存录音、时间轴、转写版本与识别上下文保留，旧录音无时间轴数据）。
2. 首次联网打开：“正在加载基础组件…”→ 自动下载并校验 6.23 MiB 组件 → “准备就绪”。首次使用会显示 3 步引导；若网络不可用或下载失败，会弹出“首次准备未完成”失败页，可点“重试”“网络设置”或“离线说明”。模型下载期间可在通知栏查看进度并暂停/继续/取消（Android 13+ 首次下载会请求通知权限）。
3. 保持“自动检测语言（推荐）”或选择语言，点击“● 开始录音”，首次授权麦克风。
   - 普通设备走 WebView 采集；若 WebView 无法启动音频（如鸿蒙卓易通报 `Could not start audio source`），应用会自动尝试默认参数，仍失败则改用原生 `AudioRecord` 采集（日志会记录每次尝试与结果）。
4. 说话后点“■ 停止”，转写完成可“复制转写”或“编辑 / 粘贴”。结果按句显示起止时间：点击时间或文字可从该处回放，播放中高亮当前句；需要字幕时点底部“时间轴”（或“菜单 → 转写时间轴”）：复制带时间轴文本、导出 SRT/VTT 到“下载/TinyASR”或分享字幕文本。需要保留声音时，点“菜单 → 录音文件 → 保存本次录音”（或先在“录制与后台设置 → 录音文件设置”开启“录音结束后自动保存”）；在录音库中可**内置播放（逐句时间轴、点击跳句、高亮当前句）**、**重新转写（WAV）**与**转写版本管理（切换当前版本 / 删除旧版本，最多保留 10 个）**、分享 WAV / 转写文本 / 字幕（文本或 `.srt`/`.vtt` 文件）、导出字幕、导出到“音乐/TinyASR”、重命名、删除与清理。底部“时间轴”还可导出全部片段字幕 ZIP 与合并 SRT。
5. 若仍报麦克风错误：点右上角“诊断”→“保存”，把 `下载/TinyASR/tinyasr-log-*.txt` 发给开发者；并确认系统/卓易通已允许本应用麦克风权限。
6. “菜单 → 诊断日志”按钮说明：复制（日志到剪贴板）、保存（到下载/TinyASR）、清空、关于（版本更新信息/开源许可/隐私）、关闭。
7. “菜单 → 录制与后台设置”可选择切到后台时是否继续录音，并进入“录音文件设置”开启自动保存、设置保留条数、保存本次录音或打开录音文件；“菜单 → 功能与更新”可查看版本更新信息、功能清单与后台录音说明；“菜单 → 识别上下文（热词 / 术语）”可设置专名/术语偏置（仅本机生效）。

## 项目结构

```
D:\codes\tinyasr-android\
├─ dist\TinyASR-Android-1.6.0.apk          # 当前交付安装包（旧版在 dist\old\）
├─ build-apk.ps1                            # 无 Gradle 构建：同步文档 → aapt2 → javac → d8 → zipalign → apksigner
├─ app\src\main\
│  ├─ AndroidManifest.xml
│  ├─ java\com\tinyasr\mobile\
│  │  ├─ MainActivity.java                  # WebView/权限/文件选择/复制粘贴/编辑/诊断/关于/版本更新/生命周期停录/录音库/时间轴字幕/内置播放器/重新转写/批量字幕/字幕文件分享/识别上下文设置/首启失败页与三步引导
│  │  ├─ WebAssetServer.java                # 本地资产 + 模型下载/清单校验/单飞/取消/暂停/继续/空间预检/缓存清理/外部请求拦截
│  │  ├─ DownloadService.java               # v1.6.0：dataSync 前台服务，通知栏下载进度与暂停/继续/取消
│  │  ├─ AllowedModels.java                 # 41 个模型文件名白名单
│  │  ├─ AppSettings.java                   # v1.5.1：新增识别上下文（标题/说明/相关文本/强度，上限与校验）
│  │  ├─ DiagLog.java                       # 异步日志（单写线程+有界队列）、限频、滚动、导出、脱敏显示
│  │  ├─ NativeMic.java                     # 原生 AudioRecord 回退（非阻塞读取、重采样、安全释放）
│  │  ├─ RecordingNaming.java               # v1.4.0：录音文件名/时长/大小规则（纯 JVM，30 项单测）
│  │  ├─ RecordingStore.java                # v1.4.0–v1.5.0：录音库（列表/重命名/删除/清理/导出/分享意图/时间轴/转写版本 schema 2，最多 10 版）
│  │  ├─ RecordingProvider.java             # v1.4.0/1.5.0：只读 ContentProvider（recordings + cache/subtitles，拒绝路径穿越）
│  │  ├─ SubtitleFormatter.java             # v1.4.1/1.5.0：时间标签、带时间轴文本、SRT/VTT 生成与合并偏移（纯 JVM，40 项单测）
│  ├─ assets\
│  │  ├─ model-manifest.json                # 41 个模型的大小 + SHA-256 + 固定 HF revision（由脚本生成）
│  │  ├─ web\index.html, tinyasr*.wasm      # 中文化/加固后的页面与上游未改 WASM
│  │  └─ licenses\                          # 由构建脚本同步：GPL、第三方通知、CHANGES、PRIVACY、CHANGELOG、上游 README
│  └─ res\                                  # 布局/主题/字符串/图标
├─ tools\
│  ├─ ci.ps1                                 # v1.4.3：发布门禁（补丁契约→单测→E2E→构建/可复现→APK 校验）
│  ├─ test_web_patch.py                     # v1.4.3–1.6.0：Web 补丁契约与确定性生成检查（40 必需 + 9 禁止标记）
│  ├─ check_apk.py                          # v1.4.3：APK 发布校验（版本/权限/provider/签名/资产/文档/dex）
│  ├─ run-java-tests.ps1                    # 无设备自动化测试（重采样/续传/淘汰/录音命名/字幕 110 项 + 清单检查）
│  ├─ check_manifest.py                     # 模型清单与白名单/版本一致性校验
│  ├─ java-tests\                           # 纯 JVM 单测（PcmResampler/ResumePlanner/QuotaPlanner/RecordingNaming/Subtitle）
│  ├─ prepare_web_assets.py                 # 生成 assets/web（CSP/中文化/麦克风回退/诊断/时间轴/字幕 helper/结果状态/上下文 Worker 补丁/下载错误体读取）
│  ├─ build_model_manifest.py               # 从固定 HF 快照生成 model-manifest.json
│  ├─ generate_icons.py                     # 图标
│  ├─ package_apk.py                        # 写入 classes.dex（固定条目时间戳 1980-01-01，可复现）
│  └─ e2e_web_test.py                       # Playwright 中英文 E2E（时间轴/自动滚动/last-transcription/error/识别上下文 file+session 断言）
├─ CHANGELOG.md                             # 版本更新日志（应用内可查看）
├─ CHANGES.md                               # GPLv3 §5(a) 上游 Web 修改说明
├─ THIRD_PARTY_NOTICES.md                   # Silero VAD/Whisper MIT、YODAS CC BY 3.0 等通知
├─ PRIVACY.md                               # 隐私政策（本地处理、权限、网络、日志）
├─ LICENSE                                  # GPL-3.0-or-later（上游 LICENSE 文本）
├─ OPTIMIZATION-PLAN.md                     # 代码审计 + 实施状态台账（逐条状态、剩余路线、代码索引）
├─ TEST-REPORT.md                           # v1.6.0 验证记录（含历史版本）
├─ DEVICE-VALIDATION.md                     # v1.6.0：真机验证清单（47 项，待实体设备执行）
└─ .gitignore                               # 忽略 build/、dist/old/、*.idsig、keystore/、*.jks、samples/ 等
```

> 签名密钥已移出仓库（本机位于 `D:\tools\tinyasr-keys\tinyasr-release.jks`）；**口令不在仓库/文档中出现**，构建时通过 `TINYASR_KS_PATH`、`TINYASR_KS_PASS` 环境变量（或 `-KsPath/-KsPass` 参数）提供；`TINYASR_KEY_ALIAS` 可选（默认 `tinyasr`）。请把密钥与口令保存在密码管理器/CI Secret 中，不要提交到版本库。

## 构建方法

要求：JDK 17+（`javac`/`jar`）、Android SDK `platforms;android-35` + `build-tools;35.0.0`（`ANDROID_HOME` 或 `-Sdk`）、Python 3（打包与资源/manifest 脚本）、Node.js（可选脚本语法检查）、Windows PowerShell 5.1（当前构建脚本；测试用 Chrome/Playwright 仅主机 E2E 需要）。

```powershell
# 仅当修改了上游 web 页面/注入脚本时：
python tools\prepare_web_assets.py
# 仅当需要从固定 HF 快照重新生成模型清单时（需要已下载与 HF revision 对应的 41 个文件）：
python tools\build_model_manifest.py <hf_models_dir>

$env:TINYASR_KS_PATH = '<你的密钥库路径，勿入仓库>'
$env:TINYASR_KS_PASS = '<密钥库口令，来自密码管理器/CI Secret>'
# 一条命令跑完整发布门禁：补丁契约 → JVM 110 项 + 清单 → Chrome E2E → 构建 →（-CheckRepro 二次构建比对）→ APK 校验
powershell -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro
# 可选：-SkipE2e（无模型时）、-SkipBuild/-SkipApkCheck（只校验现有 APK）、-VersionName/-VersionCode、-ModelsDir
# 等价的分步命令：
powershell -ExecutionPolicy Bypass -File tools\run-java-tests.ps1   # 110 项断言 + 清单一致性
powershell -ExecutionPolicy Bypass -File build-apk.ps1
# 产物：dist\TinyASR-Android-1.6.0.apk（脚本会校验 APK 签名、zipalign 并输出 SHA-256）
```

- 构建脚本会把根目录的 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`CHANGES.md`、`PRIVACY.md`、`CHANGELOG.md` 同步进 `assets/licenses/`（`tinyasr-LICENSE.txt` 为 GPL 文本）。
- 版本号默认 1.6.0 / 13，可用 `-VersionName/-VersionCode` 覆盖；应用内版本显示读自 `PackageManager`，无需改 Java 代码。`build-apk.ps1` 写入 `classes.dex` 时使用固定 ZIP 时间戳，同一环境与密钥下两次构建字节一致（已由 `ci.ps1 -CheckRepro` 验证）。
- 若换机器需要重新接受 SDK 许可并安装：`sdkmanager --sdk_root=D:\tools\android-sdk "platforms;android-35" "build-tools;35.0.0"`。

## 对官方 Web 页面的修改（详见 CHANGES.md）

由 `tools/prepare_web_assets.py` 生成：中文化（按钮/状态/无声音提示/模型中文名）、移动端样式与文本选择、强制浅色主题、隐藏网页重复标题；新增 CSP；隐藏不可用的“保存音频”；移除 Service Worker 分支；注入转写文本 helper、诊断转发（错误/状态/下载进度折叠）、`openMic/closeMic` 三级麦克风回退、`setRecordingActive`、`__tinyasrNativeStopRecording`。v1.4.0 另注入录音 WAV 导出 helper（`__tinyasrRecordingMeta` / `__tinyasrStartWavPrep` / `__tinyasrWavStatus` / `__tinyasrWavChunk` / `__tinyasrClearWav`）并在 `stopMic()` 通知原生 `onRecordingStopped`（详见 CHANGES.md）。v1.4.1 另以注入脚本覆盖 `renderFrozen()`/`show()` 实现时间轴渲染（句级时间标签、识别中行、播放高亮），并注入 `__tinyasrTimelineData` / `__tinyasrGetTimelineEncoded` / `__tinyasrRecordingTimelineEncoded`；`__tinyasrGetPlainText` 与词级点击回放不变（详见 CHANGES.md）。v1.4.2 另在 `#player` 的 `timeupdate` 中把当前句自动滚入 `#out` 可见区；v1.5.0 在文件转写开始/完成/出错时维护 `window.__tinyasrLastTranscription` 并暴露 `__tinyasrGetLastTranscriptionEncoded()`；v1.5.1 注入 `__tinyasrGetContext()`/`__tinyasrSetContext()`，在 `start`/`replay`/`file` 的 Worker 消息中携带 `context`，Worker 在创建会话/文件后调用 `tinyasr_session_set_context`/`tinyasr_file_set_context` 并回传应用摘要；v1.6.0 重写 `fetchModelFile` 的错误响应体读取并改进下载失败提示（详见 CHANGES.md）。上游算法、WASM 二进制与模型未改动。

## 已知限制

- 尚未在实体鸿蒙/卓易通手机上直接验证；模拟器（Android 15 API 35、WebView 124、`-no-audio`）已复现 `NotReadableError: Could not start audio source`，并验证原生 `AudioRecord`（MIC, 16 kHz）回退、静音重开与切后台停止释放。若实体机原生录音仍失败，请导出诊断日志反馈（日志含每种音源/采样率初始化异常）。
- **真机验证尚未执行**：当前开发环境没有实体设备，全部设备验证仍来自 Android 15 ATD 静音模拟器。必须真机确认的 47 项见 `DEVICE-VALIDATION.md`（真实麦克风中/英文、真实语音自动保存 `.json` 含 `segments`、MediaPlayer 实际出声与蓝牙/耳机路由、第三方分享接收、后台继续录音与通知、Android 8–9 导出回退、鸿蒙/卓易通原生回退等）。
- **v1.6.0 下载/首启的边界**：下载通知动作针对**全部活动下载**聚合操作，不支持从通知单独操作某一个任务；暂停期间保持上游连接，若网络中断/超时，继续可能失败并需重新发起（`.part` 尽可能续传）。前台服务受 Android 后台启动限制，应用被强停/进程被杀会中断下载；Android 15 dataSync 前台服务有时长上限（6 小时）。通知权限被拒时下载仍可继续但不显示通知；通知权限请求与“设置中关闭通知”的行为在模拟器上仅验证了已授权路径，未验证全部拒绝/重试组合。剩余空间检查按检查时可用字节判断，模拟器未制造真实磁盘不足（仅通过代码路径与日志覆盖）。首启失败页“重试”会重新加载页面，未保存的页面转写结果会丢失（适用于准备阶段失败）。
- **识别上下文的收益未量化**：v1.5.1 只自动验证“设置能保存/读取、三条路径都调用真实 WASM set_context、空上下文不启用、无崩溃”；热词/术语偏置对真实识别准确率（尤其专名、同音词）的增益需按 `DEVICE-VALIDATION.md` D-C3 用 5–10 个专名样本人工对比，模拟器与 E2E 不能替代。上下文修改只对下一次录音/重放/文件转写生效；会话进行中修改不会立即生效；中文/多语言文本输入只在 E2E 用中文标题通过页面 hook 验证，模拟器设置对话框用 ASCII 字段验证。
- **可复现构建的边界**：目前只在同一台 Windows 机器、同一 JDK / Android SDK / Python 环境下验证两次构建字节一致；换机器、工具版本或改用 ECDSA/DSA 签名密钥（签名随机数）后可能不同，需重新验证并记录实际哈希。
- 系统 WebView 过旧（< Chromium 91）不支持 WASM SIMD / `DecompressionStream`，页面会启动失败；请更新 Android System WebView（诊断与日志仍可用）。
- `AOSP ATD` 模拟器镜像无 DocumentsUI 文件选择器、且 `-no-audio`，文件转写选择器/真实麦克风语音未在模拟器验证；文件转写由主机 Chrome 使用最终 APK 内同一页面做了中英文 TTS 端到端验证。
- 仍为单线程 WASM；v2.0 可评估原生 Rust 引擎（NDK/JNI）与多线程 WASM。
- 版本更新信息为**离线内置更新日志**（当前版本 + 历史版本说明），未接入在线“检查更新”服务；后续接入需配置发布清单 URL。
- 模型仅从 `hf-mirror.com`、`huggingface.co` 的固定 revision 下载；若所在网络均不可达，需在 `WebAssetServer.MODEL_SOURCES` 增加可访问的官方镜像并重建（同时保证文件与 manifest 一致）。
- 页面本身不保存多轮转写历史；已保存录音可保留最近 **10 个转写版本**（同一录音的多次重新转写），版本正文与时间轴写入该录音的 `.json`。重新转写会替换当前页面结果；不包含翻译功能；需要用户主动复制结果。
- 时间轴只随当前页面会话与已保存录音（当前转写版本）存在：重启应用后历史录音可在录音库中导出/分享字幕，但页面不会重新载入旧录音的时间轴；可对已保存 WAV“重新转写”生成新版本，重新转写期间页面显示新结果。
- 多片段（多次录音/多个文件）时，“复制带时间轴文本”包含全部片段（每段时间各从 00:00 开始）；单文件“导出 SRT/VTT 字幕”只针对当前片段（最后一段），以避免不同音频的时间轴混在同一字幕文件。v1.5.0 新增“导出全部片段字幕 ZIP”（每片段各含 SRT+VTT）与“导出合并字幕 SRT”：合并按片段顺序累加、段间固定 500 ms，不做静音检测对齐，也不写入音频文件；仅作用于页面时间轴。
- 字幕导出目标目录为“下载/TinyASR/”；每个转写版本的正文上限 200,000 字符、`segments` 上限 4,000 条（超长录音的后续字幕/文本会被截断）；超过 10 个版本时丢弃最旧的版本；重新转写超时 180 秒。
- 模拟器 `-no-audio` 下采集到的是静音（峰值约 7），因此设备侧的保存→WAV 校验、自动保存、清理/删除均验证了文件与流程，但“真实语音转写后带文本自动保存”的完整链路未在实体机上验证；真实语音识别由主机 Chrome E2E 覆盖。
- Android 8–9 的导出回退路径（公共音乐目录不可写时改用应用专属外部目录 `Android/data/com.tinyasr.mobile/files/Music/TinyASR/`）未在设备上验证（测试机为 Android 15，API 29+ 经 MediaStore 导出已验证）；该路径的代码已通过编译并随包发布。
- 录音库按显示名（重命名结果）展示，磁盘文件保留原始 `rec-*.wav` 名（重命名只更新 `.json` 中的显示名称，**不会丢失转写版本**）。录音库播放由内置 `MediaPlayer` 完成（模拟器验证了时长、进度推进、跳句、暂停/续播与完成）；模拟器 `-no-audio` 没有声音输出，实际听感、外放/蓝牙路由未验证。分享仍依赖系统分享面板：模拟器上 WAV 分享面板已验证，.txt 与字幕文本在无第三方文本应用的镜像上由系统自动交给 Bluetooth。
- 内置播放器仅播放应用保存的 16 kHz 单声道 PCM WAV；对损坏或非 WAV 文件会提示失败并建议导出后使用其他应用。字幕可分享文本，也可分享 `.srt/.vtt` 文件（v1.5.0）：文件方式在 `cache/subtitles/` 生成临时副本，经只读 Provider 临时授权给所选应用；实际可接收的第三方应用取决于设备（ATD 模拟器只弹出系统选择器并显示无应用可处理），真机第三方接收未验证。
- v1.5.0 的重新转写/版本切换/批量字幕在 Android 15 模拟器上用**预置的真实 TTS 英文 WAV**（非麦克风采集）和注入的旧版 `.json` 验证；真实麦克风录音→重新转写→版本切换→分享的整链路、计时/超时与多片段合并的实际播放对齐仍需按 DEVICE-VALIDATION.md 在实体机确认。

## 安全、隐私与版权

- **安全**：模型 SHA-256 清单校验；本地虚拟 https 源 + CSP；外部请求拦截；JS 桥最小化 + 受信页面校验；`allowBackup=false`、`usesCleartextTraffic=false`、`allowFileAccess=false`、file URL 跨域关闭、定位/表单保存关闭；release 不启用 WebView 调试；剪贴板敏感标记；密钥/口令不入库。
- **隐私**：见 [PRIVACY.md](PRIVACY.md)。语音识别/转写全部本机完成，音频与转写不上传；诊断日志仅本地生成，含设备/系统属性/WebView/日志，不包含转写正文；仅在用户点“保存/复制”时离开设备；应用无广告/统计/账号 SDK。权限仅网络相关 + 麦克风。
- **版权**：见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)、[CHANGES.md](CHANGES.md)、[LICENSE](LICENSE)。本应用及新增代码为 GPL-3.0-or-later；上游 TinyASR 引擎/模型 GPL-3.0-or-later；Silero VAD / Whisper-tiny encoder 为 MIT；YODAS v3 为 CC BY 3.0（已保留署名）。若向他人分发 APK，请同时提供对应源码/源码获取方式与本许可/通知文档（本仓库即对应源码，发布时可附 `dist` 相邻的源码包）。
- **非官方声明**：与 Telegram、dkaraush 及上游作者无隶属或背书关系；未使用 Telegram 名称/Logo。

## 验证摘要（v1.6.0 最终 APK `9644ca76…`）

详见 [TEST-REPORT.md](TEST-REPORT.md)：`powershell -File tools\ci.ps1 -CheckRepro` 一条命令通过（`CI_OK`）——补丁契约 `PATCH_TEST_OK`（40 必需 + 9 禁止标记、页面 `7186829c…` / 93,148 字节）、JVM **110 项断言** + `MANIFEST_CHECK_OK`、Chrome E2E `E2E_OK`、APK `APK_CHECK_OK`（32 条目无模型、v2+v3 签名、证书指纹同 1.1.0、**7 项权限**含 `FOREGROUND_SERVICE_DATA_SYNC`、provider/资产/文档/dex 全部通过）；同一源码连续两次构建 5 阶段全部哈希一致（最终 **874,926 字节** / `9644ca76…`）。设备侧（Android 15 ATD 静音模拟器）验证了下载通知进度/暂停/继续/取消动作与自动移除、应用内暂停/继续、断网清数据后的“首次准备未完成”失败页（含改进后的无网络错误详情）、离线说明、三步引导、恢复网络后“重试”成功下载基础组件到“准备就绪”。**真机 47 项（新增下载通知、拒绝通知权限、后台下载、真实磁盘不足、实体机首启失败/引导等 8 项）仍待实体设备验证**（见 DEVICE-VALIDATION.md）。

实施状态与后续路线见 [OPTIMIZATION-PLAN.md](OPTIMIZATION-PLAN.md)（含 52 条审计项状态、分批实施建议、验收指标与代码位置索引）与 [CHANGELOG.md](CHANGELOG.md)。
