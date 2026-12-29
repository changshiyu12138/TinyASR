# TinyASR Android 构建与验证记录（当前 v1.6.2）

## v1.6.2 验证摘要（2026-12-29｜长录音 WASM 修复、引擎出错恢复与诊断包下载）

最终 APK：`961,012` 字节，SHA-256 `bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861`（versionCode 15，versionName 1.6.2，证书指纹同 1.1.x，可覆盖升级）。权限保持 **7 项**；APK 33 条目，Java 18 类 / 8,136 行（新增 `DiagnosticPack`）；`TinyASR-Android-1.6.1.apk` 已归档到 `dist/old/`。

### A. 自动化测试与发布门禁

命令：`powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro`（环境变量提供签名密钥）→ **退出码 0**，关键输出：

```
PATCH_TEST_OK page_sha256=1090437650fadf9179f70825bf417bfb4285ed504b12a28614f394886bebaa4e bytes=105698 en_page_sha256=c007d203f2ee217bccc82975dd764e6cab4e7b7b20c82972640e2597e6453fc9 en_bytes=105399
PcmResamplerTest: passed=9 failed=0
ResumePlannerTest: passed=23 failed=0
QuotaPlannerTest: passed=8 failed=0
RecordingNamingTest: passed=30 failed=0
SubtitleTest: passed=40 failed=0
DiagnosticPackTest: passed=23 failed=0
UiTextTest: passed=33 failed=0
MANIFEST_CHECK_OK
JAVA_TESTS_OK
E2E_OK
  build\app-unsigned.apk: identical
  build\app-with-dex.apk: identical
  build\app-aligned.apk: identical
  build\dex\classes.dex: identical
  dist\TinyASR-Android-1.6.2.apk: identical
[CI 4/5] reproducibility: identical across two builds (REPRODUCIBLE_OK)
APK_CHECK_OK apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.6.2.apk size=956916 sha256=bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861 entries=33
CI_OK version=1.6.2 (15) apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.6.2.apk size=956916 sha256=bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861 e2e=ok repro=identical
```

- **JVM：166 项断言**：重采样 9 / 续传决策 23 / 配额淘汰 8 / 录音命名 30 / 字幕格式化 40 / **`DiagnosticPackTest` 23（新增）** / `UiTextTest` 33；加 `MANIFEST_CHECK_OK`。`DiagnosticPackTest` 覆盖 ZIP 条目与顺序、UTF-8 往返、确定性字节、空/空快照处理、大文本压缩、UTF-8 大日志压缩。
- **Web 补丁与 i18n 契约**：中文页 **50 必需 + 10 禁止**标记；英文页 **18 必需** + 无 CJK；`web_i18n_en.json` 96 条替换；原生映射 497 条（489 中文文案 + 8 标点辅助）；`UiTextTest` 33 项通过；中英文页各 6 个脚本块通过 `node --check`。中文页 105,698 字节 / `10904376…`；英文页 105,399 字节 / `c007d203…`。
- **引擎重建**：`tinyasr.wasm` 888,359 字节 / `695bb665c40e18a30579fcbe01fa753fda687ef22933d332fdd4cddfb3967df5`；`tinyasr-relaxed.wasm` 884,445 字节 / `bda9254db19b906ba47c950614d88dbb570094cb3e3a6da029bf3a999e2bfc67`（原 885,977 / 881,201 字节）。仅重编单线程 SIMD/relaxed SIMD 两个构建；模型与 JS API 未变。
- **Chrome E2E `E2E_OK`**：使用重建后的 WASM 与生成页面，英文 TTS 97 字 / 3 句、中文 TTS 38 字 / 2 句；时间轴、播放、自动滚动、`last-transcription`、error 状态、上下文三路径与清空全部通过。新增 `[diagnostics]` 快照（schema=1、ready、chars=38、无正文）；`[recovery]` 模拟引擎错误后 `recoveryCount=1`、状态为“识别引擎已恢复…”，随后真实 WASM 重新转写英文成功（97 字）。
- **APK 静态校验**：`APK_CHECK_OK`（33 条目、**7 权限不变**、18 类含 `DiagnosticPack`、v2+v3 签名、包内页面/页面英文版/模型清单/5 份文档与仓库一致、CHANGELOG 当前版本 1.6.2/15 匹配、`REPRODUCIBLE_OK`）。最终 CI 时已将最终版 `CHANGELOG.md`/`PRIVACY.md`/`CHANGES.md` 同步进 APK；此后仅更新不打包的 README/TEST-REPORT/DEVICE-VALIDATION/DEVELOPMENT/OPTIMIZATION-PLAN 中的校验和与说明，未改动 APK 内容；`check_apk.py` 已再次复验通过。

### B. 根因与实现要点

- **根因（上游 issue #72）**：实时 `Session` 的重解码间隔 `gap = mult × 上次解码耗时`；慢设备上全上下文重解码耗时逼近/超过新增音频时，等待期间未提交区持续增长，随后解码与内存呈放大循环（上游复现 5 分钟约 1.1 GB），最终在 WASM 编码器 `Layer::forward → pool::zeros` 的 `Vec` 扩容中触发 `capacity_overflow`。中文连续讲话、较少停顿与移动端 WASM 较慢解码会放大；这与真机堆栈（`Layer::forward → pool::zeros → capacity_overflow`）及“已提交停在 08:42、仍有大段未提交文字、录音计时仍在走”的现象一致。`capacity_overflow` 不是普通 OOM，也不是网络/磁盘/界面语言问题。
- **引擎修补**：`tools/patches/tinyasr-session-overdue.patch` 在 `tinyasr/src/session.rs` 的 `Session::frame()` 中加入 `overdue = pos - open0 >= CAP && pos - full_at >= CAP / 4`，当未提交区达到 CAP（20 s）且新增音频达到 5 s 时无论 `gap` 多大都触发重解码，让 `commit()` 按句末/最长停顿切回；补丁来自 issue #72 的建议版本，非上游已合并补丁。模型、API、输出格式、快速设备路径均不变。
- **页面恢复**：`worker-src` 错误附带 `diag`（WASM 内存字节数、session 状态、已加载模型数）；`engineWorker` 包装为 Worker 捕获 `error`/`messageerror`；`__tinyasrEngineError` 停止录音、`closeMic`（含原生 AudioRecord 桥）、把 `openW/tail` 合并进当前转写、移除“识别中”、保留回放/保存、通知原生弹窗、终止旧 Worker，并自动重建 Worker；恢复后按钮恢复且提示保留文字。`__tinyasrRecoverEngine` 重新取 WASM/VAD/tinypar 并重建；恢复期间再出错延迟重试。
- **诊断能力**：`__tinyasrDiagnosticSnapshot()` / `__tinyasrGetDiagnosticEncoded()` 仅输出状态/计数/错误（不含转写正文与音频）；`DiagnosticPack.buildZip()` 产出确定性的 `report.txt`、`page-diagnostic.json`、`tinyasr.log`；`DiagLog.exportDiagnostics()` 组合设备/Android/WebView/权限/RAM/应用状态、页面快照与日志，并在 Android 10+ 经 MediaStore 保存到“下载/TinyASR/”，旧系统/失败回退外部/内部目录。诊断日志对话框“保存”→“下载诊断/Download”；引擎出错时原生弹窗含“下载诊断包/Download bundle”。

### C. 模拟器实测（Android 15 / API 35 ATD，WebView 124，`-no-audio`）

1. 安装最终 APK，启动日志：`TinyASR Android version=1.6.2 (15)`、`page-status] Ready`；英文界面菜单项 `Diagnostic log (view / download / copy)`、对话框按钮 `Copy / Download / Clear / About / Close` 单行可点。
2. 英文“Download”确认框标题/正文/按钮英文完整；确认后生成 `tinyasr-diagnostics-20261229-174014.zip`（8,013 字节）到 `/sdcard/Download/TinyASR/`，日志记录 `[diag] Diagnostic bundle exported...`；解包验证 3 个条目与 UTF-8，`report.txt` 含 App 1.6.2 (15)、设备/Android/WebView、权限、RAM、App state、Page diagnostic 与 Application log，`page-diagnostic.json` 含 `ready=true`、`engineDead=false`、`recoveryCount=0`、`transcript` 计数且无正文/音频。
3. 手动切换到简体中文：菜单显示“诊断日志（查看 / 下载 / 复制）”，按钮“复制 / 下载诊断 / 清空 / 关于 / 关闭”，确认框“下载诊断包？”与“取消 / 下载”；下载生成 10,098 字节 ZIP，日志记录中文导出结果。
4. **引擎错误恢复（调试构建触发，仅额外启用 `android:debuggable` 以便通过 WebView CDP 调用 `__tinyasrSimulateEngineError`；调试包已删除，最终发布包未包含该标志）**：触发后日志 `ENGINE FAILURE wasRecording=false ... worker={"kind":"simulated"}`、`recovery worker created; attempt=1, recoveries=1`、`engine ready after recovery; recoveries=1`；页面快照 `ready=true, engineDead=false, recoveryCount=1`，状态“识别引擎已恢复，已保留已识别的文字。请重新开始录音或选择文件。”；原生弹窗标题 `Recognition engine error`、正文含 `Error summary: RuntimeError: unreachable at simulated capacity_overflow`，按钮 `Close / Download bundle`；点击 `Download bundle` 直接生成 9,430 字节诊断包，解包快照含 `lastError=RuntimeError...`、`recoveryCount=1`、`recovery worker created` 日志。
5. 最终（非调试）APK 安装后再次验证版本、英文菜单/对话框与下载、中文菜单/对话框与下载、中文偏好切换；调试构建已删除，未留在 `dist/`。
6. 限制：ATD `-no-audio` 下无真实麦克风/声音输出，无法在模拟器上连续录 10–15 分钟；长录音稳定性与真实 AudioRecord 释放/自动保存仍待真机 D-E1/D-E2。模拟器 ATD 的 `screencap` 在本轮再次出现全黑画面（`setprop debug.hwui.drawing_enabled 1` 后仍为黑），故 UI 证据以 `uiautomator dump` 文本与日志/ZIP 为准，未新增截图。

### D. 真机验证项

`DEVICE-VALIDATION.md` 新增 **D-E1～D-E5**（长中文录音稳定性、引擎出错恢复/释放麦克风、诊断包下载与内容、英文诊断流程、错误弹窗一键下载），总数 52→**57 项**，全部待实体设备执行。

## v1.6.1 验证摘要（历史｜2026-12-29｜界面多语言自动检测：简体中文 / English）

- 最终 APK：`924,148` 字节，SHA-256 `4557090c5543f0bc1db6308c012789e31cf2ac47111e730e42427e5b1ce99dc2`（versionCode 14，33 条目，7 权限），已归档 `dist/old/TinyASR-Android-1.6.1.apk`。
- 当轮门禁：`PATCH_TEST_OK`（中文页 93,148 B / `7186829c…`，40 必需 + 9 禁止；英文页 92,818 B / `a8535d92…`，14 标记无 CJK）、JVM **143 项**（含 `UiTextTest` 33）、`E2E_OK`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`。
- 模拟器：en-US 自动英文（首启引导/主界面/失败页与重试/英文 TTS 转写 239 字 4 句）、zh-CN 自动中文、菜单手动中英切换与跟随系统、英文 About/标点与可滚动正文、英文主要对话框；最终 APK 复验版本/自动英文主界面/手动切中文并恢复跟随系统。真机 52 项待验证。

## v1.6.0 验证摘要（历史｜2026-12-29｜下载通知、暂停/继续、空间检查、首启失败页与三步引导）

最终 APK：`874,926` 字节，SHA-256 `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480`（versionCode 13，versionName 1.6.0，证书指纹同 1.1.x，可覆盖升级）。权限由 6 项变为 **7 项**：新增 `android.permission.FOREGROUND_SERVICE_DATA_SYNC`（仅下载通知前台服务）；Manifest 新增 `.DownloadService`（`foregroundServiceType="dataSync"`）。

### A. 自动化测试与发布门禁

命令：`powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro`（环境变量提供签名密钥）→ **退出码 0**，关键输出：

```
PATCH_TEST_OK page_sha256=7186829cdc721cc9175259997a75a9c8e75a7222e278c27a8872bf67416607fe bytes=93148
PcmResamplerTest: passed=9 failed=0
ResumePlannerTest: passed=23 failed=0
QuotaPlannerTest: passed=8 failed=0
RecordingNamingTest: passed=30 failed=0
SubtitleTest: passed=40 failed=0
MANIFEST_CHECK_OK
JAVA_TESTS_OK
E2E_OK
SHA-256: 9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480   (第 1 次构建)
SHA-256: 9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480   (第 2 次构建)
build\app-unsigned.apk: identical
build\app-with-dex.apk: identical
build\app-aligned.apk: identical
build\dex\classes.dex: identical
dist\TinyASR-Android-1.6.0.apk: identical
REPRODUCIBLE_OK
APK_CHECK_OK apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.6.0.apk size=874926 sha256=9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480 entries=32
CI_OK version=1.6.0 (13) apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.6.0.apk size=874926 sha256=9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480 e2e=ok repro=identical
```

- **JVM：110 项断言**（重采样 9 / 续传决策 23 / 缓存淘汰 8 / 录音命名 30 / 字幕格式化 40）+ `MANIFEST_CHECK_OK`；本轮无新增纯 JVM 类（暂停/空间检查在 Android WebAssetServer 与 DownloadService 内）。
- **Web 补丁契约**：40 个必需标记（新增 `await plain.text()`）+ 9 个禁止的上游英文残留；6 个脚本块 `node --check`；生成确定性（两次一致、与仓库页面一致）。页面 93,148 字节，SHA-256 `7186829cdc721cc9175259997a75a9c8e75a7222e278c27a8872bf67416607fe`。
- **Chrome E2E**：`E2E_OK`——原有时间轴/点击回放/自动滚动/实时“识别中”行/录音时间轴 helper/`last-transcription`/`error` 状态/识别上下文 file+start+replay+清空断言全部通过（v1.6.0 只改了 `fetchModelFile` 的错误分支，成功路径与旧断言不受影响）。
- **APK 静态校验**：`APK_CHECK_OK` —— 版本 1.6.0 (13)、精确 **7 权限**（新增 `FOREGROUND_SERVICE_DATA_SYNC`）、`DownloadService` 已编译进 dex/清单 service 块、`RecordingProvider` 属性不变、v2+v3 签名与证书 `b2f72800…65c7`、zipalign、无模型、32 条目、包内页面/模型清单/5 份文档与仓库一致、包内 CHANGELOG 当前版本行匹配 1.6.0/13。
- **可复现构建**：两次构建 5 阶段全部 identical（`REPRODUCIBLE_OK`）；最终 874,926 字节 / `9644ca76…`。

### B. 实现要点

- **DownloadService.java（268 行，新增）**：`dataSync` 类型前台服务，通知渠道 `tinyasr_downloads`（IMPORTANCE_LOW、静音、无角标）、通知 ID 43；轮询 `WebAssetServer.downloadStates()`/`isDownloading()`/`isPaused()`（500 ms），显示单文件名与 `MiB / MiB (%)` 或聚合数量，进度条；动作“暂停 / 继续 / 取消下载”分别发送 `DOWNLOAD_PAUSE_ALL` / `DOWNLOAD_RESUME_ALL` / `DOWNLOAD_CANCEL_ALL` 到同一 Service，调用 WebAssetServer 的 pause/resume/cancel；下载全部结束后 `stopForeground` + `stopSelf`；`startForeground` 使用 `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC`（API 29+）。
- **WebAssetServer（1066 行）**：`DlState` 新增 `PAUSED`（“已暂停”）；`DownloadHandle` 新增 `paused` + `pauseLock`，流式读取循环在暂停时等待、继续后沿同一连接恢复；`pauseDownload()/resumeDownload()/isPaused()/hasActiveDownloads()`；`getCurrent()` 供前台服务读取当前实例；`serveModel()` 在通过网络/仅 Wi‑Fi/空间检查后调用 `DownloadService.ensureRunning()`。下载前用 `StatFs` 检查 `文件大小 + 16 MiB` 余量，不足时返回 HTTP 507 中文消息并写日志。服务端对外可读错误（无网络、仅 Wi‑Fi、缓存清理中、取消、一般失败、无法创建缓存目录）改为中文。
- **MainActivity（3602 行）**：下载管理器每项新增“暂停/继续”按钮（与取消并列）；下载或重转写期间切后台不暂停 WebView（`handleLeavingForeground` / `pauseWebView` 检查 `assetServer.hasActiveDownloads()`）；首次 `page-download/page-status` 出现“正在下载”时请求 `POST_NOTIFICATIONS`（Android 13+，每进程一次）；NativeBridge 检测 `启动失败` 与 `模型下载失败` → 原生失败对话框（去重）；三步引导（`showOnboardingStep`）与失败页/重试/网络设置/离线说明方法。
- **页面（prepare_web_assets.py）**：`fetchModelFile` 先读取 `.gz` 错误体；`.gz` 非 404 时直接抛出可读错误（不再回退请求未打包的明文 `.onnx/.tzf`），仅 404 时才回退 plain 并同样读取错误体；`getModel` 下载失败提示对存储/Wi‑Fi/无网络/取消类错误不再追加“请检查网络后重试”。
- **Manifest / check_apk / 文档**：新增 `FOREGROUND_SERVICE_DATA_SYNC` 权限与 `.DownloadService`（exported=false，类型 dataSync）；`check_apk.py` 权限集由 6→7、必需类新增 `DownloadService`；PRIVACY/CHANGELOG/CHANGES 同步。

### C. 模拟器实测（Android 15 API 35、WebView 124、`-no-audio`、ATD）

**网络准备**：模拟器冷启动后 Wi‑Fi 未自动连接；用 `adb root` + `cmd wifi connect-network AndroidWifi open` 连接后 `ping 8.8.8.8` 通过。以下下载测试使用真实网络（模型源 `hf-mirror.com`）。

1. **通知栏进度与暂停/继续/取消动作**（中间构建；通知服务与下载状态机代码与最终构建相同）：
   - 删除缓存的 `en-ru-uk.tzf.gz`，用 `ACTION_SEND` 分享 `tl_en.wav` 触发真实 33,400,935 字节下载；日志 `[dl] download foreground service started; active=1`、`[model] downloading en-ru-uk.tzf.gz from hf-mirror.com (33400935 bytes, sha256 5215d4e6c90b…)`。
   - `dumpsys notification --noredact`：`pkg=com.tinyasr.mobile id=43`，`channel=tinyasr_downloads`，`flags=ONGOING_EVENT|ONLY_ALERT_ONCE|NO_CLEAR|FOREGROUND_SERVICE`，`actions=2`：`[0] "暂停"`、`[1] "取消下载"`，`android.text=String (en-ru-uk.tzf.gz  2.3 / 31.9 MiB (7%))`、`progress=7`、`progressMax=100`。`dumpsys activity services`：`DownloadService`，`isForeground=true foregroundId=43 types=0x00000001`（dataSync）。
   - 用 `adb shell am startservice -n com.tinyasr.mobile/.DownloadService -a com.tinyasr.mobile.action.DOWNLOAD_PAUSE_ALL` 触发与通知按钮相同的 service action（未实际用手点通知栏按钮）：日志 `[model] download paused by user: en-ru-uk.tzf.gz`、`[dl] download notification action=com.tinyasr.mobile.action.DOWNLOAD_PAUSE_ALL; active=1, running=0, paused=1`；通知文本停在 `30.0 / 31.9 MiB (94%)`，动作变为 `[0] "继续"`、`[1] "取消下载"`。
   - 同样方式触发 `DOWNLOAD_RESUME_ALL`：日志 `[model] download resumed by user`、`[dl] ... RESUME_ALL; active=1, running=1, paused=0`；随后 `100% (33400935/33400935)`、`model cached and verified: en-ru-uk.tzf.gz (33400935 bytes, sha256 5215d4e6c90b…)`；`dumpsys activity services` 无 `DownloadService`，`dumpsys notification` 中 id=43 计数为 **0**。
   - **未测试**：实际点击通知栏按钮、通知栏“取消下载”动作、实际 `POST_NOTIFICATIONS` 拒绝/重新授权、按 Home/锁屏后的后台下载。
2. **应用内下载管理器暂停/继续**（较早中间构建；暂停/继续代码与最终构建相同）：删除 `en-ru-uk.tzf.gz` 后触发下载，下载管理器显示活动项；点“暂停”后日志 `download paused by user`，UI 为 `已暂停 1.8/31.9 MiB · cas-bridge.xethub.hf.co`，3 秒后仍为 1.8 MiB；点“继续”后日志 `download resumed by user`，随后日志 25% → 50% → 75% → 100%，最终 `model cached and verified`（33,400,935 字节），缓存目录存在 `.gz` 与 `.verified`。
3. **断网首启失败页 / 离线说明 / 三步引导**：
   - `pm clear com.tinyasr.mobile`（清空模型、设置与首启标记）并关闭 Wi‑Fi/移动数据后启动：日志 `[ui] showing first-run onboarding (step 1/3)` 与 `启动失败：…`；界面出现原生“首次准备未完成”对话框（含错误摘要与“重试 / 网络设置 / 离线说明”）。
   - 点“离线说明”：显示“离线使用与网络说明”（首次准备、下载与存储、离线使用、隐私，含“关闭 / 重试”）；关闭后回到三步引导：`欢迎使用 TinyASR 语音转写（1/3）` → `麦克风与权限（2/3）` → `开始使用与隐私（3/3）`，有“下一步 / 跳过 / 完成”，第 3 步有“查看功能清单”；点“完成”后日志 `onboarding finished`。
   - 改进错误文案后重新构建并安装（保留 `onboardingDone=true`、模型目录为空），仍断网启动：失败页详情显示 `启动失败：当前无网络连接，无法下载模型（silero_vad.onnx.gz）；请联网后重试。请检查网络连接后重新打开应用。`（`.gz` 错误体不再被 404“unknown model file”覆盖）。
   - 重新连接 AndroidWifi，点失败页“重试”：日志 `[page] retrying page load after preparation failure`、`[dl] download foreground service started`、`[model] downloading silero_vad.onnx.gz …`、`model cached and verified: silero_vad.onnx.gz (1936861 bytes)`、`准备就绪`、`model cached and verified: tinylid.bin.gz (3877996 bytes)`、`[dl] download foreground service destroyed`；缓存目录有 `silero_vad.onnx.gz`、`silero_vad.onnx.gz.verified`、`tinylid.bin.gz`、`tinylid.bin.gz.verified`；通知与服务计数均为 0。
   - **未测试**：失败页“网络设置”按钮（应打开系统无线设置）、三步引导“跳过”和“查看功能清单”分支、拒绝通知权限后下载、真实磁盘不足（`StatFs` 507 分支仅通过代码路径/日志验证，未在设备上制造不足）、后台/锁屏下载。
4. **最终 APK 复验**（2026-12-29，最终 APK 874,926 字节 / `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480`）：`adb install -r` 成功覆盖安装；启动后日志 `[app] TinyASR Android version=1.6.0 (13), package=com.tinyasr.mobile`、`[page-status] 准备就绪…`；菜单按钮在 (982,117) 打开菜单，点“功能与更新”后对话框标题为 `功能与更新 · 1.6.0 (13)`；点“版本更新信息（CHANGELOG…）”后日志 `[ui] changelog dialog opened`，标题为 `版本更新信息 · 当前 1.6.0 (13)`（正文为可滚动 TextView，未逐屏抓取；包内 CHANGELOG/PRIVACY/CHANGES 与仓库逐字节一致已由 `APK_CHECK_OK` 校验）。最终 APK 上未重复执行下载/失败页流程（相关代码与已测中间构建相同，最终新增为页面错误体读取与失败页/引导代码及文档同步）。

### D. 已知限制与待验证

- **真机验证未执行**：本环境无实体设备；以下新增项仅模拟器验证，均列入 `DEVICE-VALIDATION.md`（D-D1～D-D8，共 **47 项**）：真实通知栏点按、允许/拒绝通知权限、真实后台/锁屏下载、暂停期间网络中断、真实存储不足、失败页“网络设置”按钮、三步引导的跳过/功能清单分支等。
- 下载暂停保持上游连接；若网络在暂停期间中断/超时，继续可能失败，需要重新发起（保留 `.part` 续传）。通知动作为**聚合操作**（暂停/继续/取消全部活动下载），不支持单任务通知操作。
- 前台服务受 Android 后台启动限制；应用被强停/进程被杀后下载中断；Android 15 `dataSync` 前台服务有累计 6 小时/24 小时限制（普通模型下载远低于此）。拒绝通知权限时下载仍继续但不显示通知。
- 失败页“重试”重新加载页面，会丢失当前页面未保存的转写结果；适用于准备阶段/模型下载失败场景。错误详情以页面/网络层文本为准，可能含英文技术信息。
- 其余限制同 v1.5.1（识别上下文准确率未量化、重新转写替换页面结果、版本/字符上限、多片段合并固定 500 ms、字幕文件分享依赖接收应用、离线内置更新日志、单线程 WASM、可复现仅同机同工具链）。

## v1.5.1 验证摘要（历史｜2026-12-29｜热词 / 上下文偏置）

最终 APK：`866,734` 字节，SHA-256 `c9a93c7cf5171674bc6cbde765962a577b70b362c6a776401e76b29cabc2dc6f`（versionCode 12，versionName 1.5.1，证书指纹同 1.1.x，可覆盖升级；权限仍为原来的 6 项，未新增权限）。

### A. 自动化测试与发布门禁

命令：`powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro`（环境变量提供签名密钥）→ **退出码 0**，关键输出：

```
PASS  requires marker: window.__tinyasrGetContext
PASS  requires marker: window.__tinyasrSetContext
PASS  requires marker: tinyasr_file_set_context
PASS  requires marker: tinyasr_session_set_context
PATCH_TEST_OK page_sha256=4e23fe22bc261c8c9c0072f0b244dff9e51c76a240710efeda1df6c68fb3b682 bytes=92748
PcmResamplerTest: passed=9 failed=0
ResumePlannerTest: passed=23 failed=0
QuotaPlannerTest: passed=8 failed=0
RecordingNamingTest: passed=30 failed=0
SubtitleTest: passed=40 failed=0
MANIFEST_CHECK_OK
JAVA_TESTS_OK
[English] last-transcription: state=done lang=en chars=97 timeline_segs=3
[English] context applied: {'kind': 'file', 'titleChars': 10, 'descriptionChars': 8, 'captionChars': 8, 'score': 2}
[Chinese] last-transcription: state=done lang=zh-Hans chars=38 timeline_segs=2
[Chinese] context applied: {'kind': 'file', 'titleChars': 10, 'descriptionChars': 8, 'captionChars': 8, 'score': 2}
[error-state] state=error error=Unable to decode audio data
[worker] start context: {'kind': 'session', 'titleChars': 10, 'descriptionChars': 8, 'captionChars': 8, 'score': 2}
[worker] replay context: {'kind': 'session', 'titleChars': 10, 'descriptionChars': 8, 'captionChars': 8, 'score': 2}
[context] cleared default: {'title': '', 'description': '', 'caption': '', 'score': 0}
E2E_OK
SHA-256: c9a93c7cf5171674bc6cbde765962a577b70b362c6a776401e76b29cabc2dc6f   (第 1 次构建)
SHA-256: c9a93c7cf5171674bc6cbde765962a577b70b362c6a776401e76b29cabc2dc6f   (第 2 次构建)
build\app-unsigned.apk: identical
build\app-with-dex.apk: identical
build\app-aligned.apk: identical
build\dex\classes.dex: identical
dist\TinyASR-Android-1.5.1.apk: identical
REPRODUCIBLE_OK
APK_CHECK_OK apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.5.1.apk size=866734 sha256=c9a93c7cf5171674bc6cbde765962a577b70b362c6a776401e76b29cabc2dc6f entries=32
CI_OK version=1.5.1 (12) apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.5.1.apk size=866734 sha256=c9a93c7cf5171674bc6cbde765962a577b70b362c6a776401e76b29cabc2dc6f e2e=ok repro=identical
```

- **JVM：110 项断言**（重采样 9 / 续传决策 23 / 缓存淘汰 8 / 录音命名 30 / 字幕格式化 40）+ `MANIFEST_CHECK_OK`。本轮没有新增纯 JVM 类，断言数与 v1.5.0 相同。
- **Web 补丁契约**：`test_web_patch.py` 必需标记 **35→39**（新增 `window.__tinyasrGetContext`、`window.__tinyasrSetContext`、`tinyasr_file_set_context`、`tinyasr_session_set_context`）+ 9 个禁止的上游英文残留；`node --check` 6 个脚本块；从上游生成两次字节一致并与仓库页面一致。页面 92,748 字节，SHA-256 `4e23fe22bc261c8c9c0072f0b244dff9e51c76a240710efeda1df6c68fb3b682`。
- **Chrome E2E（真实 WASM 引擎）**：
  - 通过页面 hook 设置上下文：`title='TinyASR 热词'`（10 字符）、`description='离线语音识别测试'`（8）、`caption='Hello 测试'`（8）、`score=2.0`；`ui-checks.contextHook=True`，`contextValue` 与设置一致。
  - 英文文件转写完成后 `window.__tinyasrLastContext = {kind:'file', titleChars:10, descriptionChars:8, captionChars:8, score:2}`；中文文件转写同样为 `kind:'file'` 且计数一致（真实 `tinyasr_file_set_context` 调用成功，识别结果保持 97 字 / 3 句与 38 字 / 2 句）。
  - 直接向 Worker 发送 `start`（`en-ru-uk.tzf`, lang=en, context=当前上下文）→ `window.__tinyasrLastContext.kind='session'` 且计数/强度一致；发送 `replay`（chunks=[], finish=true）→ 同样 `kind='session'`（真实 `tinyasr_session_set_context` 在两次 newSession 后调用）。
  - 清空：`__tinyasrSetContext(null)` 后 `__tinyasrGetContext()` 返回 `{title:'', description:'', caption:'', score:0}`（空上下文不启用偏置）。
  - 原有断言全部通过：中英文时间轴、点击回放、自动滚动、实时“识别中”行、录音时间轴 helper、`last-transcription` 完成状态、不可解码 WAV 的 `error` 状态。
- **APK 静态校验**：`APK_CHECK_OK` —— 包名/版本 1.5.1 (12)、targetSdk 35、精确 6 权限不变、`RecordingProvider` 属性不变、v2+v3 签名与证书 `b2f72800…65c7`、zipalign、无模型、32 条目、包内页面/模型清单/5 份文档与仓库一致、包内 CHANGELOG 当前版本行匹配 1.5.1/12。
- **可复现构建**：同一源码连续两次构建 5 个阶段与最终 APK 全部 identical（`REPRODUCIBLE_OK`）；最终 866,734 字节 / `c9a93c7c…`。

### B. 实现与数据流

- **原生设置**（`AppSettings.java`）：SharedPreferences `settings` 新增 `ctx_title`（上限 2,000）、`ctx_description`（10,000）、`ctx_caption`（10,000）、`ctx_score`（float，默认 1.5，允许 0.5–3.0）。保存/读取均 trim 与截断；越界强度回退 1.5；`clearRecognitionContext` 删除这 4 个键；`recognitionContextJson` 输出 `{title, description, caption, score}`。未新增任何权限。
- **设置界面**（`MainActivity.showRecognitionContextDialog`）：菜单新增“识别上下文（热词 / 术语）[· 已设置]”；对话框含本机处理说明、3 个多行输入框、强度输入框与“保存 / 清空已保存 / 取消”。强度为空/非数字/越界时提示且不关闭对话框；保存与清空均写诊断日志（仅字符数与强度）。
- **桥与页面**（`NativeBridge.getRecognitionContext` → `window.__tinyasrGetContext()`）：页面每次 start/replay/file 前通过 JS 桥实时读取本机设置，并把 `context` 放入 `worker.postMessage`。`__tinyasrSetContext(ctx)` 提供测试用覆盖值；无桥且无覆盖值时返回空上下文。
- **Worker**（`prepare_web_assets.py` 注入 `worker-src`）：`contextPtr`/`applyContext` 把字符串经 `cstr()` 写入 WASM 内存（空字段传 NULL），`score` 非正数传 0（引擎默认 1.5）；`start` 与 `replay` 在 `newSession()` 后、`file` 在 `tinyasr_file_new()` 后立即调用对应 `*_set_context`，并在 `finally` 释放临时字符串。应用后回传 `{type:"context", kind, titleChars, descriptionChars, captionChars, score}`；页面 `onWorker` 记录 `window.__tinyasrLastContext` 并通过 `__tinyasrLog` 写 `[context] engine applied; …`。WASM 二进制未改动。
- **日志与隐私**：日志只有字符数/强度/kind（如 `[ctx] page read recognition context; titleChars=18, descriptionChars=19, captionChars=13, score=2.0`、`[context] engine applied; kind=file, titleChars=18, descriptionChars=19, captionChars=13, score=2`），不记录上下文正文，也不写入录音文件或导出。

### C. 模拟器实测（Android 15 API 35、WebView 124、`-no-audio`、1080×2340、density 420）

1. **安装与版本**：`adb install -r dist\TinyASR-Android-1.5.1.apk`（覆盖旧 1.5.0）成功；启动日志 `TinyASR Android version=1.5.1 (12)`、`准备就绪`。
2. **菜单与对话框**：菜单显示“识别上下文（热词 / 术语）”（未设置无后缀）；打开后标题“识别上下文（热词 / 术语）”，含 4 段说明、3 个多行输入框（关键词 / 补充说明 / 相关文本）、强度输入框（预填 `1.5`）与按钮“清空已保存 / 取消 / 保存”，界面在 1080×2340 上完整可见。
3. **非法强度校验**：把强度改为 `9.0` 后点“保存”，对话框保持打开（未被关闭）——与应用校验 `0.5–3.0` 一致（提示 Toast 不进入 uiautomator 文本树）。
4. **保存**：用 adb 输入 ASCII 文本：关键词 `TinyASR alpha beta`（18 字符）、补充说明 `offline speech test`（19）、相关文本 `hello context`（13）、强度 `2.0`；点“保存”后对话框关闭，日志 `[ctx] recognition context saved; titleChars=18, descriptionChars=19, captionChars=13, score=2.0`；再次打开菜单显示 `识别上下文（热词 / 术语） · 已设置`。
5. **持久化**：强制停止并重启应用后菜单仍显示“已设置”，重新打开对话框 4 个字段值与保存时完全一致（`TinyASR alpha beta` / `offline speech test` / `hello context` / `2.0`）；覆盖安装后续构建（`adb install -r`）并重启后字段仍保留。
6. **文件转写实际生效**：用 `ACTION_SEND` 分享 `file:///data/data/com.tinyasr.mobile/files/tl_en.wav`（253,486 字节真实英文 TTS）到应用；日志依次出现
   - `[ctx] page read recognition context; titleChars=18, descriptionChars=19, captionChars=13, score=2.0`
   - `[context] engine applied; kind=file, titleChars=18, descriptionChars=19, captionChars=13, score=2`
   - `[page-status] 完成（English）：本机速度约为实时的 2.8 倍…`
   说明页面从原生设置读取的上下文经 Worker 传到了 WASM `tinyasr_file_set_context`，文件转写正常完成。
7. **清空**：重新打开对话框点“清空已保存”，对话框关闭，日志 `[ctx] recognition context cleared`；菜单项恢复为无“已设置”后缀。
8. **未在设备上执行**：真实麦克风录音的 `start` 路径与自动语言切换的 `replay` 路径（ATD 静音且无真实麦克风；由 Chrome E2E 直接向 Worker 发 `start`/`replay` 并在真实 WASM 上验证）；中文/Unicode 文本的设备端输入（设备对话框用 ASCII 字段验证，中文标题仅在 Chrome E2E 经页面 hook 验证）；识别准确率提升的人工样本对比（见 D）；输入框上限 2,000/10,000 字符的边界仅在代码层与读取逻辑保证（未在设备上粘贴超长文本）；设置界面在极小屏/大字体下的布局（默认字号验证）。

9. **最终构建复验**：安装最终 APK（`c9a93c7c…`）后启动，日志 `version=1.5.1 (12)`、`准备就绪`；应用内“版本更新信息”显示 `当前 1.5.1 (12)`；在“识别上下文”保存关键词 `final test`（10 字、强度默认 1.5）后分享导入 `tl_en.wav`，日志 `[ctx] page read recognition context; titleChars=10, descriptionChars=0, captionChars=0, score=1.5`、`[context] engine applied; kind=file, titleChars=10, descriptionChars=0, captionChars=0, score=1.5`、`完成（English）：本机速度约为实时的 3.6 倍…`。C 节第 2–7 项在中间构建 `b62f1052…` 上完成，该构建与最终构建的 Java 代码、页面（`4e23fe22…` / 92,748 字节）和权限完全相同，最终构建仅同步了包内 CHANGELOG / PRIVACY / CHANGES 文档。

### D. 已知限制与待验证

- **准确率收益未验证**：本版只保证“上下文保存/读取正确、三条路径都调用真实 WASM set_context、空上下文不启用、识别不崩溃/结果仍正常”。热词/术语偏置对真实语音（尤其专名、同音词）的准确率增益需按 `DEVICE-VALIDATION.md` D-C3 用 5–10 个专名样本人工对比（同一音频无上下文 vs 有上下文 score 1.5/2.0/2.5），模拟器与 E2E 不能量化收益。
- **生效时机**：上下文在会话/文件创建时应用；修改对下一次录音、语言切换重放、文件转写/重新转写生效，不改变正在进行的会话。
- **应用侧上限**：关键词 2,000 字符、补充说明与相关文本各 10,000 字符；偏置强度 0.5–3.0（非法输入被拒绝/读取时回退 1.5）；引擎会自动过滤单 BPE 片段常用词，不保证所有专名都能纠正。
- **隐私**：上下文仅保存在本机 SharedPreferences 并传给本机 WASM；不写入录音 `.json`、不导出、不上传；日志仅记录字符数与强度。
- **真机 39 项未执行**：本环境无实体设备，全部设备证据来自 Android 15 ATD 静音模拟器；真实麦克风、MediaPlayer 实际出声与路由、第三方应用接收分享、后台继续/通知、Android 8–9 回退、鸿蒙/卓易通原生回退及识别上下文真机行为均待实体设备确认（见 `DEVICE-VALIDATION.md`）。
- 其余限制同 v1.5.0：重新转写替换页面结果；版本上限 10、正文 200,000 字符、时间轴 4,000 条、超时 180 秒；多片段合并 SRT 固定 500 ms 间隔、不做静音对齐；单文件 SRT/VTT 仅当前片段；字幕文件分享依赖接收应用；离线内置更新日志；单线程 WASM；可复现构建仅同机同工具链验证。

## v1.5.0 验证摘要（历史｜2026-12-29｜语音记录工作台：转写版本、重新转写、批量字幕与字幕文件分享）

最终 APK：`858,542` 字节，SHA-256 `e25e10b44f70cd180f06fd98932c811c53036201ee2a31ac7b037ca5482722dd`（versionCode 11，versionName 1.5.0，证书指纹同 1.1.x，可覆盖升级；权限仍为原来的 6 项）。

### A. 自动化测试与发布门禁

命令：`powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro`（环境变量提供签名密钥）→ **退出码 0**，关键输出：

```
PATCH_TEST_OK page_sha256=c957b3c3d4618c520a3461711de605d69f6a65f22f92f6a3784b7f830f9f5ce5 bytes=90289
PcmResamplerTest: passed=9 failed=0
ResumePlannerTest: passed=23 failed=0
QuotaPlannerTest: passed=8 failed=0
RecordingNamingTest: passed=30 failed=0
SubtitleTest: passed=40 failed=0
MANIFEST_CHECK_OK
JAVA_TESTS_OK
[English] last-transcription: state=done lang=en chars=97 timeline_segs=3
[Chinese] last-transcription: state=done lang=zh-Hans chars=38 timeline_segs=2
[error-state] state=error error=Unable to decode audio data
E2E_OK
SHA-256: e25e10b44f70cd180f06fd98932c811c53036201ee2a31ac7b037ca5482722dd   (第 1 次构建)
SHA-256: e25e10b44f70cd180f06fd98932c811c53036201ee2a31ac7b037ca5482722dd   (第 2 次构建)
build\app-unsigned.apk: identical
build\app-with-dex.apk: identical
build\app-aligned.apk: identical
build\dex\classes.dex: identical
dist\TinyASR-Android-1.5.0.apk: identical
REPRODUCIBLE_OK
APK_CHECK_OK apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.5.0.apk size=858542 sha256=e25e10b44f70cd180f06fd98932c811c53036201ee2a31ac7b037ca5482722dd entries=32
CI_OK version=1.5.0 (11) apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.5.0.apk size=858542 sha256=e25e10b44f70cd180f06fd98932c811c53036201ee2a31ac7b037ca5482722dd e2e=ok repro=identical
```

- **JVM：110 项断言**（重采样 9 / 续传决策 23 / 缓存淘汰 8 / 录音命名 30 / 字幕格式化 40）+ `MANIFEST_CHECK_OK`。`SubtitleTest` 新增 `testMergeWithOffsets` **9 项**：结果条数保持、第二段起点 = 前段最后 end + 500 ms、首段不变、gap=0、跳过空段不移位、`null` 输入、单段不变、合并 SRT 连续编号与平移时间、合并 VTT 平移时间。
- **Chrome E2E**：既有时间轴断言（中英文分句、点击回放、自动滚动、实时“识别中”行、录音时间轴 helper）全部通过；v1.5.0 新增：
  - 英文文件转写完成：`__tinyasrGetLastTranscriptionEncoded()` 解析为 `state=done, lang=en, chars=97, timeline_segs=3`，正文等于页面纯文本、时间轴段落与句数等于 DOM；
  - 中文文件转写完成：`state=done, lang=zh-Hans, chars=38, timeline_segs=2`；
  - 不可解码的 `.wav`：`state=error, error=Unable to decode audio data`。
- **Web 补丁契约**：`test_web_patch.py` 35 个必需标记 + 9 个禁止的上游英文残留；有 Node 时 `node --check` 6 个脚本块；从上游生成两次字节一致并与仓库页面一致。页面 90,289 字节，SHA-256 `c957b3c3d4618c520a3461711de605d69f6a65f22f92f6a3784b7f830f9f5ce5`。
- **APK 静态校验**：`APK_CHECK_OK` —— 包名/版本 1.5.0 (11)、targetSdk 35、精确 6 权限不变、`RecordingProvider` 属性不变（manifest 未改，未新增权限）、v2+v3 签名与证书 `b2f72800…65c7`、zipalign、无模型（`.tzf/.gz/.onnx/.bin/.tpar`）、32 条目、14 个必需类（含 `RecordingStore$Revision` 内部类以外的类名检查不变）、包内页面/模型清单/5 份文档与仓库一致、包内 CHANGELOG 当前版本行匹配 1.5.0/11。
- **可复现构建**：同一源码连续两次构建，`app-unsigned.apk`、`app-with-dex.apk`、`app-aligned.apk`、`classes.dex` 与最终 APK 全部 identical（`REPRODUCIBLE_OK`）；最终 858,542 字节 / `e25e10b4…`。

### B. 数据格式核对（schema 2）

- 顶层仍保留 `transcript` 与 `segments`（当前版本镜像），新增 `schema: 2`、`current` 与 `revisions: [{id, createdAt, source, lang, transcript?, segments?}]`；`source` 为 `microphone`（保存时转写）或 `retranscribe`（重新转写）。
- 旧 schema 1（无 `revisions`）在内存中合成 1 个修订（`id="rev-0"`, `source="microphone"`, `createdAt=savedAt`），首次 `addRevision`/`setCurrentRevision`/`deleteOldRevisions` 写回 schema 2；无转写/无时间轴的静音录音不生成修订，也不写 `revisions`。
- 上限：最多 10 个修订（超出丢弃最旧）、单修订正文 200,000 字符、`segments` 4,000 条；元数据读取上限 12 MiB（避免多修订时被旧 512 KiB 截断）。
- 重命名只更新 `name`，不重建 JSON；`addRevision` 写入前转换旧格式，`current` 指向新版本。

### C. 模拟器实测（Android 15 API 35、WebView 124、`-no-audio`、1080×2340、`wm density 420`）

**测试数据**：把主机上真实英文语音 WAV（Windows TTS `Microsoft Zira Desktop.wav`，253,486 字节，约 7.9 s）`adb push` 并以 `rec-20261229-130000-en-8s.wav` 放入应用私有 `files/recordings/`；配套 `rec-20261229-130000-en-8s.json` 为**旧 schema 1**：`{"name":"Retranscribe_Test","lang":"en","durationSec":8,"savedAt":1766985000000,"transcript":"旧版本转写文本。","segments":[{"startMs":0,"endMs":1000,"text":"旧版本字幕。"}]}`。原有 `Timeline_Test`（22 s，注入 2 句）与静音 `rec-20261229-115411-en-26s` 保留。真机真实麦克风采集不在本环境（见 §D 与 `DEVICE-VALIDATION.md`）。

1. **安装/启动/版本**：`adb install -r dist\TinyASR-Android-1.5.0.apk` 成功；启动日志 `TinyASR Android version=1.5.0 (11)`、`准备就绪`；底部四按钮完整（复制转写 / 编辑·粘贴 / 时间轴 / 模型缓存）；“菜单 → 功能与更新 → 版本更新信息”标题与正文显示 `当前 1.5.0 (11)` 与 1.5.0 条目。
2. **录音库与旧数据兼容**：库列出 `Retranscribe_Test`（`含转写/时间轴`，无“版本数”后缀，因只有 1 个合成版本）、`rec-20261229-115411-en-26s`、`Timeline_Test`；打开 `Retranscribe_Test` 的操作列表含 `播放 / 时间轴`、`重新转写（WAV）`、`转写版本（1）`、`分享录音（WAV）`、`分享转写文本（.txt）`、`导出字幕（SRT / VTT）`、`导出到“音乐/TinyASR”`、`重命名`、`删除`；点“转写版本（1）”显示 `● 当前 · 12-29 13:10 · 录音时转写 · en · 8 字 · 1 句`（旧 JSON 的 `savedAt` 转为时间、顶层正文与 1 条时间轴合成 1 个版本）。
3. **重新转写成功路径**：点“重新转写（WAV）”→ 确认框（标题“重新转写该录音？”，正文说明将使用当前页面语言/模型设置、当前页面结果会被替换、保存为新版本并保留旧版本与音频）→ `开始重新转写` → 不可取消进度框“正在重新转写”。日志：`[rec] retranscription started; file=rec-20261229-130000-en-8s.wav, bytes=253486`；页面 `正在转写… 100%`、`完成（English）`；随后 `[rec] added revision rev-1798521687597 for rec-20261229-130000-en-8s.wav (source=retranscribe, lang=en, chars=97, segments=3, total=2)` 与 `[rec] retranscription saved: file=…, lang=en, chars=97, segments=3`。拉取 JSON：`schema:2`、`current:1`、`revisions` 长度 2（第 1 个 `source:"microphone"` 旧文本 8 字/1 句；第 2 个 `source:"retranscribe"` 正文 97 字符、3 条 segments：160–520 `Hello!`、1280–3880 `This is a test of offline speech recognition.`、4520–7200 `The quick brown fox jumps over the lazy dog.`），顶层 `transcript` 为新文本、`segments` 为 3 条；录音库列表该条显示 `· 2 个版本`。
4. **版本切换**：打开“转写版本（2）”，列表为 `● 当前 · 12-29 13:21 · 重新转写 · en · 97 字 · 3 句`、`○ 12-29 13:10 · 录音时转写 · en · 8 字 · 1 句`，另有 `删除旧版本（保留当前）`。点旧版本：日志 `[rec] switched revision for … -> 1/2`、`[rec] revision switched via UI; file=…, index=0/2`，库对话框重新打开；再打开版本列表点新版本：日志 `-> 2/2`。切回新版后拉取 JSON 为 `current:1`、顶层 `transcript` 97 字符、`segments` 3 条（旧版镜像的切换由同一 `mirrorCurrent` 代码路径完成；所有版本数据始终保留在 `revisions`）。
5. **重命名保留版本**：录音库 →“重命名”，在原名后追加 `R` 保存 → `Retranscribe_TestR`；日志 `renamed recording … -> Retranscribe_TestR`；拉取 JSON：`name` 已更新，`schema:2`、`current:1`、`revisions` 仍为 2（来源 `[microphone, retranscribe]`）、顶层 97 字符/3 条 segments 均未丢失。
6. **删除旧版本**：打开“转写版本（2）”→ `删除旧版本（保留当前）` → 确认框“将删除 1 个旧转写版本，仅保留当前版本。音频与其他录音不受影响。”→ `删除`；日志 `[rec] deleted old revisions for …; removed=1, kept=1`、`[rec] old revisions deleted via UI; … removed=1`；拉取 JSON：`revisions` 仅 1 项（`source:"retranscribe"`）、`current:0`、顶层 97 字符/3 条；库列表该条不再显示“2 个版本”。
7. **静音录音失败保护**：对无修订的 26 s 静音录音 `rec-20261229-115411-en-26s` 执行重新转写：页面很快“完成（English）”但无文字，日志 `[rec] retranscription produced no text; file=…, lang=en`；进度框关闭并弹出“重新转写失败 / 没有识别到文字（录音可能为静音，或模型未就绪）。旧版本未被修改。”；其 JSON 仍为 `{"name":"rec-20261229-115411-en-26s","lang":"en","durationSec":26,"savedAt":…}`（没有 `revisions`、未新增版本），之后录音库仍正常列出该条（无转写标记）。
8. **页面结果 → 时间轴菜单 → 批量字幕**：`adb shell am force-stop` 后用 `ACTION_SEND` 分享 `file:///data/data/com.tinyasr.mobile/files/tl_en.wav`（253,486 字节真实英文 TTS）启动；日志 `shared file copied`、`handed shared file to page`、`importing shared file`、`完成（English）`。底部“时间轴”菜单 6 项：复制带时间轴文本（全部片段）/ 导出 SRT（当前片段，3 句）/ 导出 VTT（当前片段，3 句）/ 分享字幕…（SRT / VTT 文本或文件）/ 导出全部片段字幕 ZIP（1 个片段）/ 导出合并字幕 SRT（按片段顺序累加）。
   - 导出 ZIP：日志 `[timeline] subtitle zip ok: tinyasr-20261229-132345-subtitles.zip (935 bytes, paragraphs=1, cues=3) -> 已导出字幕包：下载/TinyASR/tinyasr-20261229-132345-subtitles.zip`；`adb pull` 后 `zipfile` 检查条目为 `['part-01.srt', 'part-01.vtt', 'README.txt']`；`part-01.srt` 3 条 cue（`00:00:00,160 --> 00:00:00,520 Hello!` 等），`part-01.vtt` 以 `WEBVTT` 开头、时间戳用点号，`README.txt` 为 UTF-8 中文说明（片段数/句数/500 ms 合并说明）。
   - 导出合并 SRT：日志 `[timeline] merged subtitle ok: tinyasr-20261229-132355-merged.srt (197 bytes, cues=3, paragraphs=1) -> 已导出字幕：下载/TinyASR/tinyasr-20261229-132355-merged.srt`；拉取内容为 3 条连续编号 cue，时间与当前片段一致。设备上页面只有 1 个片段，多片段偏移合并由 JVM `testMergeWithOffsets` 覆盖（9 项断言），未在设备上实测多片段。
9. **字幕文件分享**：时间轴 → `分享字幕…` 列表 4 项（SRT 文本 / VTT 文本 / SRT 文件 / VTT 文件）；选“分享 SRT 字幕文件（.srt）”：日志 `[timeline] shared subtitle file: tinyasr-20261229-132417.srt (197 bytes, cues=3) path=/data/user/0/com.tinyasr.mobile/cache/subtitles/tinyasr-20261229-132417.srt`；`dumpsys activity` 显示 `com.android.intentresolver/.ChooserActivity` 被拉起（ATD 镜像无接收应用，界面显示 `No apps can perform this action.`）；`cache/subtitles/` 下文件 197 字节，内容为同一 3 条 cue 的 SRT。录音库 `Timeline_Test` 的动作含 `重新转写（WAV）`、`转写版本（1）`、`导出字幕（SRT / VTT）`；字幕菜单为 4 项（复制带时间轴文本 / 导出 SRT（2 句）/ 导出 VTT（2 句）/ 分享字幕…），分享子菜单 4 项显示正常（未逐项选择）。
10. **未在设备上执行**：真实麦克风录音后重新转写、重新转写期间切后台的完整流程、180 秒超时触发、损坏 WAV 在设备上的失败提示（由 E2E 覆盖页面 `error` 状态）、VTT 文件分享（本次选择 SRT 文件）、多片段 ZIP（≥2 个 part）与多片段合并时间轴在设备上的播放对齐、第三方应用实际接收字幕文件。`Timeline_Test` 等旧录音未重新执行为新版本（仅验证版本列表/菜单显示）。

### D. 已知限制（v1.5.0）

- **真机验证未执行**：本环境无实体设备；v1.5.0 全部设备证据来自 Android 15 ATD 静音模拟器（`-no-audio`），重新转写使用**预置的真实 TTS 英文 WAV 文件**而非真实麦克风采集。真实麦克风 → 重新转写 → 版本切换 → 分享的整链路、MediaPlayer 实际出声/路由、第三方应用接收分享、Android 8–9 导出回退、鸿蒙/卓易通原生回退等 **35 项**均列于 `DEVICE-VALIDATION.md`，状态为待验证。
- 重新转写会替换当前页面结果，使用当前页面语言/模型设置；正在录音时禁止重新转写；转写超时上限 180 秒，超时/静音/解码失败/保存失败均不修改旧版本。
- 每条录音最多 10 个转写版本、每版本正文 ≤200,000 字符、时间轴 ≤4,000 条；超出时丢弃最旧版本或截断；静音录音不生成版本。
- 单文件“导出 SRT/VTT 字幕”仍只导出当前片段；新增全部片段 ZIP（每片段 SRT+VTT+README）与合并 SRT（按片段顺序、固定 500 ms 间隔、不做静音对齐），合并仅针对页面时间轴且不写入音频文件。
- 字幕文件分享依赖设备已安装且声明可接收 `application/x-subrip` / `text/vtt` 的应用；ATD 模拟器无此类应用（仅系统选择器）。缓存字幕文件位于 `cache/subtitles/`（系统可清理），分享授权为临时只读授权。
- 相同边界同 v1.4.3：同一 Windows 机器/工具链下可复现构建；页面需 WebView ≥ 91（建议 110+）；推理为单线程 WASM；版本更新信息为离线内置；Android 8–9 回退路径与真机相关项未在实体设备验证。

## v1.4.3 验证摘要（历史｜2026-12-29｜发布工程、补丁契约、APK 校验与可复现构建）

最终 APK：`846,254` 字节，SHA-256 `014cbe66be17bf1410cc21f9eb879f71ec58dbc7cf9cde17cb21e3b26e646a47`（versionCode 10，versionName 1.4.3，证书指纹同 1.1.x，可覆盖升级）。本版应用代码与 1.4.2 相同，差异在构建/打包与工具脚本、文档。

### A. 一条命令的发布门禁（`tools/ci.ps1 -CheckRepro`）

执行：`powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro`（环境变量提供签名密钥）→ **退出码 0**，输出：

```
PATCH_TEST_OK page_sha256=80194fcf3b7887dc7081c4fe06427d70fff858805c6ca834234c1585f30438fa bytes=89092
PcmResamplerTest: passed=9 failed=0
ResumePlannerTest: passed=23 failed=0
QuotaPlannerTest: passed=8 failed=0
RecordingNamingTest: passed=30 failed=0
SubtitleTest: passed=31 failed=0
MANIFEST_CHECK_OK
JAVA_TESTS_OK
E2E_OK
SHA-256: 014cbe66be17bf1410cc21f9eb879f71ec58dbc7cf9cde17cb21e3b26e646a47   (第 1 次构建)
SHA-256: 014cbe66be17bf1410cc21f9eb879f71ec58dbc7cf9cde17cb21e3b26e646a47   (第 2 次构建)
build\app-unsigned.apk: identical
build\app-with-dex.apk: identical
build\app-aligned.apk: identical
build\dex\classes.dex: identical
dist\TinyASR-Android-1.4.3.apk: identical
REPRODUCIBLE_OK
APK_CHECK_OK apk=D:\codes\tinyasr-android\dist\TinyASR-Android-1.4.3.apk size=846254 sha256=014cbe66… entries=32
CI_OK version=1.4.3 (10) … e2e=ok repro=identical
```

各门禁明细：

| 门禁 | 工具 | 结果 |
|---|---|---|
| Web 补丁契约 | `tools/test_web_patch.py` | 从上游 `D:\codes\tinyasr\web` 生成两次，`index.html` 字节一致且与仓库 `assets/web/index.html`（89,092 字节）一致；33 个必需标记全部存在、9 个禁止的上游英文/旧按钮标记全部不存在；`node --check` 6 个脚本块通过；`PATCH_TEST_OK` |
| JVM 单测 + 模型清单 | `tools/run-java-tests.ps1` | 101 项断言（9+23+8+30+31）全过；`MANIFEST_CHECK_OK`；`JAVA_TESTS_OK` |
| 主机 E2E | `tools/e2e_web_test.py`（Chrome + 本地模型） | `E2E_OK`：英文 3 句/中文 2 句时间轴；点击第 2 句回放并高亮（1.77 s / 4.74 s）；自动滚动（英文 `scrollTop=106`、中文 `48`，当前句滚入 120 px 视口）；识别中行；录音时间轴 helper 3/2 条；页面未改动，与 v1.4.2 相同 |
| 可复现构建 | `build-apk.ps1` + `package_apk.py`，连续构建两次 | 5 个阶段（`app-unsigned.apk`、`app-with-dex.apk`、`app-aligned.apk`、`classes.dex`、最终 APK）哈希两次完全一致；最终 `014cbe66…` |
| APK 校验 | `tools/check_apk.py` | `APK_CHECK_OK`：32 条目、无模型文件；包名 `com.tinyasr.mobile`、versionCode 10、versionName 1.4.3、targetSdk 35；权限恰为 6 项（INTERNET、ACCESS_NETWORK_STATE、RECORD_AUDIO、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MICROPHONE、POST_NOTIFICATIONS）；`RecordingProvider`（`.RecordingProvider`、authority `com.tinyasr.mobile.files`、`grantUriPermissions=true`、未导出）；`apksigner` v2+v3=true、签名证书 `b2f72800…65c7`；`zipalign -c -p 4` 通过；14 个必需类在 `classes.dex`；包内页面/模型清单/5 份许可文档与仓库逐字节一致；包内 CHANGELOG 当前版本行 = 1.4.3 / 10 |

### B. 可复现构建：问题定位与修复

1. **实验（修复前，1.4.2 源码）**：连续两次 `build-apk.ps1 -VersionName 1.4.2 -VersionCode 9`：
   - `app-unsigned.apk` 两次相同（`3d0f8679…`）——`aapt2` 资源条目时间戳本来就是固定的 1980-01-01；
   - `classes.dex` 两次相同（`b1044a82…`）；
   - `app-with-dex.apk`、`app-aligned.apk` 与最终签名 APK **两次不同**。
2. **根因**：`tools/package_apk.py` 用 `zipfile.write(dex, "classes.dex")` 写入 DEX，ZIP 头取的是 `build/dex/classes.dex` 的当前 mtime（两次构建相差数秒）；`aapt2` / `d8` / `zipalign` 本身是确定性的。签名密钥为 RSA/SHA-384（PKCS#1 v1.5 确定性），所以不是签名随机性问题。
3. **修复**：`classes.dex` 改为固定时间戳 `(1980,1,1,0,0,0)` 的 `ZipInfo` 写入并设置稳定属性。
4. **修复后验证**：
   - 同一 1.4.2 源码连续两次构建：5 个阶段全部一致，最终签名 APK `a33a99b6390b829f2b059af62df1478e9b589b53fbfd44b9efe2805b5f2459ec`。该重建包已归档为 `dist/old/TinyASR-Android-1.4.2.apk`。
   - v1.4.3：`ci.ps1 -CheckRepro` 的两次构建 5 个阶段全部一致，最终 `014cbe66…`。
5. **边界**：只在当前同一台 Windows 机器、同一 JDK / Android SDK build-tools 35.0.0 / Python / PowerShell 5.1 环境下验证；未验证不同 OS/工具链；若改用 ECDSA/DSA 签名密钥，签名随机数可能使最终 APK 字节变化；`zipalign` 与 `apksigner` 的版本升级也可能影响字节，需要在 CI 中重新跑 `-CheckRepro` 记录结果。

### C. 真机验证状态（未执行）

- 当前环境**没有实体 Android / 鸿蒙设备**，本轮仍未进行真机测试；已新增 `DEVICE-VALIDATION.md`（30 项检查 + 记录模板），逐项覆盖真实麦克风（中/英文）、**真实语音录音→自动保存 `.json` 含 `transcript`/`segments`**、MediaPlayer 实际出声与扬声器/蓝牙/耳机路由、后台继续录音与通知、通知权限拒绝、分享到第三方应用真实接收、Android 8–9 导出回退、鸿蒙/卓易通原生回退、字体 200%/TalkBack 等；当前状态均标记“待验证”。
- v1.4.3 最终 APK 的模拟器冒烟（Android 15 / API 35 / WebView 124 / `-no-audio`）：`install -r` 成功；日志 `TinyASR Android version=1.4.3 (10)`、`准备就绪`；底部四按钮 `复制转写`（163,1838）/`编辑 / 粘贴`（436,1838）/`时间轴`（684,1838）/`模型缓存`（934,1838）；应用内“版本更新信息 · 当前 1.4.3 (10)”显示 `## 1.4.3 — 2026-12-29｜发布工程与验证门禁`。
- 应用 Java/页面/资源代码与 v1.4.2 相同（仅 `build-apk.ps1` 默认版本、`strings/resources` 未变；`prepare_web_assets.py` 仅新增 `--src/--out` 参数，生成页面字节不变），因此 v1.4.2 的全部模拟器功能实测证据（录音保存/内置播放/字幕导出分享/时间轴等）继续适用；本轮未重复运行这些功能用例。

### D. 本轮未覆盖 / 已知限制

- 托管 CI（GitHub Actions 等）、Linux runner、Android Gradle/Lint/SAST 未接入；`tools/ci.ps1` 为 Windows PowerShell 5.1 本地/自托管脚本，E2E 需 Chrome 与约 37 MB 模型文件，`test_web_patch.py` 需上游 `D:\codes\tinyasr\web`（缺失时退化为仅检查已提交页面并输出提示）。
- 真机 30 项全部待验证（见上）。
- 可复现性未跨机器/跨工具版本验证；ECDSA/DSA 密钥与 mtime 无关的其它非确定性来源（若未来引入）需重新评估。
- 构建脚本仍非跨平台；`package_apk.py` 不校验输入 ZIP 是否按稳定顺序排列（当前 `aapt2` 输出顺序稳定）。

### E. 归档说明（v1.4.2）

- v1.4.2 原始交付 APK（`108ed6b4…`）在修复前的可复现性实验中被重建覆盖，且因当时打包非确定性无法重现，已无法恢复；`dist/old/TinyASR-Android-1.4.2.apk`（连同 `.idsig`）为**同一 1.4.2 源码**在修复 `package_apk.py` 后重建的可复现版本（`a33a99b6…`，846,254 字节），功能相同。v1.4.2 的文档哈希记录保留作为原始交付凭证；当前交付与后续请使用 v1.4.3。


## v1.4.2 验证摘要（历史｜2026-12-29｜录音库内置播放器、时间轴联动与体验打磨）

最终 APK：`846,254` 字节，SHA-256 `108ed6b414dc4af3488bc281489c11d631c5073267787e22ee20b632cfbdd58d`（versionCode 9，证书指纹同 1.1.x，可覆盖升级）。

设备验证主要在中间构建 `f4138485…`（842,158 字节，versionCode 9）上进行；随后补充了“当前句切换”诊断日志、播放器准备失败时释放 `MediaPlayer`、以及把结果区自动滚动改为持续跟随当前句（页面 89,092 字节）。最终构建 `108ed6b4…` 重新验证了安装/版本、底部按钮、内置播放器（含 `active row` 日志、跳句、暂停）、后台暂停、内置 1.4.2 更新日志与全部静态检查；中间构建已被最终 APK 覆盖。

### A. 自动化测试（无需 Gradle / 设备）

命令：`powershell -File tools\run-java-tests.ps1` → `JAVA_TESTS_OK`（**101 项断言** + `MANIFEST_CHECK_OK`；本轮无新增纯 Java 逻辑，断言数与 1.4.1 相同：重采样 9 / 续传 23 / 淘汰 8 / 录音命名 30 / 字幕格式化 31）。

主机 E2E：`python tools\e2e_web_test.py` → `E2E_OK`。在原有时间轴断言（英文 3 句 / 中文 2 句；时间标签、句子属于转写、点击第 2 句后跳到 1.28 s / 4.32 s 所在句并高亮、识别中行、录音时间轴 helper 3/2 条）之外，**新增 v1.4.2 自动滚动断言**：

| 语言 | 自动滚动测试（`#out` 缩到 120 px 高后点击最后一句的时间标签） | 结果 |
|---|---|---|
| 英文 | 当前句 3（`00:04`）；`scrollTop` 0 → **106**；当前句在 `#out` 内 top=49.17 / bottom=103.86 px（viewport 120） | 当前句完整可见，通过 |
| 中文 | 当前句 2（`00:04`）；`scrollTop` 0 → **48**；top=49.48 / bottom=104.17 px | 当前句完整可见，通过 |

（首次测试时中文因 2 句且此前已点过同一句，旧的“仅在 active 改变时滚动”逻辑未触发；已改为每次 `timeupdate` 都检查当前句是否在可见区，修复后两种语言均通过。）

### B. 静态检查（最终 APK）

| 验证项 | 结果 |
|---|---|
| 签名 / 对齐 | `apksigner verify`：v2=true、v3=true（v1=false 为预期）；`zipalign -c -p 4` 通过 |
| 版本 | `aapt2 dump badging`：`versionCode='9'`、`versionName='1.4.2'`、`targetSdkVersion=35` |
| 权限 | 与 1.4.1 相同（`INTERNET`、`ACCESS_NETWORK_STATE`、`RECORD_AUDIO`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`）；**未新增权限** |
| APK 内容 | 32 条目；模型文件扫描为空；包内页面 89,092 字节，含“also after resizes or manual scrolls”自动滚动标记，与仓库源文件 SHA-256 一致 |
| 包内文档 | `assets/licenses/CHANGELOG.md` 含 `## 1.4.2` 且“当前版本：1.4.2（versionCode 9）”；`PRIVACY.md`、`CHANGES.md` 含 v1.4.2 修订 |
| 布局/资源 | `activity_main.xml` 含 `btn_timeline`；`strings.xml` 含“时间轴”；安装后 uiautomator 层次中四个底部按钮文本完整 |

### C. 设备实测（Android 15 / API 35，ATD，`-no-audio`，WebView 124）

| 验证项 | 结果与证据 |
|---|---|
| 最终 APK 启动 / 版本 | `install -r` 成功；日志 `TinyASR Android version=1.4.2 (9)`、`准备就绪`；“功能与更新 → 版本更新信息”显示“当前 1.4.2 (9)”，正文首条 `## 1.4.2 — 2026-12-29｜录音库内置播放器与体验打磨` |
| 底部四个按钮 | uiautomator（最终 APK）：`[Button] 复制转写 @163,1838`、`[Button] 编辑 / 粘贴 @436,1838`、`[Button] 时间轴 @684,1838`、`[Button] 模型缓存 @934,1838`；文本完整、同一行；空结果点“时间轴”：日志 `[timeline] timeline menu; paragraphs=0, segments=0` |
| 录音库操作 | `Timeline_Test`（`rec-20261229-112631-en-22s.wav`，706,604 字节，真实时长 22,080 ms，注入 2 条测试 segments）操作列表：`播放 / 时间轴`、`分享录音（WAV）`、`分享转写文本（.txt）`、`导出字幕（SRT / VTT）`、`导出到“音乐/TinyASR”`、`重命名`、`删除` |
| 内置播放器打开 | 日志 `[rec] player opened; file=rec-20261229-112631-en-22s.wav, segments=2, durationMs=22080, via=MediaPlayer` → `player playing at 0 ms` → `player active row=0`；对话框：标题“播放 · Timeline_Test”，位置“00:00 / 00:22”，按钮“暂停”，提示“时间轴 · 共 2 句，点击句子从该处播放”，两行 `00:00 – 00:01  旧录音字幕测试。`、`00:01 – 00:03  Second cue & <test>.`，按钮“关闭” |
| 完整播放 | 开始 12:18:52 → `player completed` 12:19:14（约 22.3 s，与 22,080 ms 相符）；随后对话框显示 `00:22 / 00:22`、按钮变为“重新播放” |
| 句子跳转与高亮 | 点第 2 行：日志 `player active row=1`、`player seek row=1 at=1500 ms; playing=true`（0.7 s 后自动从第 1 句切到第 2 句）；约 0.9 s 后暂停：`player paused at 2358 ms`；对话框“00:02 / 00:22”、按钮“播放”；中间构建另验证续播：`player paused at 2572 ms` → 点播放 `player playing at 2573 ms` → `player paused at 3562 ms`、显示“00:03 / 00:22” |
| 切后台暂停 / 返回 | 播放中点 HOME：日志 `player paused at 734 ms`；回到应用后对话框仍在，显示“00:00 / 00:22”、按钮“播放”（未在后台继续播放） |
| 关闭释放 | 点“关闭”/返回：日志 `player closed: rec-20261229-112631-en-22s.wav`，回到主界面（“复制转写”可见）；`onDestroy` 也调用 `releasePlayer()` |
| 旧版无时间轴录音 | `rec-20261229-115411-en-26s`（841,772 字节，真实时长 26,304 ms，`segments=0`）：日志 `player opened; … segments=0, durationMs=26304, via=MediaPlayer`；完整播放至 `player completed`（约 26.3 s）；对话框显示“00:26 / 00:26”、“重新播放”、说明“该录音没有保存时间轴（旧版本录音，或录音时没有转写文本）。仍可播放、暂停与拖动进度；有转写后保存的新录音会在此显示逐句时间轴。” |
| 字幕分享（页面） | 用真实英文 TTS 再次分享导入转写（97 字，6.7× 实时），底部“时间轴”→ 对话框“转写时间轴 · 3 句”，5 项：复制带时间轴文本（全部片段）/ 导出 SRT（当前片段，3 句）/ 导出 VTT（当前片段，3 句）/ 分享 SRT 字幕文本（当前片段）/ 分享 VTT 字幕文本（当前片段）；点“分享 SRT”：日志 `[timeline] shared subtitle text: tinyasr-20261229-122129.srt (197 bytes, cues=3)`，系统 chooser 被拉起（`mLastPausedActivity: ChooserActivityLauncher`） |
| 字幕分享（录音库） | `Timeline_Test` → “导出字幕（SRT / VTT）”→ 对话框“字幕 · Timeline_Test”，5 项；点“分享 VTT”：日志 `[timeline] shared subtitle text: Timeline_Test.vtt (126 bytes, cues=2)`，系统 chooser 被拉起；ATD 无第三方文本应用，由系统自动交给 Bluetooth |
| 自动滚动（设备） | 说明：模拟器无窗口/截图全黑，自动滚动由 Chrome E2E 用 120 px 视口验证（见 A 节）；设备端验证了时间轴显示、回放、跳句与高亮日志 |

### D. 本轮未覆盖 / 已知限制（v1.4.2）

- 模拟器 `-no-audio` 没有实际声音输出：设备端验证的是 `MediaPlayer` 的真实时长、位置推进、跳句 seek、暂停/续播、完成与释放；**实际听感与真机音频路由（外放/蓝牙/耳机）未验证**。
- 内置播放器只播放应用保存的本地 16 kHz 单声道 PCM WAV；不支持后台/锁屏播放（切后台按设计自动暂停）；不提供倍速、循环或波形。
- 分享字幕是**纯文本**（`EXTRA_TEXT`，主题含文件名），不是 `.srt/.vtt` 文件附件；接收端的实际粘贴/使用方式取决于所选应用（ATD 上只能交给 Bluetooth，未验证第三方接收）。
- 录音库播放与字幕时间轴用注入的 `segments` 验证；真实语音文件的时间轴与字幕导出在 v1.4.1 已用 TTS 文件验证；**真机“真实麦克风录音→时间轴→保存→内置播放”整链路仍未在实体机验证**（模拟器麦克风静音）。
- 底部栏增加第 4 个按钮后，各按钮仍为单行完整文本（uiautomator 验证）；未在极小屏（<360 dp 宽）实机测试文字是否被压缩。
- Android 8–9 的导出回退路径、4,000 条 `segments` 上限、多片段仅导出当前片段字幕等限制与 v1.4.1 相同。


## v1.4.1 验证摘要（历史｜2026-12-29｜转写时间轴与字幕导出）

最终 APK：`838,062` 字节，SHA-256 `345ff09b71c5620cefe2b21af80f663fd6b7a94b737bc8d3fd5a0d5a5efccd98`（versionCode 8，证书指纹同 1.1.x，可覆盖升级）。

设备功能测试在中间构建 `fd199cc8…`（833,966 字节，versionCode 8，代码与页面与最终版相同，包内文档仍为 1.4.0）上进行；最终构建 `345ff09b…` 仅同步了包内 `CHANGELOG.md`/`CHANGES.md`/`PRIVACY.md`，重新安装后验证了版本号、空时间轴提示与内置 1.4.1 更新日志。中间构建已被最终 APK 覆盖，不单独保留。

### A. 自动化测试（无需 Gradle / 设备）

命令：`powershell -File tools\run-java-tests.ps1` → `JAVA_TESTS_OK`（**101 项断言** + `MANIFEST_CHECK_OK`）

| 套件 | 断言数 | 覆盖内容 |
|---|---:|---|
| `PcmResamplerTest` | 9 | 16 kHz 直通、48k/44.1k/32k 重采样长度、直流幅度、流式分块 == 整块、静音保持、无 NaN/Inf |
| `ResumePlannerTest` | 23 | 200/206/416/429/4xx 分支、ETag 缺失、长度不匹配、完整 `.part` 复用 |
| `QuotaPlannerTest` | 8 | 上限 0/未超限、LRU 顺序、必需组件与在途下载保护、够用即停、只剩必需组件不崩溃 |
| `RecordingNamingTest` | 30 | 文件命名、语种/显示名净化、时长格式化与解析、`rec-*.wav` 判定、大小格式化 |
| `SubtitleTest`（v1.4.1 新增） | **31** | `clock()`（0/59.999s/60s/61.5s/负值/1h02m03s）、`clockEnd()` 同秒结束标签进位、`srtTime()`（0/61.5s/1h02m03.004s/负值）、`vttTime()` 点号毫秒、Segment 结束 ≤ 开始抬升到 +300 ms、负起点归零、null 文本；`taggedText()` 起止标签/多行折叠/跳过空句/空列表；`toSrt()` 完整结构、编号从 1 连续（空句跳过）、多行保留且去空行、`& < >` 保持原样、空输入为空；`toVtt()` `WEBVTT` 头、点号时间、`&amp; &lt; &gt;` 转义、空输入/全空句为空 |
| `check_manifest.py` | 4 类校验 | 41 条与 `AllowedModels.FILES` 一一对应、size>0、sha256 64 位小写 hex、revision 一致 |

主机 E2E（v1.4.1 时间轴回归）：`python tools\e2e_web_test.py` → `E2E_OK`。原 UI 检查（重复标题隐藏、CSP、中文模型名、录音状态条、`charCount`、分享导入钩子、麦克风按钮 ≥48dp、两列布局）全部通过；新增 `timelineHook` 为 true。逐语种时间轴断言：

| 语言 | 转写 | 时间轴结果 | 点击第 2 句时间标签 | 识别中行 | 录音时间轴 helper |
|---|---|---|---|---|---|
| 英文（TTS 97 字） | 97 字，字数显示 97 | 3 句：`00:00 → 00:01` Hello!；`00:01 → 00:03` This is a test of offline speech recognition.；`00:04 → 00:07` The quick brown fox jumps over the lazy dog.；标题栏“片段 1 / 00:00 – 00:07 · 3 句” | 播放到 1.723 s，高亮当前句 data-s=1.28（第 2 句），当前词 1 个 | “识别中实时预览▍”，清空后消失 | 3 条 cue，均含 startMs/endMs/text |
| 中文（TTS 38 字） | 38 字，字数显示 38 | 2 句：`00:00 → 00:03` 你好，这是一个离线语音识别测试。；`00:04 → 00:09` 今天天气很好，我们一起来测试语音转文字功能。；标题栏“片段 1 / 00:00 – 00:09 · 2 句” | 播放到 4.768 s，高亮当前句 data-s=4.32（第 2 句），当前词 1 个 | 同上 | 2 条 cue |

补充断言：每句文字是纯文本转写的子串；`__tinyasrTimelineData().segmentCount == DOM 行数`、`paragraphs == 1`；时间标签符合 `mm:ss → mm:ss`；结果标题含“时间轴”；`#out` 不再显示空提示；点击后 `#player` 处于播放状态且高亮行与 `data-s` 对应；`openW/tail` 设置后出现 `.tl-live`、清空后消失；`__tinyasrGetPlainText()` 仍返回与 1.4.0 相同的纯文本。

### B. 静态检查（最终 APK）

| 验证项 | 结果 |
|---|---|
| 签名 / 对齐 | `apksigner verify`：v2=true、v3=true（v1=false 为预期）；`zipalign -c -p 4` 通过 |
| 版本 | `aapt2 dump badging`：`versionCode='8'`、`versionName='1.4.1'`、`targetSdkVersion=35` |
| 权限 | 与 1.4.0 相同（`INTERNET`、`ACCESS_NETWORK_STATE`、`RECORD_AUDIO`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`）；**未新增权限** |
| APK 内容 | 32 条目；模型文件扫描为空；`classes.dex` 含 `SubtitleFormatter`、`RecordingStore`、`RecordingProvider` |
| 包内文档 / 页面 | `assets/licenses/CHANGELOG.md` 含 `## 1.4.1` 且“当前版本：1.4.1（versionCode 8）”；`PRIVACY.md`/`CHANGES.md` 含 v1.4.1 修订；`assets/web/index.html` **88,605 字节**，含 `__tinyasrGetTimelineEncoded`/`__tinyasrRecordingTimelineEncoded`/`tlSegments`/`tl-live-wrap` 等，与仓库源文件 SHA-256 一致 |
| 设备清单 | 沿用 1.4.0 的 `RecordingProvider`（`com.tinyasr.mobile.files`，`exported=false`，`grantUriPermissions=true`）；本次未改动 Manifest |

### C. 设备实测（Android 15 / API 35，ATD，`-no-audio`，WebView 124）

为在静音模拟器上得到真实转写，本轮用主机 SAPI 合成的英文 TTS WAV（`Microsoft Zira Desktop.wav`，253,486 字节，与 E2E 同一段文本）通过 `ACTION_SEND` 分享导入（`file:///data/data/com.tinyasr.mobile/files/tl_en.wav`，测试前用 root 复制并 chown 为应用 uid；仅测试装置使用，不涉及产品代码改动）。系统 MediaStore URI 在 `am start` 未携带 ClipData 授权时被拒（`SecurityException`），属于 `am` 测试命令的限制；真实分享方会通过 ClipData 授权。日志显示共享文件被复制到应用私有缓存并交给页面，自动检测 English（72%）后转写完成（约 3.3× 实时）。

| 验证项 | 结果与证据 |
|---|---|
| 最终 APK 启动 / 版本 | `install -r` 成功；日志 `TinyASR Android version=1.4.1 (8)`、`准备就绪`；菜单含“转写时间轴（复制带时间 / 导出 SRT、VTT）”；空结果时点击：日志 `[timeline] timeline menu; paragraphs=0, segments=0`，提示“还没有可导出的转写时间轴…” |
| 最终 APK 内置更新日志 | “功能与更新 → 版本更新信息”标题“当前 1.4.1 (8)”，正文首条 `## 1.4.1 — 2026-12-29｜转写时间轴与字幕导出` |
| WebView 时间轴显示（真实英文转写） | 导入并转写后 UI dump 含：`时间轴 · 点击时间回放`、`00:00 – 00:07 · 3 句`、`从 00:00 播放`/`从 00:01 播放`/`从 00:04 播放`、`Hello!`、`This is a test of offline speech recognition.`、`The quick brown fox jumps over the lazy dog.`；转写前后状态日志：`正在解码 tl_en.wav…` → `检测到 English（72%）…` → `正在转写… 100%` → `完成（English）：本机速度约为实时的 3.3 倍…`；结果字数 97 |
| “转写时间轴”菜单 | 打开后日志 `[timeline] timeline menu; paragraphs=1, segments=3`；对话框标题“转写时间轴 · 3 句”，列表项：“复制带时间轴文本（全部片段）”“导出 SRT 字幕（当前片段，3 句）”“导出 VTT 字幕（当前片段，3 句）” |
| 导出 SRT | 日志 `[timeline] subtitle export ok: tinyasr-20261229-115131.srt (197 bytes, cues=3) -> 已导出字幕：下载/TinyASR/tinyasr-20261229-115131.srt`；`/sdcard/Download/TinyASR/tinyasr-20261229-115131.srt` 197 字节；内容：`1 / 00:00:00,160 --> 00:00:00,520 / Hello!`、`2 / 00:00:01,280 --> 00:00:03,880 / This is a test of offline speech recognition.`、`3 / 00:00:04,520 --> 00:00:07,200 / The quick brown fox jumps over the lazy dog.`（结构与时间戳正确） |
| 导出 VTT | 日志 `subtitle export ok: tinyasr-20261229-115158.vtt (199 bytes, cues=3)`；文件 199 字节；内容以 `WEBVTT` 开头，三条 cue 使用 `00:00:00.160 --> 00:00:00.520` 等点号毫秒时间，文字与 SRT 一致 |
| 复制带时间轴文本 | 日志 `[ui] copied 带时间轴文本 to clipboard (145 chars)` + `[timeline] copied timed text; paragraphs=1, segments=3`；打开“编辑 / 粘贴”点“粘贴”，编辑框由原 97 字变为 242 字（97+145），末尾三行内容为 `[00:00 - 00:01] Hello!`、`[00:01 - 00:03] This is a test of offline speech recognition.`、`[00:04 - 00:07] The quick brown fox jumps over the lazy dog.`（首行因光标在原文末尾与原文同一行，后两行以 `[` 开头；总长度一致，证明剪贴板内容完整） |
| 录音库字幕（注入测试 segments） | 向既有录音 `rec-20261229-112631-en-22s.json`（WAV 706,604 字节）注入 `segments`：`0–1200 ms 旧录音字幕测试。`、`1500–3200 ms Second cue & <test>.`（测试专用数据）。重启后录音列表显示 `rec-20261229-112631-en-22s · 0:22 · 690 KiB · en · 含转写/时间轴`；操作菜单 7 项（播放/分享 WAV/分享转写文本/导出字幕/导出到音乐/重命名/删除）；“导出字幕（SRT / VTT）”→ 对话框标题“字幕 · rec-…”，导出 SRT 日志 `subtitle export ok: rec-20261229-112631-en-22s.srt (112 bytes, cues=2)`；文件 112 字节，内容两条 cue，时间 `00:00:00,000 --> 00:00:01,200` 与 `00:00:01,500 --> 00:00:03,200`，SRT 中 `& < >` 保持原样，中文正确 |
| 录音重命名保留时间轴 | 重命名为 `Timeline_Test`：日志 `renamed recording … -> Timeline_Test`；`.json` 中 `name` 更新且 `segments` 原样保留；录音列表显示 `Timeline_Test · 0:22 · 690 KiB · en · 含转写/时间轴` |
| 新保存路径（静音自动保存） | 录音 26 秒静音，自动保存日志 `wav prep requested for 420864 samples (26 s, en)` → `wav prepared: 841772 bytes` → `recording saved: rec-20261229-115411-en-26s.wav (841772 bytes)`；同名 `.json` 90 字节（无 `transcript`、无 `segments`），列表显示该录音；说明新增的 `currentTimelineJsonOrNull()` 在无转写时返回 null，保存流程无异常 |
| 旧录音（无 segments） | 录音库对没有 `segments` 的条目只显示“含转写”（或普通信息），不显示“导出字幕”操作；与 1.4.0 数据兼容 |

### D. 本轮未覆盖 / 已知限制（v1.4.1）

- 模拟器麦克风为静音（采集峰值约 7），**实体机“真实语音录音 → 带时间轴转写 → 自动保存录音并在 `.json` 写入 segments”整链路未验证**：页面时间轴在设备上用真实 TTS 文件转写验证；“当前录音时间轴 helper”在 Chrome E2E 中通过注入 `recAudio` 验证；录音库字幕导出在设备上用注入的 `segments` 验证；三者组合的真实麦克风场景仍需真机确认。
- 模拟器 `-no-audio` 且 ATD 无媒体播放器：设备端未实际播放音频，时间标签点击回放/高亮/词级高亮由主机 Chrome E2E 验证；设备端验证了时间轴显示、对话框、导出内容与复制文本。
- 多片段时 SRT/VTT 仅导出当前片段（最后一段/最后一条录音）；“复制带时间轴文本”包含全部片段，各片段从 00:00 重新计时；“对已保存录音重新转写”与多轮转写历史仍不在范围（台账 N-07）。
- 每个录音的 `segments` 最多保存 4,000 条（超出部分不写入 `.json`；页面与本次导出不受此限制）。
- Android 8–9 的字幕导出回退路径（应用专属外部 `Download/TinyASR/`）与录音导出回退路径均未在设备验证（测试机 Android 15）。
- 字幕导出文件写入公共“下载/TinyASR/”；若同名文件已存在，MediaStore 会自动改名（`(1)` 等），应用不会覆盖旧字幕；应用删除录音不会删除已导出的字幕文件。


## v1.4.0 验证摘要（历史｜2026-12-29｜录音文件管理）

最终 APK：`825,774` 字节，SHA-256 `0f26bc36c45cf3d07df53c1487747fd9d8669b9ab8a2d6237e04ccfa3cbcced1`（versionCode 7，证书指纹同 1.1.x，可覆盖升级）。

设备功能验证先后在中间构建 `5d918267…`（825,842 字节，保存/库/重命名）、`f2c4dcc7…`（825,774 字节，修复设置对话框后：自动保存/裁剪/清理/转写分享）与最终构建 `0f26bc36…`（导出与内置更新日志）上进行；最终 APK 重新跑过静态检查、安装启动与导出验证。中间 APK 均已被最终 APK 覆盖，不单独保留。

### A. 自动化测试（无需 Gradle / 设备）

命令：`powershell -File tools\run-java-tests.ps1` → `JAVA_TESTS_OK`（70 项断言 + `MANIFEST_CHECK_OK`）

| 套件 | 断言数 | 覆盖内容 |
|---|---:|---|
| `PcmResamplerTest` | 9 | 16 kHz 直通、48k/44.1k/32k 重采样长度、直流幅度、流式分块 == 整块、静音保持、无 NaN/Inf |
| `ResumePlannerTest` | 23 | 200/206/416/429/4xx 分支、ETag 缺失、长度不匹配、完整 `.part` 复用 |
| `QuotaPlannerTest` | 8 | 上限 0/未超限、LRU 顺序、必需组件与在途下载保护、够用即停、只剩必需组件不崩溃 |
| `RecordingNamingTest` | **30**（v1.4.0 新增） | 文件名 `rec-yyyyMMdd-HHmmss[-lang]-<dur>s.wav`（有/无语种、非法字符去除、路径分隔符不进入文件名）、`sanitizeLang`（`zh-Hans` 保留、`zh.Hans`→`zhHans`）、`sanitizeDisplayName`（去 `/`、`\`、控制字符，中文保留）、时长 `m:ss`/`h:mm:ss`、超长时长、负数归零、从文件名解析秒数、`.wav`→`.json`、`rec-*.wav` 判定与 `.json` 排除、大小 `B/KiB/MiB` |
| `check_manifest.py` | 4 类校验 | 41 条与 `AllowedModels.FILES` 一一对应、size>0、sha256 为 64 位小写 hex、revision 与 `WebAssetServer.HF_REVISION` 一致 |

主机 E2E（v1.4.0 页面回归）：`python tools\e2e_web_test.py` → `E2E_OK`。页面 UI 检查 `h1Display=none`、`subDisplay=none`、`csp=true`、中文模型名、`recState/recTime/recLevel`、`charCount='0 字'`、`shareHook=true`、`micHeight=56`、`barColumns='409px 409px'`；英文 TTS 转写 97 字，中文 TTS 转写 38 字。E2E 使用最终 APK 内同一份 `assets/web`（解包对比与源文件一致）。

### B. 静态检查（最终 APK）

| 验证项 | 结果 |
|---|---|
| 签名 / 对齐 | `apksigner verify`：v2=true、v3=true（v1=false 为预期）；`zipalign -c -p 4` 通过 |
| 版本 | `aapt2 dump badging`：`versionCode='7'`、`versionName='1.4.0'`、`targetSdkVersion=35` |
| 权限 | 与 1.3.0 相同：`INTERNET`、`ACCESS_NETWORK_STATE`、`RECORD_AUDIO`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`；**未新增存储权限** |
| APK 内容 | 32 条目；模型文件（`.tzf/.gz/.onnx/.bin/.tpar`）扫描为空；`classes.dex` 含 `RecordingNaming`、`RecordingStore`、`RecordingProvider` |
| Manifest | `provider android:name=".RecordingProvider"`，`authorities="com.tinyasr.mobile.files"`，`exported=false`，`grantUriPermissions=true`（`aapt2 dump xmltree` 验证） |
| 包内文档 / 页面 | `assets/licenses/CHANGELOG.md` 含 `## 1.4.0` 且“当前版本：1.4.0（versionCode 7）”；`PRIVACY.md`/`CHANGES.md` 含 v1.4.0 修订；`assets/web/index.html` 77,984 字节，含 `__tinyasrRecordingMeta`/`__tinyasrStartWavPrep`/`__tinyasrWavStatus`/`__tinyasrWavChunk`/`__tinyasrClearWav`/`onRecordingStopped`；与源文件 SHA-256 一致 |

### C. 设备实测（Android 15 / API 35，ATD，`-no-audio`，WebView 124）

| 验证项 | 结果与证据 |
|---|---|
| 启动 / 版本 | 中间构建与最终构建均安装成功（覆盖安装）；日志 `TinyASR Android version=1.4.0 (7)`、`准备就绪`；最终构建应用内“功能与更新 → 版本更新信息”标题为“当前 1.4.0 (7)”，正文首条为 `## 1.4.0 — 2026-12-29｜录音文件管理` |
| 默认不自动保存 | 录音 2 s 后停止：日志 `[rec] recording finished; auto-save is off`，`files/recordings/` 无文件 |
| 保存为 WAV | 空录音库点“保存本次录音”：`wav prep requested for 34560 samples (2 s, en)` → `wav prepared: 69164 bytes` → `recording saved: rec-20261229-111519-en-2s.wav (69164 bytes)`；`wave` 模块验证：单声道、16 kHz、16-bit、34,560 帧、2.16 s、峰值 7（静音预期）；`.json` 88 字节：`name/lang/durationSec/savedAt`（无转写时不写 transcript） |
| 录音库列表 / 动作 | `录音文件（1）`，条目 `rec-20261229-111519-en-2s` / `0:02 · 68 KiB · en`；点击后 7 个动作齐全：播放、分享录音（WAV）、分享转写文本（.txt）、导出到“音乐/TinyASR”、重命名、删除、返回 |
| 重命名 | 输入 `Meeting_Test_1`：日志 `renamed recording rec-20261229-111519-en-2s.wav -> Meeting_Test_1`；`.json` 的 `name` 更新，磁盘 WAV 文件名保持原始 `rec-*.wav`（设计如此），库显示新名称 |
| 导出（API 29+ MediaStore） | 中间构建：`/sdcard/Music/TinyASR/Meeting_Test_1.wav`，69,164 字节；最终构建：`/sdcard/Music/TinyASR/rec-20261229-112631-en-22s.wav`，706,604 字节，设备端 SHA-256 与源 WAV 一致（`abefbda4…f847`） |
| 分享 WAV | 系统分享面板显示“Sharing 1 file / rec-20261229-111519-en-2s.wav / TinyASR 语音转写 / Bluetooth”；日志 `[rec] share recording … transcript=false`。中间构建的分享意图无 `ClipData`（Chooser 预览告警）；最终代码已补 `ClipData`（.txt 分享的 Chooser 日志显示 `clip={text/uri-list hasLabel(26)}`） |
| 分享转写文本（.txt） | 静音无法产生真实转写，故测试时向 `.json` 注入合成 `transcript`（仅测试数据）：库条目显示 `· 含转写`；日志 `share recording … transcript=true`；生成 `<wav>.txt` 33 字节，内容 `Synthetic transcript for UI test.`；Chooser 日志 `START … act=android.intent.action.SEND typ=text/plain … clip={text/uri-list hasLabel(26)}`，ATD 上仅 Bluetooth 可接收，系统自动启动 Bluetooth 分享 |
| 删除 | 动作 → 确认框“删除录音？”→ 删除：日志 `deleted recording rec-20261229-112328-en-1s.wav (44676 bytes freed)`（44,588 WAV + 88 JSON），目录清空；修复前曾记录 `(0 bytes freed)` |
| 设置对话框（修复后） | “菜单 → 录制与后台设置 → 录音文件设置”显示四个可点选项：自动保存：关/开、保留条数：100 条、立即保存本次录音、打开录音文件列表；点“自动保存”后日志 `auto-save recording = true` 且对话框重开显示“开”；“保留条数”单选项 10/50/100/300/不限制，选“保留 10 条”日志 `recording keep count = 10` 并自动回到设置显示“保留条数：10 条” |
| 自动保存 | 开启后录音并停止：日志 `recording finished; auto-save is on -> saving` → `wav prep requested for 22272 samples (1 s, en)` → `wav prepared: 44588 bytes` → `recording saved: rec-20261229-112328-en-1s.wav (44588 bytes)`；目录出现 WAV+JSON，库自动打开并显示 1 条 |
| 重启持久化 | `am force-stop` 后重新启动 →“录音文件（1）”仍列出已保存录音；删除/列表数据来自 `files/recordings/` |
| 保留条数裁剪 | 保留条数设为 10；另放置 10 条旧录音（测试用 4 字节 WAV + 58 字节 JSON，文件名 `rec-20261101-00000N-en-1s` 且 mtime 为 2026-11-01）后自动保存一段 22 s 录音（706,604 字节）：日志 `deleted recording rec-20261101-000000-en-1s.wav (62 bytes freed)`、`pruned 1 old recording(s); keeping newest 10`、`recording library opened; files=10, totalBytes=706640`（706,604 + 9×4）；库显示“录音文件（10）”最新一条在最前 |
| 清理全部 | “清理 → 删除全部录音”：日志逐条 `deleted recording … (62 bytes freed)`，随后 `recording library opened; files=0, totalBytes=0`；目录为空；再次进入为空库提示 |
| 合成转写保存字段 | 注入仅用于验证 `.json` 的 transcript 读取、“含转写”标记与 `.txt` 分享；真实转写文本随录音保存的链路未在设备上验证（模拟器麦克风为静音） |

> 说明：`-no-audio` 模拟器采集到的是静音，设备侧验证的是录音状态机、WAV 编码/分片传输/字节校验、文件与元数据读写、列表/设置/分享/导出/删除/清理；真实语音转写由主机 Chrome E2E 覆盖。ATD 无媒体播放器，“播放”动作未做实际播放验证（失败时会提示改用导出/其他应用打开）。

### D. 本轮发现并修复的问题

1. **“录音文件设置”选项不可见**：`AlertDialog.Builder` 同时调用 `setMessage` 与 `setItems`，Android 只显示 message，四项设置（自动保存/保留条数/立即保存/打开列表）不在界面上。已改为自定义垂直按钮列表（`setView`），设备复测四个按钮均可点、状态实时刷新。
2. **删除日志显示 `0 bytes freed`**：原先在删除后才读 `File.length()`；改为删除前统计 WAV + JSON + `.txt` 字节数，复测为 44,676。
3. **分享预览缺少 `ClipData`**：系统分享面板提示无法读取预览；已加 `ClipData.newRawUri(displayName, uri)` 与 `FLAG_GRANT_READ_URI_PERMISSION`。
4. **Android 8–9 导出无权限**：`minSdk 26` 下公共音乐目录需要存储权限而本应用不申请；android 10+ 的 MediaStore 路径不变，8–9 先尝试公共目录，失败则回退到应用专属外部 `Android/data/com.tinyasr.mobile/files/Music/TinyASR/`（此回退路径未在设备验证）。
5. 未使用的 `res/xml/file_paths.xml`（为 AndroidX FileProvider 准备，后改为自实现 Provider）已删除。

### E. 尚未覆盖 / 已知限制（v1.4.0）

- 未在实体手机验证真实语音的“转写→自动保存（含 transcript）→录音库”全链路；模拟器为静音采集，真实识别由主机 E2E 覆盖。
- “播放”动作未在设备验证（ATD 无媒体播放器）；“分享转写文本（.txt）”在 ATD 上只能交给 Bluetooth，未验证第三方接收应用实际读取内容。
- Android 8–9 导出回退路径未在设备验证（测试机为 Android 15）。
- 重命名只改 `.json` 显示名，不改磁盘文件名；录音库按显示名展示。
- 删除录音只删应用私有副本；此前已导出到公共“音乐/TinyASR”的副本需用户自行删除（设计如此，隐私政策已说明）。
- 转写历史与导出为 `.srt/.txt` 批量文件仍不在本版本范围；随录音只保存当前页面的转写文本（最多 200,000 字符）。


## v1.3.0 验证摘要（历史｜2026-12-29｜下载可控性、首启引导、自动化测试）

最终 APK：`809,390` 字节，SHA-256 `2acb41e8431d56648c64891de36c71c5b32c051fc073245d4fe95f3de3b7156e`（versionCode 6，证书指纹同 1.1.x，可覆盖升级）。

### A. 自动化测试（无需 Gradle / 设备）

命令：`powershell -File tools/run-java-tests.ps1` → `JAVA_TESTS_OK`

| 套件 | 断言数 | 覆盖内容 |
|---|---:|---|
| `PcmResamplerTest` | 9 | 16 kHz 直通（长度+数值）、48 kHz 静音保持、48k/44.1k 1 s→16000 样本、直流幅度保持、流式分块 == 整块（max diff 0.0）、32 kHz 噪声输入无 NaN/Inf 且在 [-1,1] |
| `ResumePlannerTest` | 23 | 200→DOWNLOAD_FULL、206+ETag→RESUME@offset、206 无 ETag→DISCARD_AND_RESTART、416→DISCARD、206 剩余长度不符→DISCARD、200 长度不符→NEXT_SOURCE、429/408/500/502/503/504→RETRY_LATER、401/403/404/410→NEXT_SOURCE、完整 `.part`→VERIFY_EXISTING |
| `QuotaPlannerTest` | 8 | 上限 0 不限、未超限不淘汰、LRU 先淘汰最旧、必需组件不淘汰、刚写入文件不淘汰、在途下载不淘汰、够用即停（90→60≤65 只删 1 个）、只剩必需组件时不崩溃 |
| `check_manifest.py` | 4 类校验 | 41 条与 `AllowedModels.FILES` 一一对应、size>0、sha256 为 64 位小写 hex、`revision` 与 `WebAssetServer.HF_REVISION` 一致（`MANIFEST_CHECK_OK`） |

### B. 设备实测（Android 15 / API 35，ATD，`-no-audio`）

| 验证项 | 结果 |
|---|---|
| 静态 | `versionCode=6`/`versionName=1.3.0`；32 条目、**无模型文件**；v2+v3 签名通过、`zipalign -c` 通过；dex 含 `PcmResampler`/`ResumePlanner`/`QuotaPlanner`/`AppSettings`/`BackgroundRecordingService` |
| 首启引导 | 全新安装（先 `pm uninstall`）启动：日志 `[ui] showing first-run onboarding`，弹窗含“三步即可开始…”与“查看功能清单/知道了”；点击后 `onboarding dismissed`，再次启动不再出现 |
| 下载管理 UI | 底部“模型缓存”打开“下载与缓存”：显示已缓存条目（含大小）、`已用 6.23 MiB / 上限 300 MiB · 仅 Wi‑Fi 下载：关`、按钮 `仅 Wi‑Fi：关` / `限额 300 MiB` / `清除全部` |
| 仅 Wi‑Fi 开关 | 点击后 `[ui] wifi-only downloads = true`，按钮与摘要同步为“开”；重启后 `[app] … wifiOnly=true` 保持 |
| 缓存上限 | 选择后日志 `[ui] cache quota set to 150 MiB`，按钮变“限额 150 MiB”，摘要 `已用 … / 上限 150 MiB` |
| 按项删除 | 点击条目 → 确认“删除” → `[model] deleted cached file tinypar.tpar.gz (714890 bytes)` + `[ui] deleted cached file …, freed=714890`；列表移除、摘要 6.23 → 5.55 MiB |
| 下载 + 校验 | 删除语言包后 `[model] downloading en-ru-uk.tzf.gz … (33400935 bytes, sha256 5215d4e6c90b…)` → 25/50/75/100% → `model cached and verified`；缓存 38.08 MiB，随后进入“正在聆听…” |
| 限流重试 | 镜像返回 429 时 `transient HTTP 429 … retrying in 1500 ms`，随后切换下一官方源；全部失败时给出可读错误（不再静默） |
| 设置持久化回归 | 重启后 `[app] background recording policy = stop, wifiOnly=true, cacheQuotaMb=150`；页面 `准备就绪` |

**说明**：模拟器无法可靠限速（`adb emu network speed gsm` 对本地 slirp 通道无效，33 MiB 仍在数秒内下完），因此“取消/续传”的**状态机分支**改由 `ResumePlannerTest` 23 项断言覆盖；设备侧验证了真实下载、进度、SHA-256 校验、429 退避与缓存/设置持久化。配额淘汰的**选择策略**同理由 `QuotaPlannerTest` 覆盖，设备侧验证了上限设置与摘要显示。

### C. 已知限制（本版）

- 取消/续传未在设备上做“中途取消→立即续传”的端到端演示（模拟器不可限速）；逻辑已由单测锁定，建议真机再验一次真实断网续传。
- 仅 Wi‑Fi 判定基于 `TRANSPORT_WIFI/ETHERNET`，不区分计费热点。
- 首启引导为单页说明，尚未拆成分步向导。
- 下载进度目前为应用内弹窗，未提供系统通知栏进度（后续可接前台服务通知）。



## v1.2.1 验证摘要（2026-12-29｜后台录音策略与功能信息）

构建：`build-apk.ps1 -VersionName 1.2.1 -VersionCode 5`（外部密钥库，证书指纹同 1.1.x）。
最终 APK：`797,102` 字节，SHA-256 `abaec56be34b6ae08d49b17b9a6242b5e669e073fb8f3c65637fca3bcb4b6965`。

### A. 后台录音行为分析结论（实现依据）

| 场景 | v1.2.0 及以前 | v1.2.1（默认“停止录音”） | v1.2.1（“继续录音”） |
|---|---|---|---|
| 按 Home / 切到其他应用 | 停止采集并释放麦克风 | 同左，并提示“录音已在后台停止，点开始录音可继续追加” | 继续录音与转写，状态栏常驻通知（可停止） |
| 锁屏 | 同 Home（`onPause`/`onStop`） | 同左 | 继续（前台服务保活；系统仍可能因省电策略限制） |
| 已转写文字 | 保留 | 保留（可继续追加） | 实时继续增长 |
| 来电/闹钟/其他应用播放 | 音频焦点丢失 → 停止 | 同左 | 同左（前台服务不阻止焦点策略） |
| 耳机拔出 | `ACTION_AUDIO_BECOMING_NOISY` → 停止 | 同左 | 同左 |
| 通知 | 无 | 无 | `FOREGROUND_SERVICE` 常驻通知，含“停止录音” |

关键实现点：Android 9+ 起后台应用访问麦克风受限、Android 14+ 要求前台服务声明 `microphone` 类型并提供 `FOREGROUND_SERVICE_MICROPHONE` 权限，因此“继续录音”必须依赖前台服务；`WebView` 在继续模式下不再 `onPause()`，保证 JS 侧继续接收原生音频块。

### B. 模拟器实测（Android 15 / API 35，ATD，`-no-audio`）

| 验证项 | 结果 |
|---|---|
| 静态 | `versionName=1.2.1`/`versionCode=5`；权限新增 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`；`<service android:foregroundServiceType=0x80(microphone)>`；APK 32 条目、无模型文件；v2+v3 签名通过 |
| 菜单 | 顶部按钮由“诊断”变为“菜单”，标题 `菜单 · 1.2.1 (5)`，条目：功能与更新 / 诊断日志 / 录音设置 / 模型缓存 / 开源许可与声明 / 隐私政策 |
| 功能与更新 | 标题 `功能与更新 · 1.2.1 (5)`，含“版本更新信息（CHANGELOG）”“功能清单”“后台录音说明” |
| 功能清单 | 以 `当前版本 1.2.1 (5) 提供：` 开头，含语音转写/结果使用/体验与隐私/模型与诊断四组；底部“查看版本更新信息”可跳转 |
| 后台录音说明 | 中文说明两种策略、自动停止条件、前台服务原因，并显示 `当前设置：停止录音（默认）` |
| 版本更新信息 | 标题 `版本更新信息 · 当前 1.2.1 (5)`；正文含 `1.2.1 — 2026-12-29｜后台录音策略与功能信息`、`后台录音策略`、`菜单` 等条目 |
| 录音设置持久化 | 选择“继续录音”后日志 `[app] background recording policy set to continue`；重启应用读回 `background recording policy = continue`；改回后 `… set to stop` |
| 继续模式（实测） | 录音中按 Home：`[bg] onPause: keeping recording in background via foreground service` → `[bg] background recording foreground service started`；后台期间采样持续（`native mic streaming` chunks 50→550，约 8.8 s）；`dumpsys notification` 显示 `FOREGROUND_SERVICE`、`ONLY_ALERT_ONCE`、`actions=1`、channel `tinyasr_recording`；返回前台 `[bg] onResume: policy=continue, recordingActive=true, serviceRunning=true`，录音未中断（累计 22.05 s 后手动停止） |
| 停止模式（实测） | 改回默认后录音中按 Home：`[bg] onPause: stopping recording because background policy is stop` → `stopping active recording: 应用进入后台，已停止录音。` → `AudioRecord stopped; totalSamples=28416 (1.78 s)`；此后无新的 streaming 日志；通知记录已移除（仅保留通知渠道定义） |
| 手动停止 | 停止录音时前台服务一并销毁（`service destroyed` 出现在下一轮清理日志中），麦克风立即释放 |

### C. 回归

模型缓存命中与 `准备就绪`、复制/粘贴、`编辑 / 粘贴`、模型缓存弹窗、深色模式、分享导入等 v1.2.0 能力未受影响（同一套页面与原生壳，仅新增菜单与策略分支）。

### D. 已知限制

- “继续录音”依赖系统允许后台麦克风与前台服务；鸿蒙/卓易通等定制系统可能限制，失败会写诊断日志（`cannot start foreground service` / `cannot request background recording service`）并提示，可切回默认模式。
- 模拟器 `-no-audio` 无真实音频，后台“继续录音”验证的是采集与投递链路持续运行，而非识别质量。
- 未接入在线检查更新；“功能与更新”内容为随包内置文档（`CHANGELOG.md` + 内置功能清单）。



## v1.2.0 验证摘要（2026-12-29）

构建：`build-apk.ps1 -VersionName 1.2.0 -VersionCode 4`（外部密钥库，证书指纹与 1.1.x 相同）。
最终 APK：`793,006` 字节，SHA-256 `abaec56be34b6ae08d49b17b9a6242b5e669e073fb8f3c65637fca3bcb4b6965`。

| 验证项 | 结果 |
|---|---|
| 静态检查 | `versionName=1.2.0`/`versionCode=4`、minSdk 26、targetSdk 35、权限仍为 INTERNET/ACCESS_NETWORK_STATE/RECORD_AUDIO；32 条目、**无模型文件**；v2+v3 签名通过；`assets/model-manifest.json` 与 6 份许可/隐私/更新日志均在包内 |
| 清单 | 新增 `ACTION_SEND`（`audio/*`、`video/*`）过滤器；`configChanges` 移除 `uiMode` 以便深色切换重建界面 |
| 主机 E2E（APK 内页面） | `ui-checks`：`recState=True`、`recLevel=True`、`charCount='0 字'`、`shareHook=True`、`micHeight=56`、`barColumns='409px 409px'`、`csp=True`、`option0='英语 / 俄语 / 乌克兰语'`；英文转写 97 字、字数显示 `97 字`；中文转写 38 字、字数显示 `38 字`；`E2E_OK` |
| CSP 生效启动 | Chrome 未绕过 CSP 加载 APK 内页面 → `准备就绪`，DOM 含 `recState`、`charCount` |
| 分享导入（模拟器实测） | 系统分享面板选择本应用 → 日志 `ACTION_SEND received: candidates=[content://media/...]` → `shared file copied: share_test_en.wav (161006 bytes)` → `handed shared file to page` → `正在解码…` → `检测到 English（73%）…` → `完成（English）：7.2× 实时` |
| 分享转写内容 | 编辑弹窗读出：`Sharing a file into tiny ASR should start transcription automatically.`（70 字符，与 TTS 原文一致） |
| 深色模式 | `adb shell cmd uimode night yes` → Activity 重建（`MainActivity.onDestroy` → 新进程启动）→ 关于页显示 `当前状态：麦克风权限已授权；主题深色；缓存 38.08 MiB。` |
| 音频焦点 | 录音时日志 `[mic] audio focus requested: granted`；切后台日志 `stopping active recording: 应用进入后台…` + `AudioRecord stopped; totalSamples=26624 (1.66 s)` |
| 麦克风权限引导 | 撤销权限后点录音 → 系统权限框 → 选择拒绝 → 自定义弹窗“需要麦克风权限”，正文说明“系统已不再弹出权限窗口…”；日志 `mic guidance shown; canAskAgain=false`；页面第二次重试被抑制：`suppressed duplicate mic request while permission guidance is showing`（修复了 v1.2.0 开发中“两个权限框叠加”的问题） |
| 权限恢复后回归 | `pm grant` 后重启应用：基础组件缓存命中、`准备就绪`；录音/背景停录/复制粘贴全部正常 |
| 模型缓存弹窗 | 显示 4 个文件、合计 38.08 MiB |
| 复制/粘贴回归 | 输入 `v120` → 复制全部 → 清空 → 粘贴恢复 `v120`（日志 `copied 文本 to clipboard (4 chars)` / `pasted clipboard into editor (4 chars)`） |
| 应用内版本更新信息 | 最终包实测：标题 `版本更新信息 · 当前 1.2.0 (4)`；正文含 `1.2.0 — 2026-12-29｜体验优化`、`1.1.1`、`1.1.0`、`1.0.0`，并含“分享”“深色模式”条目 |

已知限制（v1.2.0 仍未覆盖）：实体鸿蒙/卓易通真机未测；模拟器无 DocumentsUI 与音频输入，真实麦克风语音与系统文件选择器交互未在模拟器验证；下载仍无断点续传/仅 Wi‑Fi/通知（v1.3 计划）；版本更新信息为离线内置日志，无在线检查更新。

测试日期：2026-12-29（Asia/Shanghai）
最终 APK：`dist/TinyASR-Android-1.2.0.apk`
大小：793,006 字节（0.76 MiB）
SHA-256：`abaec56be34b6ae08d49b17b9a6242b5e669e073fb8f3c65637fca3bcb4b6965`
versionName：1.2.0 / versionCode 4
签名证书 SHA-256：`b2f7280033e7a71af466f9129d1d3188e5d1d2434ffaf0508fcaec12994f65c7`（与 v1.1.0 相同，可覆盖安装）

> 本版为 `OPTIMIZATION-PLAN.md` 中 **v1.2.0 安全与合规热修** 的实现记录。v1.1.0 的模拟器实测（WebView `-no-audio` 复现 `NotReadableError: Could not start audio source` 后原生回退成功等）仍是本版行为的基础；本文件记录 v1.2.0 变更后的回归证据。

## 1. 构建环境

| 项目 | 版本 / 路径 |
|---|---|
| JDK | Microsoft OpenJDK 21.0.12（`javac --release 11`） |
| Android SDK | `D:\tools\android-sdk`（cmdline-tools 12.0；`platforms;android-35`、`build-tools;35.0.0`） |
| 模拟器 | emulator 37.3.10；`system-images;android-35;aosp_atd;x86_64`（Android 15 / API 35，WebView 124.0.6367.219），`-no-audio -no-window -gpu swiftshader_indirect` |
| 浏览器（E2E） | Google Chrome + Playwright；另用 Chrome `--headless=new --dump-dom` 在 CSP 生效下验证启动 |
| 签名 | 外部密钥库（`TINYASR_KS_PATH` 环境变量指向仓库外路径；口令仅经环境变量传入，不在仓库/文档中） |

## 2. 静态检查（v1.2.0 交付时的 APK；最新数据见 §v1.3.0）

```
package: name='com.tinyasr.mobile' versionCode='4' versionName='1.2.0'
minSdkVersion:'26'
targetSdkVersion:'35'
uses-permission: INTERNET, ACCESS_NETWORK_STATE, RECORD_AUDIO
application-label:'TinyASR 语音转写'
Verifies — APK Signature Scheme v2: true, v3: true
Signer #1 certificate SHA-256: b2f7280033e7a71af466f9129d1d3188e5d1d2434ffaf0508fcaec12994f65c7
```

- APK 条目：**32 个**（含 `META-INF` 签名文件），大小 780,718 字节。
- **模型类文件（`.tzf/.gz/.onnx/.bin/.tpar`）：0 个**。
- `assets/model-manifest.json` 存在：5,314 字节，revision `fd84d0d9d53869464859e521b7e783ddae89f056`，41 个文件条目。
- `assets/licenses/`：`tinyasr-LICENSE.txt`、`tinyasr-README.md`、`THIRD_PARTY_NOTICES.md`、`CHANGES.md`、`PRIVACY.md`、`CHANGELOG.md` 共 6 个。
- `assets/web/`：`index.html`（68,000 字节）、`tinyasr.wasm`（885,977）、`tinyasr-relaxed.wasm`（881,201）；与项目资产逐字节一致（解包对比通过）。
- 仓库无 `keystore/`、无 `samples/*.wav`；旧口令字符串已从仓库脚本/文档中移除（`.gitignore` 排除 `keystore/`、`*.jks`、`samples/` 等）。
- 页面内联脚本全部通过 `node --check`；包含 CSP meta、`__tinyasrNativeStopRecording`、`setRecordingActive`、38 个中文模型名映射。
- `aapt2` 清单验证：`allowBackup=false`、`usesCleartextTraffic=false`、仅 launcher Activity 导出、无 `debuggable=true`。

## 3. 主机端验证（v1.2.0 交付时的 APK 解包资产）

### 3.1 CSP 生效下的页面启动（Chrome headless --dump-dom）

用本地 HTTP 服务提供最终 APK 的 `assets/web` 与模型目录，Chrome 在**不绕过 CSP**的情况下加载页面并等待 25 秒虚拟时间：

```
status=准备就绪。模型不随应用打包；点击录音或选择语言后会自动检测并按需下载（约 30–38 MB）。
csp_active_ready=True
model option[0]=英语 / 俄语 / 乌克兰语
```

→ CSP 未阻止页面自身的内联脚本、Blob Worker、WASM（`wasm-unsafe-eval`）与模型获取。

### 3.2 Playwright E2E（从最终 APK 解出的同一套页面）

> 说明：页面自带无 `'unsafe-eval'` 的 CSP，而 Playwright 的 `wait_for_function/evaluate` 需要页面 eval；因此测试浏览器上下文使用 `bypass_csp=True`，CSP 本身是否可用由 3.1 的独立检查证明。

```
boot: 准备就绪。模型不随应用打包；点击录音或选择语言后会自动检测并按需下载（约 30–38 MB）。
ui-checks: {'h1Display': 'none', 'subDisplay': 'none', 'csp': True,
            'option0': '英语 / 俄语 / 乌克兰语', 'optionZh': '中文（简体 / 繁体）'}
[English] status: 完成（English）：本机速度约为实时的 6.3 倍。点击文字可从该处播放录音。
[English] transcript (97 chars): Hello! This is a test of offline speech recognition. The quick brown fox jumps over the lazy dog.
[English] encoded-length: 131
[Chinese] status: 完成（中文 (简体)）：本机速度约为实时的 6.3 倍。点击文字可从该处播放录音。
[Chinese] transcript (38 chars): 你好，这是一个离线语音识别测试。今天天气很好，我们一起来测试语音转文字功能。
[Chinese] encoded-length: 342
E2E_OK
```

- 测试音频：`tools/e2e_web_test.py` 运行时由本机 Windows SAPI 合成到系统临时目录（不入库、不随 APK/源码分发）；也可用 `--en-wav/--zh-wav` 指定自有录音。
- 同时验证：网页内重复的 h1/sub 被隐藏、下拉选项为中文、CSP meta 存在、helper 文本读取正常。

## 4. 模拟器实测（v1.2.0 交付时，Android 15 / API 35，WebView 124）

### 4.1 覆盖安装与旧缓存完整校验

从 v1.1.0 覆盖安装 v1.2.0（证书指纹相同，安装成功）。启动日志：

```
[model] model manifest loaded: 41 files, HF revision fd84d0d9d53869464859e521b7e783ddae89f056
[app] TinyASR Android version=1.2.0 (4), package=com.tinyasr.mobile
[model] cached file verified by SHA-256: tinylid.bin.gz
[model] cache hit: tinylid.bin.gz (3877996 bytes)
[model] cached file verified by SHA-256: silero_vad.onnx.gz
[model] cache hit: silero_vad.onnx.gz (1936861 bytes)
[model] cached file verified by SHA-256: tinypar.tpar.gz
[model] cache hit: tinypar.tpar.gz (714826 bytes)
[page-status] 准备就绪。模型不随应用打包；点击录音或选择语言后会自动检测并按需下载（约 30–38 MB）。
```

→ v1.1.0 留下的缓存文件没有 `.verified` 标记，v1.2.0 首次访问时按 manifest 计算 SHA-256 并补写标记；不匹配则删除重下。测试过程中发现并修复了 manifest JSON 嵌套解析错误（最初读成 0/41 条，页面报 `silero_vad.onnx: 404`；修复后 41/41，重新构建并复测通过），校验失败时应用不会下载未校验模型。

### 4.2 后台/锁屏停止录音

在模拟器 `-no-audio` 下再次触发完整回退链路（`WebView raw 失败 → 默认参数失败 → 原生 AudioRecord`）：

```
[perm] RECORD_AUDIO already granted -> grant WebView audio request
[mic] WebView openMic(true) failed: NotReadableError: Could not start audio source
[mic] WebView openMic(false) failed: NotReadableError: Could not start audio source
[mic] native AudioRecord started: source=MIC(1) rate=16000 bufferBytes=6400 readSamples=1600
[ui] recordingActive=true
[page-status] 正在聆听…（English，正在检测语言）
[mic] native mic first chunk delivered: 256 samples (capture rate 16000)
[mic] native mic streaming: chunks=100, deliveredSeconds=1.6, running=true
```

按 Home 切后台（onPause/onStop）：

```
[ui] stopping active recording: 应用进入后台，已停止录音。
[mic] native AudioRecord stopped; totalSamples=27648 (1.73 s)
[mic] foreground-loss stopNativeMic -> OK stopped samples=27648
[ui] recordingActive=false
[page-status] 应用进入后台，已停止录音。
```

之后等待 2 秒，`native mic streaming` 日志计数不再增加（2 → 2）；返回应用后页面复位，可重新开始录音。

### 4.3 清缓存与固定 revision + SHA-256 重新下载

通过“模型缓存 → 清除全部 → 确定清除”清除后（日志）：

```
[ui] model cache dialog: files=4, totalBytes=39930618
[model] cache cleared; freedBytes=39930874
[ui] model cache cleared; freedBytes=39930874
```

（释放字节含 `.verified` 标记；`.part` 亦被清理。测试中模拟器网络栈一度断开导致 `Active default network: none`，重启模拟器并执行 `adb emu network speed full` + 重连 Wi-Fi 后恢复，属于 AVD 环境问题，不是应用逻辑。）

强制停止并重启应用（缓存为空）后，日志显示按固定 revision 从 hf-mirror 下载并逐个校验：

```
[model] model manifest loaded: 41 files, HF revision fd84d0d9d53869464859e521b7e783ddae89f056
[model] downloading tinypar.tpar.gz from hf-mirror.com (714826 bytes, sha256 cc84c450dd4e…)
[model] downloading tinylid.bin.gz from hf-mirror.com (3877996 bytes, sha256 40237963d601…)
[model] downloading silero_vad.onnx.gz from hf-mirror.com (1936861 bytes, sha256 4f4fd094f7d0…)
[model] download progress: tinypar.tpar.gz 25% / 50% / 75% / 100% …
[model] model cached and verified: tinypar.tpar.gz (714826 bytes, sha256 cc84c450dd4e…)
[model] model cached and verified: silero_vad.onnx.gz (1936861 bytes, sha256 4f4fd094f7d0…)
[model] model cached and verified: tinylid.bin.gz (3877996 bytes, sha256 40237963d601…)
[page-status] 准备就绪。…
```

点击“开始录音”后按需下载英文包并校验：

```
[page-status] 正在下载模型…
[model] downloading en-ru-uk.tzf.gz from hf-mirror.com (33400935 bytes, sha256 5215d4e6c90b…)
[model] download progress: en-ru-uk.tzf.gz 25% (8357295/33400935) … 100% (33400935/33400935)
[model] model cached and verified: en-ru-uk.tzf.gz (33400935 bytes, sha256 5215d4e6c90b…)
[mic] native AudioRecord started: source=MIC(1) rate=16000 …
[page-status] 正在聆听…（English，正在检测语言）
```

→ 清空缓存后重新下载全链路使用固定 HF revision + SHA-256 校验（OPUS 等旧源已移除；不再使用 GitHub raw）。

### 4.4 诊断日志异步化与导出

诊断弹窗在最终包中显示 5 个按钮（`复制 / 保存 / 清空 / 关于 / 关闭`）。点击“保存”后（异步执行，不阻塞 UI）：

```
[diag] 日志已导出到 下载/TinyASR/tinyasr-log-20261229-094518.txt
[diag] export result: 日志已保存到：下载/TinyASR/tinyasr-log-20261229-094518.txt
```

`adb shell ls -lt /sdcard/Download/TinyASR/` 显示新文件 **64,269 字节**（`tinyasr-log-20261229-094518.txt`），包含上述启动、下载校验、麦克风回退与后台停录日志。查看/复制/清空均在 `ioExecutor` 执行，结果回主线程更新。

- 日志查看器增加了控制字符清理；此前诊断弹窗内容含异常控制字符时 `uiautomator dump` 报 `Illegal character (U+0)`，清理后界面树可正常解析（同时改善 TalkBack/无障碍兼容性）。

### 4.5 关于 / 版本更新信息 / 开源许可

通过 uiautomator 实测：
- “诊断”弹窗中第 4 个按钮为“关于”；点击后弹出“关于 TinyASR 语音转写”，正文首行 `TinyASR 语音转写 1.2.0 (4)`，含非官方声明、上游仓库/提交、HF revision、GPL 与源码说明、隐私摘要、第三方组件摘要；按钮：`版本更新信息 / 关闭 / 开源许可与声明`。
- 点击“版本更新信息”弹出标题 `版本更新信息 · 当前 1.2.0 (4)`，正文为 `assets/licenses/CHANGELOG.md`，界面树确认包含：
  - `# 版本更新日志 / 版本更新信息`
  - `当前版本：**1.2.0**（versionCode 4）`
  - `1.2.0 — 2026-12-29｜体验优化`
  - `1.1.1 — 2026-12-29｜安全与合规热修`
  - `1.1.0`、`1.0.0` 历史记录
- “开源许可与声明”列表包含 4 项：GPL-3.0 许可证、第三方组件通知、修改说明（CHANGES）、隐私政策；资源存在性由 APK 包内 6 个 licenses 文件验证。

### 4.6 复制 / 粘贴回归（最终包）

通过 uiautomator 按控件类型精确定位按钮：
- 打开“编辑 / 粘贴”→ 点击 EditText → 输入 `V111Final` → 点击“复制全部”→ 光标移到末尾并删除 10 个字符（界面树显示占位提示，已清空）→ 点击“粘贴”→ 界面树确认 `EditText text=V111Final`。
- 日志：`edit dialog opened; initialChars=0` → `copied 文本 to clipboard (9 chars)` → `pasted clipboard into editor (9 chars)`。
- 复制文本在 Android 13+ 使用 `ClipDescription.EXTRA_IS_SENSITIVE=true` 标记为敏感内容（代码路径）。

## 5. 与 v1.2.0 计划的对应关系（历史）

| 计划项 | 状态 |
|---|---|
| 切后台/锁屏停止录音并释放（onPause/onStop；原生直接停止 + JS 复位） | ✅ 实现并模拟器实测（§4.2） |
| 原生 `AudioRecord` 非阻塞读取 + 线程退出后再释放 | ✅ 实现；模拟器原生回退、静音重开、停止释放通过 |
| 模型 manifest（size+SHA-256）+ 固定 HF revision + 校验失败不落盘 | ✅ 实现并实测（§4.1、§4.3） |
| 单飞、取消、清缓存互斥、启动清 `.part` | ✅ 实现；清缓存日志通过（在途取消/至多等待 6 秒逻辑由代码+清理日志覆盖） |
| 旧缓存校验 / `.verified` 标记 | ✅ 实现并实测（§4.1） |
| 日志异步单写线程 + 有界队列 + JS 限频 + 后台读取/导出 | ✅ 实现；导出 64,269 字节实测（§4.4） |
| 版本单一来源（PackageManager） | ✅ 实现；日志/关于显示 1.2.0 (4) |
| 关于/许可/第三方通知/CHANGES/隐私/版本更新信息 | ✅ 实现并实测弹窗内容（§4.5） |
| 移除 TTS 测试样例与仓库密钥/口令；外部密钥注入 | ✅ 仓库无 samples/keystore；README/TEST-REPORT 不再含口令；构建使用环境变量 |
| WebView 加固（CSP、外部拦截、桥最小化+受信检查、安全设置、剪贴板标记） | ✅ 实现；CSP 生效启动实测（§3.1） |
| UI：去重标题、中文模型名、诊断按钮 48dp、非官方副标题 | ✅ 实现；E2E ui-checks 通过（§3.2） |
| 测试脚本不依赖提交的 TTS 音频 | ✅ E2E 运行时合成或 `--en-wav/--zh-wav` 指定 |

## 6. 尚未覆盖 / 已知限制

- 实体真机未执行：真实麦克风采集、MediaPlayer 实际出声与音频路由、第三方字幕文件接收、后台继续/通知、Android 8–9 回退、鸿蒙/卓易通原生回退、识别上下文准确率；v1.6.0 通知栏点按/通知权限拒绝/后台下载/真实存储不足/引导跳过等；v1.6.1 系统语言与区域切换（zh-Hant、en-GB、ja、fr 等）、手动切换阻止路径、英文界面完整流程、英文长文本与小屏/大字体；v1.6.2 真实长中文录音稳定性、真实引擎崩溃时麦克风释放与自动保存、Android 8–9 诊断包回退、真机英文诊断流程与弹窗。共 **57 项**见 `DEVICE-VALIDATION.md`（状态均为待验证）。
- 模拟器（Android 15 ATD、`-no-audio`）无 DocumentsUI、无 SystemUI 状态栏、无声音输出；文件选择器交互、通知栏界面截图、实际听感、第三方分享接收未在模拟器验证。v1.6.1 英文界面截图覆盖自动英文主界面、英文 TTS 文件转写、Language 设置、英文首启引导与英文首启失败页；中文界面沿用 v1.6.0 截图（v1.6.1 中文页面字节与中文文案未变，仅菜单新增界面语言项）。
- v1.6.1 仅提供简体中文与 English；其他系统语言回退 English。English 模式下内置完整 `PRIVACY.md`/`CHANGELOG.md`/`CHANGES.md` 与许可正文仍为中文/上游原文。切换语言会重载界面与页面、丢失当前页面未保存的转写；录音、重新转写、活动下载中禁止切换（代码路径，模拟器未逐项触发）。英文页没有单独的英文 Playwright E2E；英文页由契约测试与模拟器实测覆盖。
- 模拟器/命令验证细节：v1.6.1 的英文转写示例使用本机合成 17.3 秒英文 TTS WAV（不上传、不在仓库）；语言自动检测在 Android 系统层通过修改 `persist.sys.locale` 后重启验证（en-US、zh-CN）；其余语言回退由 `UiTextTest` 的 `resolve` 断言覆盖。最终 APK（`4557090c…`）安装后复验了版本、自动英文主界面、About 英文标点与手动切换/跟随系统；英文首启引导/失败页、中文自动检测与手动切换完整走查在同一 v1.6.1 代码的紧邻构建上完成（其后仅同步标点与文档）。最终 APK 未再次执行完整下载/离线首启流程（模型与页面代码未变，页面/文档字节由 `APK_CHECK_OK` 校验）。
- 中文/English 界面下 `DiagLog` 日志会保留历史语言会话的日志行（例如切到 English 后仍能看到此前中文日志），这是历史数据，不是界面未翻译。
- 多片段合并 SRT 的片段间偏移（固定 500 ms、按片段顺序累加、不做静音对齐）由 JVM 单测覆盖，未在设备上做多片段播放对齐；ZIP 在设备上仅验证单片段（`part-01`）。
- 重新转写使用当前页面语言/模型设置并替换页面结果；上限 10 个版本/200,000 字符/4,000 条时间轴/180 秒超时；静音录音不生成版本。识别上下文仅验证传参与 WASM 调用成功，实际准确率增益未量化。
- v1.6.0 下载暂停保持上游连接（暂停期间网络中断/超时后继续可能失败）；通知动作为全部活动任务聚合；前台服务受后台启动限制与 Android 15 dataSync 6 小时限制；拒绝通知权限不显示通知但下载继续；失败页“重试”重载页面会丢弃当前页面未保存结果；剩余空间预检仅按检查时可用字节判断。
- 版本更新信息为离线内置 `CHANGELOG.md`，未接入在线检查更新；仍为单线程 WASM；可复现构建仅在当前机器/工具链/签名密钥下验证。v1.6.2 应用上游 issue #72 的 `overdue` 上限重编 WASM，并实现 Worker 出错恢复与诊断包；本环境无真实麦克风，长录音稳定性和极慢设备内存不足仍待真机 D-E1 验证。上游尚未合并该补丁，后续需跟踪上游正式修复并替换。

## 7. 最终校验和（当前 v1.6.2 交付）

| 文件 | 大小 | SHA-256 |
|---|---:|---|
| `dist/TinyASR-Android-1.6.2.apk` | 961,012 字节 | `bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861` |
| `assets/licenses/CHANGELOG.md`（包内） | 含 1.6.2 条目 | 与仓库 `CHANGELOG.md` 同步（“当前版本：1.6.2（versionCode 15）”） |
| `assets/licenses/PRIVACY.md`、`CHANGES.md`、`THIRD_PARTY_NOTICES.md`、`tinyasr-LICENSE.txt` | — | 与仓库对应文件同步（`APK_CHECK_OK` 校验） |
| `app/src/main/assets/model-manifest.json` | 5,314 字节 | 41 文件，HF revision `fd84d0d9…f056` |
| `app/src/main/assets/web/index.html` | 105,698 字节 | 与包内一致；`1090437650fadf9179f70825bf417bfb4285ed504b12a28614f394886bebaa4e` |
| `app/src/main/assets/web/index_en.html` | 105,399 字节 | 与包内一致；`c007d203f2ee217bccc82975dd764e6cab4e7b7b20c82972640e2597e6453fc9` |
| `app/src/main/assets/web/tinyasr.wasm` | 888,359 字节 | `695bb665c40e18a30579fcbe01fa753fda687ef22933d332fdd4cddfb3967df5`（v1.6.2 重编；单线程 SIMD） |
| `app/src/main/assets/web/tinyasr-relaxed.wasm` | 884,445 字节 | `bda9254db19b906ba47c950614d88dbb570094cb3e3a6da029bf3a999e2bfc67`（v1.6.2 重编；单线程 relaxed SIMD） |
| 引擎源码补丁 | — | `tools/patches/tinyasr-session-overdue.patch`（`tinyasr/src/session.rs`，上游 issue #72 overdue 上限） |
| 原生界面语言映射 | 497 条（489 中文文案 + 8 标点辅助） | `tools/ui_i18n_en.json` → `tools/gen_ui_text.py` → `UiText.java`；`test_web_patch.py` 全量校验 |
| 测试 | **166 项**断言 + E2E | `PcmResamplerTest` 9 / `ResumePlannerTest` 23 / `QuotaPlannerTest` 8 / `RecordingNamingTest` 30 / `SubtitleTest` 40 / `DiagnosticPackTest` 23 / `UiTextTest` 33 + `MANIFEST_CHECK_OK` + `E2E_OK` |
| 发布门禁 | `tools/ci.ps1 -CheckRepro` | `CI_OK`：`PATCH_TEST_OK`（中文 50 必需 + 10 禁止、英文 18 必需 + 无 CJK、i18n 497/489 检查）+ `APK_CHECK_OK`（7 权限、18 类、33 条目、中英文页面与包内文档）+ 两次构建 5 阶段全部 identical（`REPRODUCIBLE_OK`） |
| 签名证书（SHA-256） | — | `b2f7280033e7a71af466f9129d1d3188e5d1d2434ffaf0508fcaec12994f65c7`（同 1.1.x 起） |
| 归档：`dist/old/TinyASR-Android-1.6.1.apk` | 924,148 字节 | `4557090c5543f0bc1db6308c012789e31cf2ac47111e730e42427e5b1ce99dc2`（v1.6.1 原始交付） |
| 归档：`dist/old/TinyASR-Android-1.6.0.apk` | 874,926 字节 | `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480` |
| 归档：`dist/old/TinyASR-Android-1.5.1.apk` | 866,734 字节 | `c9a93c7cf5171674bc6cbde765962a577b70b362c6a776401e76b29cabc2dc6f` |
| 归档：`dist/old/TinyASR-Android-1.5.0.apk` | 858,542 字节 | `e25e10b44f70cd180f06fd98932c811c53036201ee2a31ac7b037ca5482722dd` |
| 归档：`dist/old/TinyASR-Android-1.4.3.apk` | 846,254 字节 | `014cbe66be17bf1410cc21f9eb879f71ec58dbc7cf9cde17cb21e3b26e646a47` |
| 归档：`dist/old/TinyASR-Android-1.4.2.apk` | 846,254 字节 | `a33a99b6390b829f2b059af62df1478e9b589b53fbfd44b9efe2805b5f2459ec`（同源 1.4.2 可复现重建） |
| 归档：`dist/old/TinyASR-Android-1.4.1.apk` | 838,062 字节 | `345ff09b71c5620cefe2b21af80f663fd6b7a94b737bc8d3fd5a0d5a5efccd98` |

历史版本校验和与验证记录见上文 §v1.6.1、§v1.6.0、§v1.5.1、§v1.5.0、§v1.4.3、§v1.4.2、§v1.4.1、§v1.4.0、§v1.3.0、§v1.2.1、§v1.2.0 各段；旧 APK（1.0.0–1.6.1）归档在 `dist/old/`。
