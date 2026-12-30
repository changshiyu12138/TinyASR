# TinyASR 安卓项目：代码审计与优化完善建议方案（含实施状态）

- 审计对象：`D:\codes\tinyasr-android`（安卓封装）
- 关联上游：`D:\codes\tinyasr`（dkaraush/tinyasr，commit `39021c5`，GPL-3.0-or-later）
- 首次审计：2026-12-29；**状态更新：2026-12-30（当前源码 v1.8.2 验证构建；最近正式签名发布 1.7.0）**
- 范围：UI、操作性/易用性、功能、安全性、版权合规，以及支撑上述方面的工程质量与测试

> 本文档同时是**实施台账**：每条问题都带状态（✅ 已完成 / 🟡 部分完成 / ⬜ 待办）与落地版本。
> 代码引用格式为“文件:行号”。“已完成”均指在本机模拟器（Android 15 / API 35）与主机 Chrome 上通过验证，证据见 `TEST-REPORT.md`。

> **执行约束（2026-12-30 用户决定）**：v2.0 前暂不提示、不推进正式签名发布；实体真机已安装 1.7 且运行正常、可获取日志，暂不进行 adb 连接、推送或直接安装 APK。相关任务已暂停，不作为当前待办提醒；后续优先推进不依赖签名或真机的工作。

---

## 0. 状态总览

### 0.1 已发布版本与实际交付

| 版本 | versionCode | APK 大小 | 主题 | 状态 |
|---|---:|---:|---|---|
| 1.0.0 | 1 | 739,384 | 首个封装（模型按需下载、复制粘贴、鸿蒙麦克风问题暴露） | 已归档 |
| 1.1.0 | 2 | 755,768 | 鸿蒙 `Could not start audio source` 修复（原生 AudioRecord 回退）+ 诊断日志 | 已归档 |
| 1.1.1 | 3 | 780,718 | 安全与合规热修（模型 SHA-256 清单、后台停录、日志异步、关于/许可/隐私、WebView 加固、版本更新信息） | 已归档 |
| 1.2.0 | 4 | 793,006 | 体验优化（分享导入、录音计时与电平、字数、深色模式、音频焦点、权限引导） | 已归档 |
| 1.2.1 | 5 | 797,102 | 后台录音策略（停止/继续）+ 应用内“功能与更新”查询 | 已归档 |
| 1.3.0 | 6 | 809,390 | 下载可控性（续传/取消/限额/仅 Wi‑Fi/按项删除）+ 首启引导 + 40 项自动化测试 | 已归档 |
| 1.4.0 | 7 | 825,774 | 录音文件管理（WAV 保存 / 录音库 / 分享 / 导出 / 重命名 / 删除 / 自动保存 / 保留条数）+ 70 项自动化测试 | 已归档 |
| 1.4.1 | 8 | 838,062 | 转写时间轴与字幕（句级时间显示 / 点击回放高亮 / SRT、VTT 导出 / 录音库字幕）+ 101 项自动化测试 | 已归档 |
| 1.4.2 | 9 | 846,254 | 录音库内置播放器与时间轴联动（逐句跳转/高亮/后台暂停）+ 字幕文本分享 + 底部“时间轴”按钮 + 当前句自动滚动 | 已归档 |
| 1.4.3 | 10 | 846,254 | 发布工程：一条命令 CI、Web 补丁契约、APK 发布校验、可复现构建（两次构建哈希一致）、真机验证清单 | 已归档 |
| 1.5.0 | 11 | 858,542 | 语音记录工作台：录音 schema 2 转写版本（最多 10 个）、重新转写已保存 WAV、版本切换/删除旧版、全部片段字幕 ZIP、合并 SRT、字幕 .srt/.vtt 文件分享 + 110 项自动化测试 | 已归档 |
| 1.5.1 | 12 | 866,734 | 热词/上下文偏置：识别上下文设置（关键词/说明/相关文本/强度）、页面/Worker 在 start/replay/file 三路径调用 WASM set_context、39 项补丁契约 + E2E 三路径断言 | 已归档 |
| 1.6.0 | 13 | 874,926 | **下载与首启体验：dataSync 前台服务通知栏进度与暂停/继续/取消下载、下载前剩余空间检查、首启失败页（重试/网络设置/离线说明）、三步引导、页面下载错误提示改进** | 已归档 |
| 1.6.1 | 14 | 924,148 | 界面语言自动检测与中英文切换、英文页面、UiTextTest 33 项、首次下载空间预检修复 | 已归档 |
| 1.6.2 | 15 | 961,012 | 长录音 WASM 修复（上游 issue #72 overdue 上限重编）、引擎错误恢复与诊断包 ZIP 下载 | 已归档 |
| 1.6.3 | 16 | 969,204 | 诊断日志关键词/tag:/level: 搜索筛选与匹配计数、分享诊断包（只读 Provider）、通知权限状态入口、主界面/对话框 200% 字体与无障碍适配、英文页自动 E2E；LogFilterTest 21 项使 JVM 达 187 | 已归档 |
| 1.6.4 | 17 | 1,010,391 | 结构化阶段事件 events.jsonl 与四条目诊断包、英文完整文档与英文界面切换、150% 字体/横屏修复；DiagnosticPackTest 30 项使 JVM 达 194 | 已归档 |
| 1.6.5 | 18 | 1,018,583 | 自动检测优先（O-03）：首次无已保存语种先检测再下载对应语言包；诊断下载/分享可选脱敏导出（O-07，隐藏设备标识/系统属性/UA/常见路径与文件名），可滚动大字体确认框；DiagnosticRedactor + 20 项脱敏断言使 DiagnosticPackTest 50、JVM 214；Chrome 虚拟麦克风实时 E2E | 已归档 |
| 1.6.6 | 19 | 1,018,583 | 长录音连续提交修复：修复中文长句单个词片时 commit 永不冻结、开放区膨胀、Worker 落后实时（真机 1.6.2 的 29 分钟仅 330 字草稿/0 段）；重编单线程 WASM（overdue + commit 双补丁）；新增 Chrome 连续中文实时提交回归 E2E | 已归档 |
| 1.6.7 | 20 | 1,022,679 | 发布工程与合规收尾：全部 50 个自有源码文件加 SPDX 许可头（C-05）；自动生成确定性源码包（156 条目，C-07）与发布清单（O-10 部分）；CI 扩为 6 步并新增 51 项发布工具单测 | 已归档 |
| 1.6.8 | 21 | 1,030,871 | 日志保存与检索优化：2 MiB 分段并合并当前/滚动日志与事件；page-status 错误 ERROR；可复用 Index 后台筛选；刷新/清空确认/操作留痕/退出标记；JVM 224 | 已归档 |
| 1.6.9 | 22 | 1,055,519 | **离线模型导入（F-11：SAF 多选原始 `.gz`/ZIP、清单大小+SHA-256、原子缓存、配额/空间/互斥/取消/摘要）；WebView 启动前能力预检（S-06：`capability.html`、缺失能力阻断/重试/设置指引）；模拟器冒烟脚本 `android_smoke.py` 与可选 `ci.ps1 -SmokeAvd`（E-01 部分）；JVM 271、UiText 579、SPDX 58、源码包 165** | 已归档 |
| **1.7.0** | **23** | **1,059,615** | **工程加固：GitHub Actions 托管 CI（Windows/Ubuntu `host` + Ubuntu 临时密钥 `apk-smoke`）；跨平台构建/门禁（Windows PS5.1 与 WSL Linux PS7 实测）；Android Lint 包装器与 35 项单测（0 error / 41 warning）；CI 模型夹具下载器与 17 项单测；发布工具 52 项、SPDX 62、源码包 172；JVM 271、UiText 579** | **最近正式签名发布** |

当前 APK：`dist/TinyASR-Android-1.7.0.apk`，SHA-256 `b77e05b6fcc1ccfbc36c19198edcd8dc3e00626529f3a1e8c71c6e9fe314a942`（1,059,615 字节，versionCode 23），7 项权限，v2+v3 签名，签名证书 SHA-256 `b2f72800…65c7`（与 1.1.x 起一致，可覆盖升级并保留模型缓存、设置、已保存录音、时间轴、转写版本、识别上下文与界面语言偏好）。同时产出 `dist/TinyASR-Android-1.7.0-source.zip`（172 条目）与 `dist/TinyASR-Android-1.7.0-release.json`（源码包/清单自身哈希见发布清单）。上一版 1.6.9（1,055,519 字节 / `85b42115…`）与更早版本归档在 `dist/old/`。本版是原 v1.7.0 建议中的工程加固子集；E-02、U-05/U-06、F-10、E-04 尚未实施，已移至后续路线（C-08/S-09 已在 v1.8.2 关闭，U-04/U-07/S-10 已在 v1.8.1 关闭）。**2026-12-30 源码版本已升至 1.8.2（versionCode 26）**：`CHANGELOG`/`CHANGES`/`PRIVACY`/文档同步完成，临时密钥验证构建 **1,071,903 字节 / `29475e3f…`** 通过完整门禁（E2E/可复现/Lint 0 error 41 warning/93 步冒烟/发布工具 52/SPDX 67/源码包 177）；按用户决定，v2.0 前暂不提示、不推进正式签名发布，正式签名 APK 与 `dist/` 1.8.2 发布产物延后；上面的“当前 APK”仍指最近正式发布的 1.7.0。

> **当前源码与验证构建（未正式签名）**：v1.8.0/24、v1.8.1/25、v1.8.2/26 均已完成开发与临时密钥完整门禁；按用户决定，v2.0 前不提示、不推进正式签名发布，`dist/` 仍只保留最近正式签名的 1.7.0。当前源码验证构建为 **1.8.2/26**：APK **1,071,903 字节 / `29475e3f…`**（临时证书），候选验证包在 `build/verification/`，1.8.1 归档在 `build/verification/1.8.1/`。

### 0.2 代码规模现状

| 模块 | 行数 | 说明 |
|---|---:|---|
| `MainActivity.java` | 4601 | | WebView 宿主、权限、文件/分享导入、剪贴板与编辑、菜单/诊断/许可/更新、录音生命周期与后台策略、音频焦点；v1.4.0–1.4.2：录音库、时间轴字幕、内置播放器；v1.5.0：重新转写、版本管理、批量字幕、字幕文件分享；v1.5.1：识别上下文；v1.6.0：下载暂停/继续、通知权限、首启失败页、三步引导；v1.6.1：界面语言菜单/确认/阻止切换；v1.6.2：引擎错误弹窗/一键诊断包、`onEngineError`；v1.6.3：诊断搜索/筛选/分享、通知权限入口、大字体与无障碍；v1.6.4：页面就绪事件、`event()` JS 桥、`docAsset()` 英文文档切换、诊断对话框动态日志区/外层滚动；v1.6.5：脱敏复选框、可滚动确认框与两按钮；v1.6.8：日志对话框刷新/索引筛选/清空确认；v1.6.9：WebView 能力预检状态机/失败对话框、离线模型导入 SAF 入口/进度/摘要/取消；v1.8.1：下载 ETA/失败行内重试/本地化名称/下载时间与校验状态；v1.8.2：隐私与安全（敏感模式）对话框、`FLAG_SECURE` 应用 |
| `WebAssetServer.java` | 1247 | | 本地虚拟 https 源、模型单飞下载、SHA-256 清单校验、缓存与清理互斥、外部请求拦截；v1.6.0：暂停/继续、空间预检 +16 MiB、当前实例与下载状态；v1.6.1：`index_en.html` 资产与按界面语言选择中/英文页面，空间预检前确保缓存目录存在，错误文本经 `UiText.t()`；v1.6.4：`model_cache_hit`/`model_download` 阶段事件；v1.6.9：`capability.html` 资产、清单/缓存校验/验证标记入口、离线导入互斥（拒绝下载/删除/清空）与 `.importing` 清理；v1.8.1：`retryDownload()`、`isCachedVerified()`、网络 `VALIDATED`/`NOT_SUSPENDED` 判定 |
| `DownloadService.java` | 277 | | v1.6.0 新增：`dataSync` 前台服务，通知栏进度与暂停/继续/取消下载动作；500 ms 轮询并自动结束；v1.6.1：通知/渠道/动作文案经 `UiText.t()` 随界面语言切换；v1.8.1：通知中的模型名称使用 `ModelNames.label` |
| `DiagLog.java` | 711 | | 异步有界队列日志、JS 限频、滚动、脱敏展示；v1.6.2：诊断报告与 ZIP 导出；v1.6.3：诊断分享文件写入 cache/diagnostics；v1.6.4：`events.jsonl`/`events.old.jsonl`、`event()`/`readEvents()`、报告 Structured events 段；v1.6.5：`boolean redact` 报告/导出/分享重载与脱敏报告头；v1.6.8：单段 2 MiB 并合并当前/旧日志与事件、退出标记/`onTrimMemory`、报告 `Log retention:`；v1.8.0：增量快照缓存与分页数据复用；v1.8.2：删除旧版原始日志公共导出（不再写 `tinyasr-log-*.txt`） |
| `NativeMic.java` | 281 | 原生 AudioRecord 回退、音源/采样率协商、重采样、非阻塞读取与安全释放 |
| `BackgroundRecordingService.java` | 141 | | v1.2.1：`microphone` 类型前台服务 + 常驻通知（含停止动作）；v1.6.1：通知/动作文案经 `UiText.t()` 并随界面语言切换 |
| `AppSettings.java` | 180 | | 设置单一来源（后台策略 / 仅 Wi‑Fi / 缓存上限 / 首启标记；v1.4.0：自动保存/保留条数；v1.5.1：识别上下文；v1.6.1：`ui_language` 偏好 `auto`/`zh`/`en`；v1.8.2：敏感模式 `secure_screen`） |
| `PcmResampler.java` | 61 | v1.3.0：从 `NativeMic` 抽出的流式重采样（可单测） |
| `UiText.java` | 690 | v1.6.1 新增、后续扩充：纯 Java 原生映射（v1.8.2 共 633 条：625 条中文文案 + 8 条标点辅助）与界面语言解析/翻译，供全部原生模块调用 |
| `DiagnosticPack.java` | 42 | v1.6.2 新增、v1.6.4 扩展：纯 Java 确定性诊断 ZIP 构建（report.txt / page-diagnostic.json / tinyasr.log / events.jsonl），`DiagnosticPackTest` 50 项（含脱敏） |
| `DiagnosticRedactor.java` | 65 | v1.6.5 新增：纯 Java 诊断导出脱敏（设备标识/系统属性/UA/常见路径与文件名模式）；v1.8.0：相对路径/诊断文件名规则，`DiagnosticPackTest` 51 项（含脱敏断言） |
| `LogFilter.java` | 245 | v1.6.3 新增、v1.6.8 优化：纯 Java 诊断日志过滤（关键词/tag:/level: AND、堆栈续行、匹配/总数）；v1.6.8 可复用 `Index`；v1.8.0 增加 `Page`/`Index.page()` 每页 100 条分页，`LogFilterTest` 44 项 |
| `OfflineImportPolicy.java` | 155 | v1.6.9 新增：纯 Java 离线导入规则（原始文件名/ZIP 条目路径与元数据、单顶层目录布局、重复、字节/配额/空间计算）；`OfflineImportPolicyTest` 36 项 |
| `OfflineModelImporter.java` | 570 | v1.6.9 新增：Android 侧离线导入（SAF 读取、ZIP 暂存/预检、流式 SHA-256/精确大小、`.importing` 原子替换、验证标记、进度/取消/批量结果） |
| `WebViewCapabilityPolicy.java` | 88 | v1.6.9 新增：纯 Java WebView 预检判定（必需/可选能力、缺失/超时/提供方缺失/探测错误 fail-closed）；`WebViewCapabilityPolicyTest` 11 项 |
| `UiLocale.java` | 79 | v1.6.1 新增：读取 `ui_language` 与系统语言，包装 `Context`（资源 locale）并设置 `UiText` 语言 |
| `ResumePlanner.java` | 88 | v1.3.0：断点续传/重试决策状态机（23 项单测） |
| `QuotaPlanner.java` | 71 | v1.3.0：缓存配额 LRU 淘汰策略（8 项单测） |
| `RecordingNaming.java` | 100 | v1.4.0：录音文件名/时长/大小规则与净化（纯 JVM，30 项单测） |
| `RecordingStore.java` | 688 | | v1.4.0/1.4.1：录音库（WAV+JSON、列表、重命名、删除、裁剪、导出、分享意图、时间轴 segments）；v1.5.0：schema 2 转写版本、迁移；v1.6.1：导出提示经 `UiText.t()` |
| `RecordingProvider.java` | 184 | v1.4.0：只读 ContentProvider（`files/recordings` 白名单、拒绝路径穿越）；v1.5.0：新增 `/subtitles/<file>`；v1.6.3：新增 `/diagnostics/<file>` 分享诊断 ZIP 与 `application/zip` MIME |
| `SubtitleFormatter.java` | 164 | v1.4.1：`mm:ss`/`h:mm:ss`、SRT/VTT 生成与转义、带时间轴文本；v1.5.0：`mergeWithOffsets(paragraphs, gapMs)` 多片段偏移合并（纯 JVM，40 项单测） |
| `AllowedModels.java` | 53 | 41 个官方模型文件名白名单（由官方树生成） |
| `DownloadProgress.java` | 49 | v1.8.1 新增：纯 Java 下载 ETA 估算（两次进度采样间隔 <400 ms 或无进展返回 -1，完成返回 0）与 `m:ss`/`h:mm:ss` 格式化；16 项 JVM 断言 |
| `ModelNames.java` | 60 | v1.8.1 新增：41 个模型/组件的本地化显示名（中文/English，未知文件名回退原名）；供下载管理器、缓存列表、删除确认、Toast 与下载通知使用 |
| **Java 合计** | **10890** | 25 个 Java 类（v1.8.2；v1.6.7 起每个 Java 源文件带 2 行 SPDX 许可头/版权行；v1.8.0–v1.8.2 新增日志分页/缓存、下载体验与隐私收口；v1.6.8 合计 9,043 行）；工具：`prepare_web_assets.py` 1,301 行、`test_web_patch.py` 375、`e2e_web_test.py` 594、`ci.ps1` 209、`check_apk.py` 257、`package_apk.py` 37、`run-java-tests.ps1` 108、`check_manifest.py` 91、`gen_ui_text.py` 98、`build-apk.ps1` 138、`release_artifacts.py` 480、`test_release_artifacts.py` 290、`android_smoke.py` 973、`android_lint.py` 233、`test_android_lint.py` 130、`fetch_ci_models.py` 195、`test_fetch_ci_models.py` 132 行 |

### 0.3 问题修复进度

| 领域 | 条目数 | ✅ 已完成 | 🟡 部分完成 | ⬜ 待办 |
|---|---:|---:|---:|---:|
| 功能与可靠性（F） | 11 | 8 | 3 | 0 |
| UI / 体验（U） | 7 | 5 | 2 | 0 |
| 操作性 / 运维（O） | 10 | 9 | 1 | 0 |
| 安全性（S） | 10 | 9 | 1 | 0 |
| 版权合规（C） | 8 | 8 | 0 | 0 |
| 工程质量（E） | 6 | 2 | 4 | 0 |
| **合计** | **52** | **41** | **11** | **0** |

（统计口径：§1 问题清单逐条状态；不含 §8 新增发现 N-01～N-08。历史关闭：v1.5.0 录音 schema 2/版本/字幕，v1.5.1 识别上下文，v1.6.0 首启失败页/下载通知，v1.6.5 自动检测优先，v1.6.7 SPDX/源码包，v1.6.8 日志检索，v1.6.9 离线导入与 WebView 预检，v1.7.0 跨平台构建与 Android Lint，v1.8.0 日志缓存/分页/脱敏修复，v1.8.1 下载 ETA/行内重试/本地化缓存/网络判定（U-04/U-07/S-10），v1.8.2 移除旧版原始日志公共导出（C-08）与可选敏感模式（S-09）。当前为 F 8/3/0、U 5/2/0、O 9/1/0、S 9/1/0、C 8/0/0、E 2/4/0，合计 **41/11/0**。2026-12-30 v1.8.0/v1.8.1/v1.8.2 临时验证构建均通过完整门禁；按用户决定，正式签名发布延后至 v2.0 前，真机 64 项暂缓。当前 JVM 309、UiText 633（625 中文文案 + 8 标点）、SPDX 67、源码包 177。剩余路线见 §0.4、§9.3。）

### 0.4 下一步优先级（剩余工作）

| 优先级 | 事项 | 关联条目 |
|---|---|---|
| **P1（✅ 已完成于 v1.6.0）** | 系统级下载体验：通知栏进度与取消、暂停/继续、剩余空间前置检查——已交付 `DownloadService`（dataSync 前台服务，通知 43，暂停/继续/取消全部）、应用内暂停/继续、下载前 `StatFs` 检查（文件大小 + 16 MiB，不足 HTTP 507） | O-02 ✅、N-06 ✅、O-08 ✅ |
| **P1（首启/离线，v1.6.0/v1.6.5/v1.6.9 完成）** | 首启失败页的“重试/检查网络/离线指引”（v1.6.0）、自动检测优先（v1.6.5）与离线包导入（v1.6.9，SAF 原始 `.gz`/ZIP、清单校验、缓存互斥/配额/空间/取消/摘要）均已完成；**剩余**：分屏向导 | O-01 ✅、F-11 ✅、O-03 ✅ |
| **P1（v1.7.0 已交付工程部分）** | CI：本地六步 + 可选 `-WithLint`/`-SmokeAvd`；v1.7.0 新增 GitHub Actions 工作流（Windows/Ubuntu `host` + Ubuntu 临时密钥 `apk-smoke`）、跨平台构建/门禁（Windows PS5.1 与 WSL Linux PS7 实测）与 Android Lint（0 error / 41 warning），E-03 已关闭；**最近托管运行 run #12（1.8.1）通过**；**剩余**：托管 E2E 观测（当前 Windows/Ubuntu 均跳过）、专用 SAST、下载/转写自动化 smoke、Linux E2E 的 WAV 夹具、渠道包；发布签名自动化延后至 v2.0 前 | E-01 🟡、E-03 ✅、S-07 🟡、E-06 🟡、O-10 🟡 |
| **P2（验证收口）** | 持续观察托管 CI 运行（最近 run #12 通过；Windows/Ubuntu host 仍跳过 E2E）；评估/清理 41 条 Lint warning（不引入掩盖新问题的 baseline）；为 Linux E2E 提供外部 `--en-wav`/`--zh-wav` 路径；评估 Playwright 自带 Chromium 与 macOS；**v1.8.0/v1.8.1/v1.8.2 临时验证构建均通过完整门禁**（v1.8.2：APK 1,071,903 字节 / `29475e3f…`、JVM 309、UiText 633、SPDX 67、源码包 177）；按用户决定，正式签名发布延后至 v2.0 前；真机 64 项暂缓（用户反馈真机 1.7 运行正常可获取日志；不连接 adb/不直接安装 APK） | E-01 🟡、E-06 🟡、S-07 🟡 |
| **P1** | Web 补丁治理：契约测试已完成（v1.4.3）；剩余：注入钩子/结构收敛、上游 i18n 化 | E-02 🟡 |
| **P2** | 页面级多轮转写历史（默认关）。识别上下文/热词偏置已完成（v1.5.1：三路径调用 WASM set_context；准确率增益需人工样本）；v1.5.0 已提供 schema 2 版本、重新转写、批量字幕与字幕文件分享 | F-10 🟡 |
| **P2（已完成于 v1.8.2）** | 隐私与安全收口：菜单新增“隐私与安全（敏感模式）”，默认关闭，开启后 `FLAG_SECURE` 阻止截屏/录屏与最近任务预览，偏好仅本机 `secure_screen`；移除旧版原始日志公共导出（不再写 `tinyasr-log-*.txt`），诊断包下载/分享与复制保留 | S-09 ✅、C-08 ✅ |
| **P2** | 无障碍与视觉：真实 TalkBack 全流程、真机小屏/分屏、字体 200%；设计 token、动效、空状态插画与 Material 3 迁移 | U-05 🟡、U-06 🟡 |
| **P2** | 构建可复现（v1.4.3）、源码包自动产出（v1.6.7）与 SPDX 头（v1.6.7）已完成；剩余：跨机/托管 CI 复现、渠道包；发布签名自动化延后至 v2.0 前 | N-01 ✅、C-05 ✅、C-07 ✅、O-10 🟡 |
| **P2/P3** | 可靠性与安全细节：蓝牙 SCO/输入设备选择与真机路由矩阵、后台/跨进程状态对账与遥测、原生统一采集（v2.0 方向）；启动前 WebView 能力探测（v1.6.9）、网络能力校验（v1.8.1）与可选敏感模式（v1.8.2）已完成 | F-08 🟡、E-04 🟡、F-07 🟡 |
| **P3** | 原生 Rust 引擎 NDK/JNI（脱离 WebView 音频与版本依赖） | v2.0 |

> v1.4.2 之后的详细优先级分析、版本路线、关键设计与风险门禁见 **§9**。

---

## 1. 问题清单（按领域，含状态）

> 状态说明：✅ 已完成（附落地版本）/ 🟡 部分完成（说明剩余部分）/ ⬜ 待办。

### 1.1 功能与可靠性

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| F-01 | P0 | 切后台不停止原生录音（v1.1.0 时 `onPause` 仅暂停 WebView） | ✅ 1.1.1 + 1.2.1 | 默认停止并释放麦克风；新增可选“继续录音（前台服务 + 通知）”；两模式均受音频焦点/耳机拔出保护 |
| F-02 | P0 | `NativeMic.stopLocked()` 先 stop 后 join 仍可能 release 竞态 | ✅ 1.1.1 | 改 `READ_NON_BLOCKING` 轮询；等待采集线程退出后再 `release()`，超时只记录不释放 |
| F-03 | P0 | 模型下载仅校验 `Content-Length`，无哈希；GitHub 回退用 `main` | ✅ 1.1.1 | 固定 HF revision `fd84d0d9…`；`assets/model-manifest.json`（41 文件 size+SHA-256）；不符即丢弃并回退下一源；旧缓存首次使用也校验并写 `.verified` |
| F-04 | P0 | 同文件并发无锁、`.part` 共用；清缓存与在途下载竞争 | ✅ 1.1.1 | per-file 单飞（其余请求等待复用）；清理前取消并最多等待 6 秒、期间新请求 503；启动清理残留 `.part` |
| F-05 | P1 | 下载不可续传/取消/通知/仅 Wi‑Fi | ✅ 1.3.0 | `Range`+`If-Range` 断点续传、按文件取消（保留 `.part`）、429/5xx 指数退避重试、仅 Wi‑Fi 开关、应用内进度面板；系统通知栏进度已由 v1.6.0（O-02）补齐 |
| F-06 | P1 | 版本号三处来源可能不一致 | ✅ 1.1.1 | 统一读 `PackageManager`；构建脚本默认值与包内版本一致（当前 1.6.7 / 20） |
| F-07 | P1 | 页面 `openMic` 包装依赖对 `getUserMedia` 的临时替换 | 🟡 1.2.0 | 已加 raw→默认参数重试、失败释放音轨、原生回退兜底；**剩余**：长期改为原生统一采集（v2.0） |
| F-08 | P1 | 音频焦点/来电/耳机拔出/蓝牙路由未处理 | 🟡 1.2.0 | 已实现 `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` + `ACTION_AUDIO_BECOMING_NOISY` 自动停录；**剩余**：输入设备选择、蓝牙 SCO、真机路由矩阵 |
| F-09 | P1 | 无 DocumentsUI 时无法导入文件 | ✅ 1.2.0 | `ACTION_OPEN_DOCUMENT`→`GET_CONTENT` 兜底；新增 `ACTION_SEND` 分享导入（3 种 URI 来源） |
| F-10 | P2 | 无历史/导出/分享结果/热词 | 🟡 1.2.0 / 1.4.0 / 1.4.1 / 1.4.2 / 1.5.0 / 1.5.1 | 已支持分享**导入**音频、WAV 保存/录音库、时间轴、SRT/VTT 导出与文本分享、内置播放器（v1.4.x）；v1.5.0 新增 schema 2 转写版本（每录音最多 10 个）、重新转写 WAV、版本切换/删除、全部片段 ZIP、合并 SRT、字幕 `.srt/.vtt` 文件分享；v1.5.1 新增识别上下文（关键词/说明/相关文本/强度 0.5–3.0，默认 1.5），在 start/replay/file 三路径调用 `tinyasr_*_set_context`。**剩余**：页面级多轮转写历史（默认关）；偏置对准确率的增益需人工样本验证 |
| F-11 | P2 | 首启必须联网下载基础/语言模型 | ✅ 1.6.9 | “下载与缓存 → 导入离线模型”：系统文件选择器选择官方原始 `.gz`（可多选）或 ZIP（根/单一顶层目录）；按 `AllowedModels`/`model-manifest.json` 校验精确大小与 SHA-256，`.importing` 临时文件校验后原子写入 `.verified`；未知名称/路径穿越/重复/越界条目/超限/空间或配额不足拒绝，已有有效缓存跳过，损坏缓存仅成功后替换；导入期间拒绝下载/删除/清空；模拟器无网络验证 ZIP+原始多选+限额/路径穿越拒绝+离线重启转写；真机 D-O1～D-O4 待验证 |

### 1.2 UI / 体验

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| U-01 | P1 | 原生标题与网页 h1/副标题重复 | ✅ 1.1.1 | 隐藏网页 `main > h1/.sub`，由原生顶栏统一显示 |
| U-02 | P1 | 模型/语言下拉为英文长名 | ✅ 1.2.0 | 38 个中文模型名映射；下拉与下载/加载状态中文 |
| U-03 | P1 | 主操作不聚焦、按钮换行、诊断按钮 36dp | ✅ 1.2.0 | 网格布局：录音按钮独占整行 56dp + 阴影；语言独占整行；两次要操作并排；菜单按钮 48dp |
| U-04 | P1 | 缺状态可视化（下载进度、录音时长、电平、失败重试） | ✅ 1.2.0–1.8.1 | 已有录音状态条（计时/电平）、结果字数、下载/加载状态卡与页面下载进度；v1.6.0 新增应用内按项暂停/继续/取消、系统通知栏进度与首启失败页重试；**v1.8.1** 下载管理器按刷新进度显示 ETA（`DownloadProgress`，样本不足或无进展不显示），失败/取消/遗留暂停条目提供行内“重试”（复用原校验/续传/单飞/配额流程）；`DownloadProgressTest` 16 项 |
| U-05 | P1 | 无障碍不足（TalkBack、字体 200%、深色、横屏） | 🟡 1.6.5 | 已做深色模式、48dp 触控、文本可选；v1.6.3：主界面/对话框按钮自适应字号与两行、≥48dp、标题无障碍标题、WebView/加载进度 contentDescription、诊断搜索换行/计数 live region；200% 字体在模拟器验证；v1.6.4：英文标签缩短、诊断对话框动态日志区+外层滚动；v1.6.5：下载/分享确认框改为可滚动正文+脱敏复选框+页内两按钮，模拟器验证 150% 字体。**剩余**：真实 TalkBack 全流程走查、真机小屏/分屏、设计 token |
| U-06 | P2 | 视觉与原生/网页风格混搭，无品牌与关于入口 | 🟡 1.1.1/1.2.1 | 已加“菜单 → 功能与更新/开源许可/隐私政策”与状态行；**剩余**：设计 token 统一、动效、空状态插画、Material 3 迁移 |
| U-07 | P2 | 模型缓存弹窗仅纯文本文件列表 | ✅ 1.3.0–1.8.1 | 已显示条目名/大小/合计与下载/暂停/继续/取消；缓存项可点击、确认后按项删除并可设缓存容量上限。**v1.8.1**：下载中/失败/缓存列表/通知/删除确认使用 `ModelNames` 本地化名称（41 个模型/组件，中文与 English）；缓存条目显示本地化名称、大小、下载时间（文件 mtime `yyyy-MM-dd HH:mm`）与校验状态（`.verified` 与清单 SHA-256 匹配显示“已校验”，否则“待校验”）；模拟器实测列表与删除确认 |

### 1.3 操作性 / 易用性 / 运维

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| O-01 | P1 | 首启失败仅显示技术错误、无重试 | ✅ 1.6.0 | 完成：v1.3.0 首启三步引导与中文错误提示；**v1.6.0** 新增原生“首次准备未完成/模型/组件准备失败”对话框（错误摘要 + 可操作建议 + 重试/网络设置/离线说明，15 秒去重），`retryPageLoad()` 重载页面，`openNetworkSettings()` 跳系统无线设置，`showOfflineGuideDialog()` 说明首次准备/下载与存储/离线使用/隐私；三步引导重写为“准备模型与下载 → 麦克风与权限 → 开始使用与隐私”，支持下一步/跳过/完成/查看功能清单 |
| O-02 | P1 | 下载无仅 Wi‑Fi/通知/暂停 | ✅ 1.6.0 | 完成：v1.3.0 已有仅 Wi‑Fi 开关、取消、进度面板、续传、限额与按项删除；**v1.6.0** 新增 `DownloadService`（`dataSync` 前台服务）通知栏进度与暂停/继续/取消下载动作、应用内下载项暂停/继续、下载期间切后台不暂停 WebView、首次下载请求通知权限；通知权限拒绝时下载继续 |
| O-03 | P1 | 自动模式可能先下默认语言包再切换 | ✅ 1.6.5 | 首次无已保存语种时先采集并本机缓冲音频、tinylid 检测后再仅下载/加载检测语种并通过 replay 回填；停止无可信结果时回退最可能/已记住/默认语种；已保存语种保留即时预加载；Chrome 虚拟麦克风 3 场景验证只请求正确语言包 |
| O-04 | P1 | 后台/锁屏/切应用行为不可预期 | ✅ 1.2.1 | 录音期间保持屏幕常亮；默认切后台停止并提示；可选前台服务继续录音（含通知停止按钮） |
| O-05 | P1 | 权限永久拒绝无引导 | ✅ 1.2.0 | 弹窗“重新授权/去设置/取消”+ 直达系统设置；抑制重复请求导致的权限框叠加 |
| O-06 | P1 | 容器缺文件选择器时无法导入 | ✅ 1.2.0 | `GET_CONTENT` 兜底 + 分享导入 + 明确提示 |
| O-07 | P2 | 诊断日志不可搜索/分享、主线程 I/O、缺少脱敏 | ✅ 1.6.5 | 已异步读写、限频、隐私确认、关于入口；v1.6.3 搜索/筛选/分享/两行按钮；v1.6.4 `events.jsonl` 结构化阶段事件；v1.6.5 `DiagnosticRedactor` + 下载/分享确认框脱敏选项（隐藏设备标识/系统属性/UA/常见路径与文件名），默认不勾选；JVM 20 项脱敏断言与模拟器导出对比；v1.6.8 日志段 2 MiB 并合并旧段/事件、错误级别修正、Index 后台筛选、刷新/清空确认/操作留痕（模拟器验证）；**v1.8.0（临时验证构建通过；正式签名延后至 v2.0 前）**：`DiagLog.snapshot()` 增量缓存、分页（每页 100 条）与只复制当前页，修复脱敏导出相对路径与事件流泄漏，`android_smoke.py` 全按钮验证（模拟器通过） |
| O-08 | P2 | 缓存无法按语言删除、无容量上限、清理与下载竞争 | ✅ 1.3.0 / 1.6.0 | 按项删除、容量上限（60/150/300/600/1200/不限）+ LRU 淘汰（必需组件与在途下载受保护）、清理与下载互斥；**v1.6.0 完成剩余项**：`serveModel()` 下载前用 `StatFs` 检查“文件大小 + 16 MiB”余量，不足返回 HTTP 507 与中文提示并写日志；页面读取服务端错误体 |
| O-09 | P2 | 无关于页/更新说明/许可入口 | ✅ 1.1.1 + 1.2.1 | “菜单 → 功能与更新（版本更新信息/功能清单/后台录音说明）”；许可/隐私/第三方通知齐全 |
| O-10 | P2 | 分发运维：密钥入库、无 CI、无渠道 | 🟡 1.1.1–1.7.0 | 已移出密钥/口令（环境变量注入）、`.gitignore`；v1.6.7 新增发布清单 `dist/TinyASR-Android-<version>-release.json` 与第 6 步门禁；**v1.7.0 新增只读 GitHub Actions 工作流（`host` + `apk-smoke`）与固定校验的模型夹具下载；`apk-smoke` 仅使用 Ubuntu 临时测试密钥、不上传 APK，不是发布密钥**；**首次托管运行 run #9（2026-12-30）已通过**；**剩余**：渠道包（如 GitHub Release/AAB）、发布签名自动化与 Secret 注入 |

### 1.4 安全性

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| S-01 | P0 | 模型无内容校验、源未固定 | ✅ 1.1.1 | HTTPS + SHA-256 清单 + 固定 HF revision；校验失败不落盘；缓存复用前亦校验 |
| S-02 | P0 | 签名密钥与口令入库 | ✅ 1.1.1 | 密钥移出仓库（`TINYASR_KS_PATH`/`TINYASR_KS_PASS` 注入）；文档不再含口令；`.gitignore` 排除 |
| S-03 | P1 | WebView 未加固（无 CSP、外部请求、桥面过大） | ✅ 1.1.1 | CSP（meta + 响应头）、非本地主机请求 403 并记录、关闭 file URL 跨域/表单/定位/数据库、JS 桥 4 方法 + 受信页面校验、`EXTRA_IS_SENSITIVE` |
| S-04 | P1 | 日志含设备信息且可被页面无限刷 | ✅ 1.1.1/1.2.0 | 页面日志限频 20 行/秒；保存前隐私确认弹窗；显示时清理控制字符 |
| S-05 | P1 | 主线程同步 I/O | ✅ 1.1.1 | 单写线程 + 有界队列；查看/复制/保存移至 `ioExecutor`；崩溃栈同步落盘 |
| S-06 | P1 | 未探测 WebView 能力 | ✅ 1.6.9 | 启动主页面之前本地只读 `capability.html` 检测 WebAssembly/Worker/fetch/Blob/TextDecoder/AudioContext/AudioWorklet/OfflineAudioContext 等必需能力；`mediaDevices`/`SharedArrayBuffer` 可选（原生/单线程回退）；提供方缺失/超时/异常/缺能力 fail-closed 并显示“重试/打开 WebView 设置/退出应用”；不授予探针 JS 桥信任；模拟器 WebView 124 约 0.17 秒通过；`WebViewCapabilityPolicyTest` 11 项；真实旧 WebView 负向 UI D-W2 待验证 |
| S-07 | P1 | 发布门禁缺失 | 🟡 1.4.3–1.7.0 | v1.4.3 新增 `tools/check_apk.py`（版本、精确权限集、provider、v2+v3、证书指纹、zipalign、无模型、资产/文档一致性）并接入 `ci.ps1`；**v1.7.0 新增 Android Lint（`tools/android_lint.py`，当前 0 error / 41 warning；`ci.ps1 -WithLint`）并在 GitHub Actions `host` 中启用**；**首次托管运行 run #9 已通过**；**剩余**：专用 SAST、签名/发布自动化 |
| S-08 | P1 | TTS 样例与日志公共目录 | ✅ 1.1.1 | 移除 Microsoft TTS 样例（E2E 运行时合成）；日志导出前提示 |
| S-09 | P2 | 剪贴板/截屏敏感 | ✅ 1.8.2 | 已标记 `EXTRA_IS_SENSITIVE`；v1.8.2 新增可选敏感模式（默认关闭，本机 `secure_screen` 偏好），主窗口设置 `FLAG_SECURE` 阻止截屏/录屏并隐藏最近任务预览；菜单“隐私与安全（敏感模式）”可切换；Android 15 ATD 验证窗口标志与冷启动持久化，真机表现暂缓验证。 |
| S-10 | P2 | 网络校验/脏缓存 | ✅ 1.3.0/1.8.1 | 已做 `.part` 清理、原子改名、大小校验、429/5xx 指数退避与续传一致性校验；**v1.8.1**：`hasUsableNetwork()` 要求活动网络同时具备 `NET_CAPABILITY_INTERNET`、`NET_CAPABILITY_VALIDATED`、`NET_CAPABILITY_NOT_SUSPENDED`，未验证或挂起网络不会开始下载 |

### 1.5 版权、开源许可与合规

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| C-01 | P0 | 无应用内 GPL/源码获取入口与修改说明 | ✅ 1.1.1 | “菜单 → 开源许可与声明”（GPL-3.0 全文、修改说明）+ `CHANGES.md`（GPLv3 §5(a)）；关于页含上游 commit 与源码说明 |
| C-02 | P0 | 缺 Silero/Whisper/YODAS 第三方通知 | ✅ 1.1.1 | `THIRD_PARTY_NOTICES.md`（MIT 全文、CC BY 3.0 署名）打进 APK 并可查看 |
| C-03 | P0 | Microsoft TTS 样例音频入库 | ✅ 1.1.1 | 删除 `samples/`；E2E 运行时合成到临时目录或 `--en-wav/--zh-wav` |
| C-04 | P1 | 未声明非官方 | ✅ 1.1.1 | 副标题、关于页、README 均标注非官方、无隶属/背书；未使用 Telegram 标识 |
| C-05 | P1 | 新代码无 SPDX 版权头 | ✅ 1.6.7 | 全部 50 个自有源码文件（20 个 `app/src/main/java` Java、16 个 `tools/java-tests` Java、11 个 Python 工具、3 个 PowerShell 脚本，含本版新增 2 个发布工具）均已带 `SPDX-License-Identifier: GPL-3.0-or-later` 与版权行；`gen_ui_text.py` 模板同步；`release_artifacts.py --check-spdx` 与 51 项工具单测校验；上游文件未改 |
| C-06 | P1 | 无隐私政策/权限说明 | ✅ 1.1.1/1.2.1 | `PRIVACY.md` + 应用内可查；权限用途、网络接收方、日志范围均写明 |
| C-07 | P2 | 未随包提供对应源码/复现说明 | ✅ 1.6.7 | `tools/release_artifacts.py` 在 CI 第 6 步自动生成 `dist/TinyASR-Android-<version>-source.zip`：Android 工程 + 上游源码快照（基线 `39021c5` + v1.6.2/v1.6.6 补丁）+ `SOURCE-README.md`（构建/复现说明与路径敏感边界）+ `SOURCE-MANIFEST.sha256`；固定时间戳/排序、两次生成字节一致；不含模型与签名密钥 |
| C-08 | P2 | 日志导出到公共 Downloads | ✅ 1.8.2 | 导出前隐私提示 + 清单说明；v1.6.2 起主路径为诊断包（可分享）；v1.8.2 删除无调用方的旧版原始日志公共保存路径（`DiagLog.export(Context)` 与 5 条死文案），不再生成公共 `tinyasr-log-*.txt`；历史已导出文件由用户自行删除。 |

### 1.6 工程质量、测试与构建

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| E-01 | P1 | 无自动化测试/CI | 🟡 1.3.0–1.8.1 | 已有 JVM **309 项**、`check_manifest.py`、Playwright E2E（含虚拟麦克风实时检测与连续中文提交）、`test_web_patch.py`（中文 62 必需 + 11 禁止、英文 23 标记、i18n 633 条/97 替换）、`ci.ps1 -CheckRepro`（默认 6 步；第 6 步 SPDX/源码包/发布清单 + 52 项工具单测；可选 `-SmokeAvd` 与 `-WithLint`）；GitHub Actions（Windows/Ubuntu host + Ubuntu 临时密钥 apk-smoke；最近 run #12 通过）；Android Lint 0 error / 41 warning；`android_smoke.py` 93 次 UI 操作（Android 15 ATD）；SPDX 67、源码包 177。**剩余**：专用 SAST、更完整的下载/转写/模拟器自动化、跨平台 E2E（Linux/macOS）、托管 E2E 观测。 |
| E-02 | P1 | Web 补丁依赖英文文案逐条替换（现约 48 条） | 🟡 1.4.3–1.8.2 | `tools/test_web_patch.py`：确定性重生成并与仓库比对、中文页 **62 个必需 + 11 个禁止标记**、英文页 **23 个必需**、中英文各 6 个脚本块 `node --check`；`prepare_web_assets.py` 支持 `--src/--out` 并生成 `index_en.html`（`tools/web_i18n_en.json` **97 条**替换）；另校验 **633 条**原生映射（625 条中文文案 + 8 条标点辅助）覆盖全部中文 Java 字面量/包裹/译文/占位符。**剩余**：把逐条替换收敛为注入钩子/结构化补丁，或上游 i18n 化；v1.8.2 未改页面补丁。 |
| E-03 | P1 | 构建仅 Windows + 手工 SDK，无 Lint | ✅ 1.7.0 | v1.4.3 脚本化构建/CI/可复现；**v1.7.0 跨平台**：构建/门禁脚本按平台选择工具后缀、路径、Python 启动器与 PowerShell 主机（Windows PS5.1 完整发布门禁；WSL Ubuntu 22.04 PS7.7.1 主机门禁、临时密钥 APK 构建与 `check_apk.py` 通过；macOS 未测），并新增 `tools/android_lint.py` 与 `ci.ps1 -WithLint`（0 error / 41 warning，35 项包装器单测）。无 Gradle/手工 SDK 为既定设计选择；首次托管运行 run #9 已通过。 |
| E-04 | P1 | 崩溃恢复与错误边界 | 🟡 1.6.2 | 已完成：`onRenderProcessGone` 重建、全局异常落盘、下载/导入异常可读提示、v1.6.2 引擎错误自动停录/释放麦克风/保留文字/重建 Worker + 原生弹窗 + 诊断包。**剩余（未完成）**：后台/跨进程崩溃的状态对账、遥测指标 |
| E-05 | P2 | 日志非结构化、无耗时指标 | ✅ 1.6.4 | v1.6.4 `events.jsonl` 已记录页面就绪/模型下载/缓存/加载/首字延迟阶段耗时（不记正文/音频）；应用日志主体仍为文本格式但关键阶段已机读；v1.6.5 保持 |
| E-06 | P2 | E2E 脚本仅 Windows 且依赖本地模型目录 | 🟡 1.7.0 | 已改为运行时合成音频 + 参数化路径；`tools/e2e_web_test.py` 增加 `CHROME_PATH`/PATH Chrome 发现；**v1.7.0 新增 `tools/fetch_ci_models.py`（按 manifest 固定 revision/大小/SHA-256 下载 4 个 E2E 模型，17 项单测）并接入 GitHub Actions**；**剩余**：Linux/跨平台 E2E（无 SAPI 语音时需外部 `--en-wav/--zh-wav`，Linux 当前跳过）、Playwright 自带 Chromium 路径与托管 E2E 观测 |

---

## 2. 已完成能力的实现要点（供维护参考）

### 2.1 后台录音策略（v1.2.1）

- 策略存 `SharedPreferences`（`settings.bg_policy`）：`stop`（默认）/ `continue`。
- `onPause`/`onStop` → `handleLeavingForeground()`：
  - `stop`：`stopActiveRecording()`（停原生采集、释放麦克风、撤焦点、反注册耳机广播、停前台服务、通知页面复位）。
  - `continue`：启动 `BackgroundRecordingService`（`foregroundServiceType=microphone`，常驻通知带“停止录音”动作），**不调用 `webView.onPause()`**，保证 JS 继续接收音频块。
- 两种模式统一受 `AUDIOFOCUS_LOSS*`、`ACTION_AUDIO_BECOMING_NOISY`、手动停止约束。
- 权限：`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE`、`POST_NOTIFICATIONS`（仅继续模式使用；未授权时提示仍录音但无停止按钮）。
- 实测：继续模式后台 `chunks 50→550 / 8.8 s` 持续采样，`dumpsys notification` 显示 `FOREGROUND_SERVICE`；停止模式 `AudioRecord stopped; totalSamples=28416`，之后无采样。

### 2.2 模型完整性（v1.1.1）

- `tools/build_model_manifest.py` 从固定 HF 快照生成 `assets/model-manifest.json`（41 文件 size+SHA-256，revision 固定）。
- 下载：`hf-mirror.com` → `huggingface.co`（同 revision）；边写 `.part` 边算摘要；大小/哈希不符即删并回退；通过后原子改名 + 写 `<file>.verified`。
- 旧缓存无标记时首次访问完整校验并补写；校验失败删除重下。

### 2.3 诊断与合规（v1.1.1 / v1.2.1）

- 日志：`DiagLog` 单写线程 + 4096 队列 + 丢弃计数；页面日志 20 行/秒；滚动 1.5 MB；导出前隐私确认；显示清理控制字符。
- 合规：`LICENSE`、`THIRD_PARTY_NOTICES.md`、`CHANGES.md`、`PRIVACY.md`、`CHANGELOG.md` 均在包内，且通过“菜单”可离线查看。

### 2.4 录音文件管理（v1.4.0）

- **命名**：`RecordingNaming.buildFileName()` → `rec-yyyyMMdd-HHmmss[-lang]-<dur>s.wav`；同名 `.json` 侧车（name/lang/durationSec/savedAt/可选 transcript）。纯 JVM 规则，`RecordingNamingTest` 30 项断言。
- **导出 WAV**：页面 `__tinyasrStartWavPrep()` 复用上游 `wav(recAudio)` 生成 `Uint8Array`；原生 `pullWavChunks()` 通过 `evaluateJavascript` 按 512 KiB（base64）分片拉取，逐个解码写入 `files/recordings/`，校验累计字节数 == 分片长度，成功后写 JSON 并触发裁剪。
- **默认不落盘**：`AppSettings.autoSaveRecording()` 默认 `false`；`stopMic()` 通知 `onRecordingStopped`，原生仅在开启时保存；`recordingKeepCount()` 默认 100（`pruneTo` 删除最旧）。
- **录音库 UI**：`showRecordingsDialog()` 列表（名称/时长/大小/语种/含转写）；`showRecordingActions()`：播放（`ACTION_VIEW`）、分享 WAV、分享 `.txt`、导出、重命名（只改 JSON 显示名）、删除；清理支持保留 10/50/200 或全部；“录音文件设置”用自定义垂直按钮列表（避免 `setMessage` 与 `setItems` 互斥导致选项不可见）。
- **分享**：自实现只读 `RecordingProvider`（authority `com.tinyasr.mobile.files`，`exported=false`，`grantUriPermissions=true`，仅服务 `files/recordings/` 下常规文件）；`ACTION_SEND` 带 `EXTRA_STREAM`、`ClipData` 与读取授权；`.txt` 侧车在分享时生成，删除录音时一并删除。
- **导出**：API 29+ 通过 MediaStore 写入公共 `Music/TinyASR/`（免存储权限）；API 26–28 先尝试公共 Music，失败回退到应用专属外部 `Android/data/com.tinyasr.mobile/files/Music/TinyASR/`（该回退未在设备验证）。
- **实测**：见 `TEST-REPORT.md` §v1.4.0（保存/列表/重命名/导出哈希一致/分享面板/删除/自动保存/重启持久化/裁剪 11→10/清空全部）。

### 2.5 转写时间轴与字幕（v1.4.1）

- **数据来源**：上游 `tinyasr_session_push/finish` 返回的 `words[{text,start,end}]`（秒），页面 `paras`（已提交段落）与 `openW/tail`（未提交词）；未改动引擎/WASM。
- **分段规则**（`prepare_web_assets.py` 注入的 `tlSegments`）：句末标点 `.?!。！？…`（可跟引号/括号），或相邻词间隔 ≥0.9 s，或单句 ≥14 s / ≥120 字时断开；词间空格仍按上游 `join` 规则（中文无空格）。
- **渲染**：覆盖 `renderFrozen()`/`show()`；每个已提交段落渲染为 `.tl-para`（片段序号 + 起止时间 + 句数），每句 `.tl-seg`（左侧时间按钮 `.tl-ts` 显示 `mm:ss → mm:ss`，右侧 `.tl-text` 为可点击的词 `.w.click`，保留 `data-t`/`data-p` 与上游 `#player` 回放）；未提交词渲染为 `.tl-live`（“识别中”+光标）；`#player` 的 `timeupdate` 高亮当前句 `.active`，上游逻辑继续高亮当前词 `.now`；高度/时间颜色用上游 CSS 变量（深色模式自动适配）。
- **原生接口**：`__tinyasrTimelineData()` → `{paragraphs:[{index,startMs,endMs,segments:[{startMs,endMs,text}]}],segmentCount}`；`__tinyasrGetTimelineEncoded()` / `__tinyasrRecordingTimelineEncoded()` 返回 `encodeURIComponent(JSON)`，避免跨 `evaluateJavascript` 传输大段非 ASCII 文本；`__tinyasrGetPlainText()`/`__tinyasrGetTextEncoded()` 不变。
- **原生导出**：`MainActivity.showTimelineMenu()` 解析全部片段：复制带时间轴文本（全部片段，`[mm:ss - mm:ss] 文本`，片段间空行）；导出 SRT/VTT（当前片段）；`showRecordingSubtitleChooser()` 从录音 `.json` 的 `segments` 导出 `<显示名>.srt|.vtt` 或复制带时间轴文本；`writePublicText()` 在 API 29+ 经 MediaStore 写 `Download/TinyASR`（免权限），8–9 回退到应用专属外部 `files/Download/TinyASR`。`SubtitleFormatter`（纯 JVM）：`clock/clockEnd/srtTime/vttTime/taggedText/toSrt/toVtt/cleanText/vttEscape`，Segment 规范化（负值归零、结束 ≤ 开始 → +300 ms），SRT 连续编号/跳过空句，VTT 头与 `& < >` 转义。
- **录音关联**：`saveCurrentRecording()` 在写出 WAV 后读取 `currentTimelineJsonOrNull()`（`__tinyasrRecordingTimelineEncoded`，最后一段），`RecordingStore.writeMeta(..., transcript, segmentsJson)` 将 `segments`（最多 4,000 条）写入 `.json`；`RecordingStore.list()` 读出 `segmentsJson`/`hasTimeline`；`rename()` 保留 `segments`；无 `segments` 的旧录音不显示导出操作。
- **实测**：见 `TEST-REPORT.md` §v1.4.1（Chrome E2E 中英文时间轴与点击回放；设备端真实 TTS 分享导入后的时间轴显示、SRT 197 B/3 条、VTT 199 B/3 条、复制 145 字符；录音库注入 segments 后导出 112 B/2 条、重命名保留；静音自动保存路径正常）。

---

### 2.6 录音库内置播放与体验打磨（v1.4.2）

- **内置播放器 UI**：`playRecording()` 用 `AlertDialog` + `LinearLayout` 构建“播放 · <显示名>”：位置 `mm:ss / mm:ss`（等宽）、`SeekBar`（max=真实时长；用户拖动期间 `playerTracking` 阻止 tick 覆盖；松手若暂停则开始）、`dialogButton("暂停/播放/重新播放")`、逐句 `TextView` 行（`开始 – 结束  文本`，`bg_btn`；当前句 `bg_btn_primary` + 白字）、`ScrollView`（高度 min(320dp, 屏高 36%, 14dp + 句数×62dp)）；旧版无 `segments` 时只显示说明与控制。
- **MediaPlayer 生命周期**：`openPlayer()` 创建 `MediaPlayer`，`setAudioAttributes(USAGE_MEDIA, CONTENT_TYPE_SPEECH)`，`setDataSource(this, RecordingProvider.uriFor(...))`，同步 `prepare()`；真实时长回填 `playerDurationMs`/SeekBar max；`playerTick` 每 200 ms 读 `getCurrentPosition()`，更新位置/进度并调用 `highlightPlayerRow`（按 `startMs` 找当前句；`[rec] player active row=N` 仅在变化时写日志）；`onCompletion` → 按钮“重新播放”；`onError` → 提示并关闭；`onPause` 暂停；对话框 dismiss、打开新播放器前、`onDestroy` 均调用 `releasePlayer()`；准备失败时释放 `MediaPlayer` 并提示。
- **跳句**：`selectPlayerRow(i)` → `player.seekTo(seg.startMs)`，更新位置与高亮并滚动该行，若暂停则 `start()` 并重新调度 tick；日志 `player seek row=i at=K ms; playing=...`。
- **字幕文本分享**：`shareSubtitleText(segments, vtt, baseName)` 以 `ACTION_SEND` + `text/plain` + `EXTRA_TEXT`/`EXTRA_SUBJECT`（文件名主题）拉起系统分享面板；`subtitleFileName()` 统一导出/分享命名；页面时间轴菜单与录音库字幕菜单均扩展为 5 项；日志 `[timeline] shared subtitle text: <name> (<bytes> bytes, cues=N)`。
- **底部“时间轴”按钮**：`activity_main.xml` 末行新增 `btn_timeline`（weight 0.95、`@string/btn_timeline` = 时间轴），`onCreate` 绑定 `showTimelineMenu()`；设备 uiautomator 四按钮中心 163/436/684/934 px，单行完整文本。
- **页面自动滚动**：`#player` `timeupdate` 中每次比较 `.tl-seg.active` 与 `#out` 的 `getBoundingClientRect()`，若当前句不在可视区则 `#out.scrollTop += (ar.top - or.top) - 10`；因此视口变化或手动滚动后仍跟随当前句。E2E 用 `minHeight=60px; maxHeight=120px` 的 `#out` 验证英文 `scrollTop=106`、中文 `48`，当前句均完整可见（top≈49/bottom≈104）。
- **实测**：见 `TEST-REPORT.md` §v1.4.2（MediaPlayer 完整播放 22,080/26,304 ms、跳句 1,500 ms、高亮 row 0→1、暂停 734/2,358 ms、续播 2,573 ms、旧录音说明；字幕分享 SRT 197 B/3 句与 VTT 126 B/2 句触发系统 chooser；最终 APK 版本 1.4.2 (9) 与内置 1.4.2 日志）。

---

### 2.7 发布工程与验证门禁（v1.4.3）

- **补丁契约测试**（`tools/test_web_patch.py`，195 行）：`prepare_web_assets.py` 新增 `--src/--out`；测试从上游 `web/` 在临时目录生成两次，断言字节一致、与仓库 `assets/web/index.html`（89,092 字节、SHA-256 `80194fcf…`）一致；检查 33 个必需标记（CSP、中文化、全部 `__tinyasr*` helper、stop 钩子、时间轴渲染/自动滚动、关键 DOM 与隐藏保存按钮等）与 9 个禁止的上游英文/旧按钮标记；有 Node 时 `node --check` 6 个脚本块。上游源码缺失时退化为检查已提交页面并输出 note。
- **APK 发布校验**（`tools/check_apk.py`，221 行）：`aapt2 dump badging/xmltree`、`apksigner`、`zipalign` 与 `zipfile` 组合；检查包名/版本/versionCode/targetSdk 35、**精确权限集合**（6 项，变更需显式同步）、`RecordingProvider`（按 provider 块检查 `.RecordingProvider`、authority `com.tinyasr.mobile.files`、`grantUriPermissions=true`、未导出）、v2+v3 签名与证书指纹 `b2f72800…65c7`、zipalign、ZIP 无模型、14 个必需类、包内页面/模型清单/5 份文档与源一致、包内 CHANGELOG 当前版本行。成功输出 `APK_CHECK_OK apk=… size=… sha256=… entries=…`。
- **一条命令 CI**（`tools/ci.ps1`，145 行）：补丁契约 → `run-java-tests.ps1` → `e2e_web_test.py` → `build-apk.ps1`（可选 `-CheckRepro` 二次构建逐阶段比较）→ `check_apk.py`；可用 `-SkipE2e/-SkipBuild/-SkipApkCheck/-SkipPatchTest`；版本默认从 `build-apk.ps1` 读取；输出 `CI_OK … e2e=ok repro=identical`。v1.4.3 实跑：`PATCH_TEST_OK` + `JAVA_TESTS_OK`（101 项）+ `E2E_OK` + `REPRODUCIBLE_OK` + `APK_CHECK_OK` → `CI_OK`。
- **可复现构建修复**（`tools/package_apk.py`）：`classes.dex` 的 ZIP 条目改为固定时间戳 1980-01-01 的 `ZipInfo`；`aapt2` 资产本就固定时间戳；RSA/SHA-384（PKCS#1 v1.5）签名确定性 → 同源同环境两次构建 `app-unsigned.apk`、`app-with-dex.apk`、`app-aligned.apk`、`classes.dex` 与最终签名 APK 全部一致。v1.4.3 最终 `014cbe66…`（846,254 字节）两次构建一致；1.4.2 同源重建归档 `a33a99b6…`（原始 `108ed6b4…` 在修复前实验中被覆盖不可恢复，已在 TEST-REPORT §E 说明）。边界：未跨机器/工具版本验证；ECDSA/DSA 签名不保证可复现。
- **真机验证清单**（`DEVICE-VALIDATION.md`，104 行）：30 项 + 记录模板（真实麦克风中/英文、真实语音自动保存 `.json` 含 `transcript`/`segments`、MediaPlayer 实际出声与路由、后台继续/通知、分享第三方接收、Android 8–9 回退、鸿蒙/卓易通、无障碍等）；当前环境无实体设备，未执行。
- **实测**：见 `TEST-REPORT.md` §v1.4.3（CI 完整输出、问题定位数据：修复前 `app-unsigned`/`classes.dex` 两次相同而含 dex 的 APK 不同；修复后全部一致；最终 APK 冒烟版本 1.4.3 (10)）。

---

### 2.8 语音记录工作台（v1.5.0）

- **录音元数据 schema 2**：`RecordingStore` 为每条录音保留最多 10 个转写修订（`revisions`：`id/createdAt/source/lang/transcript/segments`，`current` 指向当前版本）；顶层 `transcript`/`segments` 始终镜像当前版本，旧版 1.4.x 仍可读；单修订正文 ≤200,000 字符、`segments` ≤4,000 条；角色/历史见 `TEST-REPORT.md` §v1.5.0。
- **重新转写**：`MainActivity.startRetranscription()` 确认后由 `beginRetranscription()` 把 WAV 复制为 `cacheDir/shared_import.dat`，设置 `assetServer.setSharedMime("audio/wav")` 后调用页面 `__tinyasrImportSharedFile`（复用 `/shared/import` 与当前语言/模型），`pollRetranscription()` 每 300 ms 读取 `__tinyasrGetLastTranscriptionEncoded()`（180 s 超时），完成后 `recordings.addRevision(r, "retranscribe", …)`；失败路径（无文字/解码错误/超时/保存失败）只提示、不改旧版本；进度框不可取消；重新转写期间切后台不暂停 WebView。
- **版本管理**：录音库“转写版本（N）”对话框显示 `● 当前`/`○`、时间、来源、语种、字数、句数；点击切换调用 `setCurrentRevision()`；“删除旧版本（保留当前）”调用 `deleteOldRevisions()`；切回库后列表重新读取当前版本。
- **批量字幕与文件分享**：`SubtitleFormatter.mergeWithOffsets(paras, 500)` 提供纯函数偏移合并；`exportSubtitleZip()` 生成 `part-NN.srt/.vtt` + `README.txt`；`exportMergedSrt()` 导出合并 SRT；`writePublicBytes()` 统一写“下载/TinyASR”；`shareSubtitleFile()` 写入 `cacheDir/subtitles/` 并经 `RecordingProvider` 的 `/subtitles/` 路径以 `EXTRA_STREAM` + 读授权分享；`showSubtitleShareChooser()` 提供文本/文件 4 项。
- **页面钩子**：`tools/prepare_web_assets.py` 在 `transcribeFile` 开始、`onWorker` 的 `filedone`、`m.type === "error"` 与 `transcribeFile` catch 四处维护 `window.__tinyasrLastTranscription`（`busy/done/error`）；helper 暴露 `__tinyasrGetLastTranscriptionEncoded()`。`test_web_patch.py` 增加 2 个必需标记（共 35 个）；`e2e_web_test.py` 增加完成状态一致性、`error` 状态断言与 `state=error` 验证。
- **验证**：`ci.ps1 -CheckRepro` 通过（110 项 JVM 断言、E2E_OK、两次构建同哈希 `e25e10b44f70cd180f06fd98932c811c53036201ee2a31ac7b037ca5482722dd`、APK_CHECK_OK）；Android 15 模拟器验证重新转写、版本切换/重命名保留/删除旧版、静音失败保护、ZIP/合并字幕、字幕文件分享（见 `TEST-REPORT.md` §v1.5.0）。

### 2.9 下载通知与首启体验（v1.6.0）

- **通知栏下载（`DownloadService`，268 行）**：`dataSync` 前台服务，通知渠道 `tinyasr_downloads`（IMPORTANCE_LOW、静音、无角标）、通知 ID 43；每 500 ms 轮询 `WebAssetServer.downloadStates()`/`isDownloading()`/`isPaused()`，显示单文件 `name  got/total MiB (pct%)` + 进度条或多文件聚合；动作 `DOWNLOAD_PAUSE_ALL` / `DOWNLOAD_RESUME_ALL` / `DOWNLOAD_CANCEL_ALL` 发送到同一 Service 并作用于全部活动下载；点击通知打开 `MainActivity`；无活动下载时 `stopForeground(STOP_FOREGROUND_REMOVE)` + `stopSelf`。`WebAssetServer.getCurrent()` 提供当前实例，`serveModel()` 在通过仅 Wi‑Fi 与空间检查后调用 `DownloadService.ensureRunning()`。Manifest 新增 `FOREGROUND_SERVICE_DATA_SYNC` 权限与 `android:foregroundServiceType="dataSync"` 服务；`check_apk.py` 精确权限集更新为 7 项、必需类加入 `DownloadService`。
- **暂停/继续与空间检查**：`DownloadHandle` 新增 `paused` + `pauseLock`，读取循环在暂停时等待、继续后沿同一连接恢复；`DlState.PAUSED` 对应“已暂停”；`pauseDownload()/resumeDownload()/isPaused()/hasActiveDownloads()`；下载管理器每项新增“暂停/继续”按钮；下载期间切后台不暂停 WebView。开始网络下载前用 `StatFs(modelsDir)` 检查 `freeBytes < size + 16 MiB`，不足返回 HTTP 507 中文提示并写日志；无网络、仅 Wi‑Fi、缓存清理中、取消、一般失败、无法创建缓存目录等服务端错误改为可读中文。
- **首启失败页与引导**：`NativeBridge.log` 检测 `page-status` 的“启动失败”与 `page-download/page-status` 的“模型下载失败”并转到 `maybeShowPreparationFailure(detail)`（同 key 15 秒去重；错误摘要 ≤260 字 + 建议；按钮“重试 / 网络设置 / 离线说明”）。`retryPageLoad()` 重载 `START_URL`；`openNetworkSettings()` 先 `ACTION_WIRELESS_SETTINGS` 失败回退 `ACTION_WIFI_SETTINGS`；`showOfflineGuideDialog()` 提供离线使用说明与“重试/关闭”。`maybeShowOnboarding()` → `showOnboardingStep(0..2)` 三步：准备模型与下载/存储 → 麦克风与权限 → 开始使用与隐私；完成/跳过/查看功能清单均写入 `onboardingDone`。下载首次出现“正在下载”时请求 `POST_NOTIFICATIONS`（Android 13+）。
- **页面错误提示**：`fetchModelFile` 读取 `.gz` 非 2xx 响应体，非 404（如 507/503）直接抛出可读错误，不再回退请求未打包的明文模型；仅 404 时回退 plain 并读取错误体。`getModel` 对存储/空间/Wi‑Fi/取消/无网络类错误不再追加“请检查网络后重试”。
- **验证**：`ci.ps1 -CheckRepro` 通过（最终 APK 874,926 字节 / `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480`，两次构建一致）；模拟器验证应用内暂停/继续、通知服务与暂停/继续动作、断网清数据首启失败页/离线说明/三步引导、恢复网络后重试下载；真机 47 项（其中 v1.6.0 新增 D-D1～D-D8）待验证，详见 `TEST-REPORT.md` §v1.6.0 与 `DEVICE-VALIDATION.md`。

## 3. 剩余工作与实现建议（按批次）

> **批次状态（2026-12-30 更新）**：本节保留原始分批建议；实际交付与剩余以 §0.4、§9.3 及下方“批次 F/G/H”为准。批次 A–D 的核心项已在 v1.1–v1.8.2 分批落地；v1.8.1 补齐下载 ETA/失败行内重试、模型本地化名称/下载时间/校验状态与网络能力判定（U-04/U-07/S-10 关闭）；v1.8.2 补齐可选敏感模式（S-09）并移除旧版原始日志公共导出（C-08）；仍缺项包括应用内多轮历史（F-10）、页面补丁结构化（E-02）、跨平台 E2E、真实 TalkBack/小屏走查与设计 token 等；批次 E（v2.0 原生引擎）继续暂缓。**批次 F（v1.8.0）、G（v1.8.1）、H（v1.8.2）均已完成开发、版本升级与临时密钥完整门禁验证；按用户决定，正式签名发布与真机验证延后，不作为当前提醒。**

### 批次 A —— 下载可控性（F-05 / O-02 / O-08）

1. `WebAssetServer` 支持 `Range` 续传：保留 `.part` + `If-Range`/ETag，服务端不支持则从头下载。
2. 下载与页面解耦：新增 `ModelDownloader`（前台服务或 WorkManager）对外暴露进度/取消/重试；页面通过事件获取进度而不是阻塞 fetch 管道。
3. 策略项：仅 Wi‑Fi（`NetworkCapabilities` 判定 + 设置开关）、剩余空间检查（`StatFs`）、缓存上限与 LRU（默认 300 MiB）。
4. 缓存管理页：按语言聚合、单项删除、下载时间与校验状态。

### 批次 B —— 首启与引导（O-01 / F-11 / O-03）

1. 首次启动原生引导：①联网准备（6.23 MiB 进度/失败重试）②麦克风权限说明 ③开始录音。
2. 离线模式：允许先选语言（跳过自动检测的二次下载）、给出“需要联网下载模型”的明确文案。
3. 自动检测逻辑优化：录音前先做 1–2 s 语音检测再决定下载，避免先下默认语言包。

### 批次 C —— 测试与 CI（E-01 / E-03 / E-06 / S-07 / E-02）

1. JVM 单测：`NativeMic` 重采样（8k/16k/32k/44.1k/48k、非整数倍率）、manifest 与 `AllowedModels` 一致性、`DiagLog` 滚动与队列丢弃、版本一致性。
2. 模拟器 smoke 脚本化：安装→首启下载→缓存复用→`-no-audio` 触发回退→后台策略两种模式→诊断导出→复制粘贴。
3. CI：Windows/Linux runner 安装 SDK + Python + Chrome，跑 javac/Lint/E2E/smoke，产出 APK + sha256 + 测试报告；门禁校验 manifest 与包内无模型。
4. `prepare_web_assets.py`：为关键断言建立“补丁后必须存在”的契约测试（如 `recState`、`charCount`、`__tinyasrImportSharedFile`、CSP），上游文案变动时快速失败。

### 批次 D —— 功能补全（F-10 / U-04 / U-05 / O-07）

1. 历史与导出：本地多轮历史（默认关、可清除）、热词偏置、重新转写。录音 WAV 保存、录音库、`.txt` 分享、时间轴显示、SRT/VTT 导出与分享、带时间轴文本复制、内置播放器与逐句跳转已在 v1.4.0–v1.4.2 提供；其余仍待办。
2. 下载进度可视化：基础组件与语言包统一进度卡（速度/ETA/取消/重试）。
3. 无障碍：`contentDescription`、TalkBack 主流程走查、字体 200%、平板/横屏断点。
4. 诊断：搜索/按标签筛选、`FileProvider` 分享、脱敏开关。

### 批次 E —— 长期架构（v2.0，可选）

1. Rust `tinyasr` C API 的 Android NDK 交叉编译 + JNI 封装；原生录音/识别/播放；WebView 路径降级为兼容层。
2. 目标：摆脱 WebView 音频与版本依赖、降低内存/延迟，可启用多线程与 SIMD  intrinsics；同时评估 AAB 分发与商店合规。

### 批次 F —— 日志与诊断包 UI 缓存、分页与验证（v1.8.0，2026-12-30，临时验证构建通过；正式签名延后至 v2.0 前）

1. **日志增量缓存**：`DiagLog.snapshot()` 缓存合并后的当前/旧日志与解析索引；正常追加时只读取新增尾部字节，轮转/截断/清空/外部修改时全量重建。`readAll()`、诊断报告、下载与分享统一复用该快照。
2. **分页显示**：`LogFilter.Index.page()` 只构造当前页（默认 100 条）文本；日志对话框默认最新页，提供“上一页 / 下一页”与页码指示，搜索回到第 1 页、清空搜索恢复最新页，边界按钮禁用；`TextView` 不再一次性承载全部匹配日志。
3. **复制当前页**：日志对话框按钮改为“复制本页 / Copy page”，只复制当前页文本；冒烟通过“编辑 / 粘贴文本”回读剪贴板，粘贴长度与复制长度一致（5663 字符）。
4. **脱敏导出修复**：`DiagnosticRedactor` 新增相对路径/文件名规则；脱敏导出时 `report.txt` 的 Structured events 与 `events.jsonl` 同样脱敏；`DiagnosticPackTest` 增补断言，确保 `Download/TinyASR` 与 `tinyasr-diagnostics-…` 不进入脱敏产物，模型缓存诊断文件名按既有约定保留。
5. **全面 UI 验证**：`tools/android_smoke.py` 扩展为 93 次 UI 操作，覆盖打开、搜索提示、默认页、上一页/下一页与边界、搜索/清空、刷新缓存计数、复制本页、下载诊断（取消/未脱敏/脱敏）、分享诊断（取消/脱敏+系统 Chooser）、关于、清空（取消/确认）、关闭、剪贴板粘贴与干净退出；解包校验 4 个 ZIP 条目、报告/事件/页面 JSON 与清空后的日志内容。Android 15 ATD 通过，无本应用崩溃；系统 `com.android.bluetooth` 在分享目标上的崩溃单独记录、不计为本应用崩溃。
6. **验证结果**：完整门禁（临时密钥，副本中覆盖 `check_apk --cert-sha256` 为临时证书指纹）→ `CI_OK version=1.8.0 (24) ... e2e=ok repro=identical release=ok`；`JAVA_TESTS_OK` 285 项、`PATCH_TEST_OK`（UiText 583 = 575 中文文案 + 8 标点；页面未改）、`E2E_OK`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`（临时验证证书 4e9bbfae…）、Lint `errors=0 warnings=41`、`SMOKE_OK ... ui_actions=93`、`RELEASE_ARTIFACT_TESTS_OK passed=52`、SPDX 62、源码包 172。临时密钥验证 APK **1,063,711 字节 / `ed95ced5…`**；正式签名 APK 与 `dist/` 1.8.0 发布产物尚未生成，`dist/` 仍为 v1.7.0。详细证据见 `TEST-REPORT.md` 顶部“v1.8.0 验证构建与发布准备”。
7. **后续状态**：完成开发、版本升级与临时密钥完整门禁验证；原发布密钥补签延后至 v2.0 前，不作为当前待办；真机复验暂缓（用户反馈真机 1.7 运行正常、可获取日志；不连接 adb/不直接安装 APK）；U-07/S-10 已在 v1.8.1、C-08/S-09 已在 v1.8.2 关闭；后续路线见 E-02/F-10/U-05/U-06/E-04/E-06/S-07/F-08/O-10。

### 批次 G —— 下载与缓存体验（v1.8.1，2026-12-30，临时验证构建通过；正式签名延后至 v2.0 前）

1. **下载 ETA**：`DownloadProgress.etaSeconds()` 根据两次刷新之间的 `got/total` 与毫秒时间估算剩余秒数（样本间隔 <400 ms、无进展或非法输入返回 -1），`clock()/etaLabel()` 输出 `m:ss` / `h:mm:ss`；`MainActivity` 下载管理器在运行条目上显示“预计剩余 / ETA”，暂停或遗留暂停条目不显示。`DownloadProgressTest` 覆盖 16 项算术/边界/格式断言。
2. **失败条目行内重试**：`WebAssetServer.retryDownload()` 在不依赖页面新请求的情况下，于后台消费一次内部 `serveModel()` 响应（复用单飞、Range 续传、SHA-256 校验、配额与通知服务）；缓存命中、成功、HTTP 错误、取消与异常均正确回写 `DlState`。`MainActivity` 为 FAILED/CANCELLED/PAUSED 且不在下载中的条目显示“重试”按钮。
3. **本地化模型/组件名称**：新增纯 Java `ModelNames`（41 个模型/组件：38 个语言包 + 3 个基础/组件），中文名称取自页面既有映射、英文名称补齐（含 `en-fa` = English / Persian）；下载中、失败/暂停、缓存列表、删除确认、Toast 与 `DownloadService` 前台通知均使用本地化名称，未知文件名回退原名。UiText 增至 629 条（621 中文 + 8 标点）。
4. **缓存信息与校验状态**：缓存列表显示本地化名称、大小、下载时间（文件 mtime `yyyy-MM-dd HH:mm`）与 `.verified` 校验状态（“已校验/待校验”，以 marker 是否匹配清单 SHA-256 判断）；缓存刷新签名纳入 mtime。`confirmDeleteCached()` 显示本地化名称。模拟器实测缓存列表显示 `Chinese (Simplified, Traditional) … Downloaded 2026-12-30 18:45 · Verified` 与 `Silero VAD (voice activity detection) … Downloaded 2026-12-30 18:46 · Unverified`，删除确认使用本地化名称。
5. **网络可用性校验（S-10）**：`hasUsableNetwork()` 要求活动网络同时具有 `NET_CAPABILITY_INTERNET`、`NET_CAPABILITY_VALIDATED`、`NET_CAPABILITY_NOT_SUSPENDED`；未验证/挂起网络不再开始下载（离线 ATD 无网络，故该分支未在模拟器实际下载中触发）。
6. **验证结果**：临时密钥验证 APK **1,071,903 字节 / `b4d1b123f339f67722b1b2aeab03b7134eed6aec04a05daef6a25c4ac3f0fd6d`**（临时证书 `5aa3633e…`）；完整门禁（副本中 `check_apk --cert-sha256` 使用临时证书指纹）`CI_OK version=1.8.1 (25) ... e2e=ok repro=identical release=ok`，JVM **306**、UiText **629**、`PATCH_TEST_OK`、`E2E_OK`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`、Lint 0 error/41 warning、`SMOKE_OK ui_actions=93`、发布工具 52、SPDX **67**、源码包 **177**。模拟器另实测下载管理器 Wi‑Fi 开关（Off→On→Off）、缓存上限选择（300→150→300 MiB）与本地化缓存列表/删除确认。
7. **限制与后续**：ATD 无网络，下载 ETA/失败重试的实时网络路径未在模拟器执行（ETA 计算由 JVM 16 项断言覆盖，重试代码复用已存在的下载流程并通过编译/静态检查）；真机 64 项暂缓（用户反馈真机 1.7 运行正常、可获取日志；不连接 adb/不直接安装 APK）。正式签名发布延后至 v2.0 前。C-08/S-09 已在批次 H 关闭；后续见 E-02/F-10/U-05/U-06/E-04/E-06/S-07/F-08/O-10。

### 批次 H —— 隐私与安全收口（v1.8.2，2026-12-30，临时验证构建通过；正式签名延后至 v2.0 前）

1. **可选敏感模式（S-09）**：`AppSettings.secureScreen()/setSecureScreen()` 读写 `settings` 的 `secure_screen`（默认 `false`）；`MainActivity.onCreate()`（`setContentView` 前）与 `onResume()` 调用 `applySecureScreenFlag()`，开启加 `FLAG_SECURE`、关闭清除；菜单新增“隐私与安全（敏感模式）”对话框显示状态、说明与切换按钮，开启/关闭立即生效并写 `sensitive screen mode enabled|disabled` 日志。无新权限、不联网。中英文文案与 `PRIVACY`/`PRIVACY_en` 已同步。
2. **移除旧版原始日志公共导出（C-08）**：删除无调用方的 `DiagLog.export(Context)` 与 5 条死文案；旧版不再写公共 `Downloads/TinyASR/tinyasr-log-*.txt`；保留“诊断日志”中用户主动的诊断包下载与分享（私有缓存 + 只读 Provider URI）及“复制本页”。
3. **验证结果**：临时密钥验证 APK **1,071,903 字节 / `29475e3fc116f5b7ff09cd91a177fb6b2289c675df858ecf4481e30a24f2a451`**（临时证书 `9e822a3e…003f`）；完整门禁 `CI_OK version=1.8.2 (26) ... e2e=ok repro=identical release=ok`，JVM **309**、UiText **633**（625 中文 + 8 标点）、`PATCH_TEST_OK`（页面未改）、Lint 0 error/41 warning、`SMOKE_OK ui_actions=93`、发布工具 52、SPDX **67**、源码包 **177**。Android 15 ATD 实测：菜单/对话框默认 Off → 开启后 `dumpsys window windows` 出现 `SECURE` → `am force-stop` 冷启动后仍保留且对话框显示 On → 关闭后 `SECURE` 消失且恢复 Off；无头 ATD 的 `screencap` 前后均为黑图，截屏拦截以窗口标志为准。
4. **台账与边界**：关闭 C-08、S-09，§1 由 39/13/0 变为 **41/11/0**（S 9/1/0、C 8/0/0）。真机 64 项暂缓（用户反馈真机 1.7 运行正常、可获取日志；按决定不连接 adb、不推送或直接安装 APK）；正式签名发布延后至 v2.0 前，`dist/` 仍为 1.7.0。

---

## 4. 验收指标（含已验证项）

| 维度 | 指标 | 状态 |
|---|---|---|
| 安装升级 | 覆盖安装保留缓存与设置（同证书 v1.1.0→v1.2.1） | ✅ 已验证 |
| 权限 | 首次允许/拒绝/永久拒绝三条路径均有引导；重复请求被抑制 | ✅ 已验证（永久拒绝分支） |
| 录音 | WebView 路径、原生回退路径、静音降级、后台两模式、焦点/耳机中断 | ✅ 模拟器已验证（真机待测） |
| 模型 | 固定源 + SHA-256 校验 + 旧缓存校验 + 并发单飞 + 清理互斥 + 续传/取消/限额/仅 Wi‑Fi | ✅ 已验证；系统通知栏进度待做 |
| 无障碍 | 触控 ≥48dp、深色可读、TalkBack 主流程、字体 200% | 🟡 v1.6.3 已完成主界面/对话框 200% 字体、≥48dp、无障碍标签/标题/实时区域；真实 TalkBack 走查、小屏/横屏待真机 |
| 安全 | 无模型泄漏、CSP 生效、桥方法受信校验、剪贴板敏感标记、密钥不入库 | ✅ 已验证 |
| 合规 | 包内许可/隐私/更新文档 + 应用内可查 + 无第三方 TTS 样例 + 自有源码 SPDX 头 + 自动源码包/发布清单（v1.6.7，v1.7.0 扩围） | ✅ 已验证（v1.7.0：SPDX 62 文件；源码包 172 条目、两次生成一致；发布清单写后复核；详见 `TEST-REPORT.md` §v1.7.0） |
| 录音文件 | 保存为 WAV（可校验）、库列表、重命名、分享（WAV/.txt）、导出、删除、自动保存、保留条数裁剪、重启持久化、内置播放；v1.5.0：schema 2 转写版本（最多 10 个）、重新转写已保存 WAV、切换当前版本、删除旧版本 | ✅ 模拟器已验证（静音采集；重新转写用预置真实 TTS WAV 验证 97 字/3 句作为新版本；旧 schema 1 → 2 迁移、切换、重命名保留、删除旧版、静音失败保护；真实麦克风链路与真机出声待验证） |
| 转写时间轴 / 字幕 | 句级起止时间显示、点击回放与高亮并自动滚动、“识别中”行、复制带时间轴文本、SRT/VTT 导出与文本分享、录音库字幕、底部“时间轴”入口；v1.5.0：全部片段字幕 ZIP、合并 SRT、`.srt/.vtt` 文件分享 | ✅ 主机 E2E + 设备（v1.5.0 真实 TTS 文件转写：ZIP 935 B/1 片段/3 句、合并 SRT 197 B/3 条、SRT 文件分享 197 B 并拉起系统选择器；多片段偏移由 JVM 9 项断言覆盖）；真实麦克风录音整链路待真机 |
| 识别上下文 / 热词偏置 | 关键词/人名/术语、补充说明、相关文本与偏置强度 0.5–3.0（默认 1.5）；仅本机 SharedPreferences 保存并只传给本机 WASM；start/replay/file 三路径调用 set_context；菜单“已设置”标识、清空、非法强度拒绝；日志仅记字符数/强度 | 🟡 功能与调用已验（E2E：真实 WASM 的 file/start/replay 调用与清空默认；模拟器：对话框、非法强度拒绝、保存/清空、重启与覆盖安装持久化、真实 TTS 文件转写 `kind=file` 日志）；**准确率增益未量化**，真实麦克风 start/replay 与人工专名样本待真机 |
| 下载通知与首启（v1.6.0） | dataSync 前台服务通知（进度、暂停/继续/取消下载、自动结束）；应用内下载暂停/继续；下载前剩余空间预检（文件大小 + 16 MiB，不足 HTTP 507）；首启失败页（重试/网络设置/离线说明）；三步引导；页面可读下载错误 | ✅ 模拟器已验证：通知显示与通知/服务自动清理、通知暂停/继续动作（以 `am startservice` 触发通知所用的同一 service action）、应用内真实下载暂停/继续并完成校验、断网清数据后的首启失败页/离线说明/三步引导、恢复网络后“重试”成功下载基础组件；**未验证**：实际点按通知栏按钮、通知“取消下载”、`POST_NOTIFICATIONS` 拒绝/重新授权、后台/锁屏下载、真实磁盘不足、网络设置按钮、引导“跳过/查看功能清单”、真机 47 项（D-D1～D-D8） |
| 界面语言（v1.6.1） | 系统语言自动检测（zh*→简体中文，其他→English）；菜单手动切换（跟随系统/简体中文/English）并确认重载；原生 474 条文案与英文 Web 页面同步；中文页面字节未变 | ✅ 模拟器已验证：en-US 自动 English（首次引导、主界面、失败页/重试）、zh-CN 自动中文、菜单切换 English↔简体中文与“跟随系统”、英文界面真实 TTS 文件转写 239 字/4 句、主要英文对话框无未翻译中文；**未验证**实体机系统语言/区域切换、各 ROM 行为、英文完整文档（仍为中文）、英文页完整自动 E2E、录音/重新转写/下载中阻止切换的全部路径；真机 52 项（含 D-I1～D-I5） |
| 长录音修复与诊断（v1.6.2） | 上游 issue #72 overdue 上限重编 WASM；Worker error/onerror 自动停录、释放麦克风、结束“识别中”、保留文字与回放、重建 Worker；出错弹窗与“下载诊断”生成 ZIP（report.txt/page-diagnostic.json/tinyasr.log） | ✅ 模拟器/主机验证：重建 WASM 真实转写（英文 97 字、中文 38 字）、模拟引擎错误恢复并再次转写成功、中英文菜单/对话框/确认框、MediaStore ZIP 内容与日志、错误弹窗一键下载；**待真机**：真实长中文录音稳定性、真实 AudioRecord 释放与自动保存、Android 8–9 回退（D-E1～D-E5） |
| 无障碍与诊断增强（v1.6.3） | `LogFilter` 日志搜索/筛选/计数；诊断对话框两行三列按钮、复制筛选结果；分享诊断包（`cache/diagnostics` + `RecordingProvider /diagnostics` + `ACTION_SEND`）；录制设置通知权限状态/管理与拒绝说明；主界面/对话框 48dp+自适应字号+无障碍标签；英文页自动 E2E | ✅ 模拟器/主机验证：中英文诊断对话框与过滤（tag/level）、分享系统选择器日志与缓存 ZIP、通知权限允许/未允许/请求/拒绝说明、默认与 200% 字体无截断；**待真机**：真实 TalkBack、系统 Settings 跳转、ZIP 接收方读取与授权、小屏/横屏（D-A1～D-A5） |
| 诊断日志（v1.6.8） | 保存/检索：2 MiB×2 合并读取、ERROR 分级、Index 后台筛选、刷新/清空确认/复制失败提示、操作留痕、退出标记与 onTrimMemory | ✅ JVM 224（LogFilterTest 31）+ Android 15 ATD 模拟器 v1.6.8 实测（筛选/刷新/复制/导出/清空确认/退出标记/合并旧段）；真机大字体/长时滚动待 D-A2/D-A3 复验 |
| 离线模型与启动预检（v1.6.9） | F-11 离线 `.gz`/ZIP 导入、清单大小+SHA-256、原子缓存/互斥/配额/空间/取消；S-06 启动前 WebView 能力检测与升级指引；模拟器冒烟脚本 | ✅ JVM 271（新增 36+11）；Android 15 ATD 模拟器：ZIP 导入 4 文件（39,930,618 字节，约 0.36 秒）、离线重启缓存命中并完成英文 TTS 转写、原始多选 1 成功/2 失败、60 MiB 限额拒绝、路径穿越 ZIP 拒绝、无 `.importing` 残留；WebView 124 预检约 0.17 秒通过（可选共享内存缺失不阻断）；`android_smoke.py --avd` 通过；ATD 无系统选择器，使用临时外部测试选择器（不随 APK 发布）；真机 D-O1～D-O4、D-W1～D-W3 待验证 |
| 工程 | 单测/CI/跨平台/Lint/可复现构建/发布产物 | ✅ **271 项** JVM 断言 + **52 项**发布工具断言 + **35 项** Lint 包装器断言 + **17 项**模型夹具断言 + Chrome E2E（4 个虚拟麦克风实时用例）+ 补丁/i18n 契约（中文 62 必需 + 11 禁止、英文 23 必需、579 条映射）+ APK 校验（7 权限、23 类、37 条目）+ SPDX 62 文件 + 源码包 172 条目 + 发布清单 + Windows `ci.ps1 -CheckRepro -WithLint -SmokeAvd` 完整门禁（两次构建 5 阶段一致、Lint 0 error/41 warning、`SMOKE_OK`）；GitHub Actions 工作流（Windows/Ubuntu host + Ubuntu 临时密钥 apk-smoke）首次托管运行 run #9（2026-12-30，提交 `bcdf130…`）三个作业通过（Windows host 因无 Zira+Huihui 语音跳过 E2E；Ubuntu host 始终跳过 E2E）；WSL Linux 主机门禁与临时密钥构建/APK 校验通过；**剩余**：专用 SAST、Linux/macOS E2E、发布签名自动化 |
| 真实设备 | 真实麦克风、真实语音自动保存（含 segments）、重新转写真实录音、MediaPlayer 出声/路由、第三方分享接收、Android 8–9、鸿蒙/卓易通、识别上下文真实录音/准确率；v1.6.0–v1.6.8 既有项；v1.6.9：离线模型导入（D-O1～D-O4）与 WebView 启动预检（D-W1～D-W3） | ❌ 未执行：当前无实体设备；**64 项**清单见 `DEVICE-VALIDATION.md` |

---

## 5. 立即行动清单（更新版）

1. **系统级下载体验**（通知栏进度/暂停/空间前置检查）——**v1.6.0 已完成**（`DownloadService` 通知进度与暂停/继续/取消全部、应用内暂停/继续、下载前空间预检 +16 MiB；模拟器验证，真机权限拒绝/后台/锁屏等仍待测）。
2. **首启失败页 + 离线提示 + 自动检测优化**——v1.6.0 已完成原生失败页（重试/网络设置/离线说明）与三步引导；O-03 自动检测优先 **v1.6.5 已完成**；F-11 离线模型导入 **v1.6.9 已完成**（SAF 原始 `.gz`/ZIP、清单校验、互斥/配额/空间、模拟器离线转写）；剩余分屏向导与真机复验。
3. **CI 后续**（本地 `tools/ci.ps1` 默认 6 步；v1.6.7 新增发布工具单测，v1.6.9 新增可选 `-SmokeAvd`/`android_smoke.py`，**v1.7.0 新增 GitHub Actions 工作流、跨平台脚本、Android Lint 包装器与 CI 模型夹具下载器**；剩余托管 E2E 观测（当前 Windows/Ubuntu 均跳过）、专用 SAST、更完整的下载/转写冒烟及跨平台 E2E）。
4. **`prepare_web_assets.py` 契约测试**——保护升级上游时的补丁完整性（v1.4.0 又新增 6 个注入钩子）。
5. **无障碍与字体缩放走查**。
6. **页面级多轮转写历史（默认关）**（热词/上下文偏置已在 v1.5.1 完成：菜单设置、三路径 WASM set_context、39 项契约与 E2E 断言；v1.5.0 完成转写版本/重新转写/批量字幕/字幕文件分享；更早版本完成 WAV 保存、录音库、时间轴与内置播放；v1.6.0 完成下载通知/暂停/空间预检与首启失败页/三步引导，契约增至 40 项）。
7. **源码包自动产出 + SPDX 头** —— **v1.6.7 已完成**并持续扩围：v1.7.0 自有源码带 SPDX 头 62 个、发布工具单测 52 项、源码包 172 条目（含 `.github/workflows/ci.yml`）；剩余为首次托管运行下的构建观测与后续发布自动化。
8. **真机矩阵（当前最高优先）**：用 1.7.0 APK 完成 64 项清单，重点为 D-E1（v1.6.6 连续中文提交/长录音/后台/锁屏）、D-A2/D-A3（日志对话框/大字体/长时滚动/错误级别）、D-O1～D-O4（离线导入/拒绝/空间/限额/下载互斥/跨重启）、D-W1～D-W3（WebView 预检/升级指引/重试）、真实麦克风检测与脱敏、D-A1/D-A5（TalkBack、系统通知设置）与 D-A4（分享接收）；鸿蒙/卓易通仍无设备。

---

## 6. 关键代码位置索引（v1.7.0）

| 主题 | 位置 |
|---|---|
| 版本读取 | `MainActivity.java` `getAppVersionName()`（读 `PackageManager`）；`build-apk.ps1` 默认 1.7.0 / 23 |
| 后台录音策略 | `MainActivity.java` `handleLeavingForeground()`、`stopActiveRecording()`、`showRecordingSettingsDialog()`；`BackgroundRecordingService.java`；v1.6.0 下载进行中（`assetServer.hasActiveDownloads()`）跳过暂停 WebView / 页面前台化由 `DownloadService` 保持 |
| 音频焦点/耳机 | `MainActivity.java` `requestAudioFocus()`、`abandonAudioFocus()`、`noisyReceiver` |
| 菜单/功能与更新 | `MainActivity.java` `showMenuDialog()`、`showFeatureAndUpdateDialog()`、`showFeatureListDialog()`、`showBackgroundBehaviorDocDialog()`、`showChangelogDialog()`、`showLicenseChooser()`、`showTextAssetDialog()` |
| 分享导入 | `MainActivity.java` `handleShareIntent()`、`importSharedUri()`、`copyUriToCache()`、`maybeImportShared()`；`WebAssetServer.java` `/shared/import` 分支 |
| 模型下载与校验 | `WebAssetServer.java` `MODEL_SOURCES`、`loadManifest()`、`serveModel()`、`verifyCached()`、`startStreamingResponse()`、`clearCache()`；v1.6.0：`serveModel()` 的 `StatFs` 空间预检（`SPACE_MARGIN_BYTES = 16 MiB`，不足 HTTP 507）、`DownloadService.ensureRunning()`、中文错误文案 |
| 日志与诊断包 | `DiagLog.java`（队列/限频/导出/sanitize；v1.6.2 `buildDiagnosticReport`/`exportDiagnostics`；v1.6.8 合并当前/旧日志与事件、`storageSummary`、`markCleanExit`/退出标记）、`DiagnosticPack.java`（确定性 ZIP）、`MainActivity.exportDiagnosticsAsync`/`runDiagnosticExport`/`showEngineErrorDialog`/`diagnosticAppState`/`showLogsDialog`（v1.6.8 刷新/Index 筛选/清空确认）、`LogFilter.java`（v1.6.8 `Index`）、`NativeBridge.log`（page-status 失败→ERROR）/`onEngineError` |
| 离线导入（v1.6.9） | `MainActivity.openOfflineModelPicker()`（`ACTION_OPEN_DOCUMENT` 多选，回退 `ACTION_GET_CONTENT`）、`startOfflineImport()`/`finishOfflineImport()`；`OfflineModelImporter`（ZIP 暂存/条目预检、流式计数+SHA-256、`.importing`→目标文件、`.verified`、取消/摘要）；`OfflineImportPolicy`（纯 Java 规则）；`WebAssetServer.beginImport()`/`endImport()`/`metaFor()`/`isCachedModelValid()`/`markModelVerified()`/`cleanupStaleParts()` |
| WebView 启动预检（v1.6.9） | `assets/web/capability.html`；`WebAssetServer.CAPABILITY_URL`；`MainActivity.startCapabilityPreflight()`/`runCapabilityProbe()`/`parseCapabilityProbe()`/`handleCapabilityResult()`/`showCapabilityDialog()`/`openWebViewSettings()` 与 `onResume` 重探；`WebViewCapabilityPolicy`（纯 Java 判定）；`AndroidManifest.xml` `<queries>` |
| 模拟器冒烟（v1.6.9） | `tools/android_smoke.py`（ADB/AVD/uiautomator dump/logcat 校验、离线首启提示与引导处理、干净退出检查）；`tools/ci.ps1` `-SmokeAvd` 可选段 |
| 原生录音 | `NativeMic.java` `start()`、`captureLoop()`、`stopLocked()`、`resample()` |
| 录音库与自动保存 | `MainActivity.java` `showRecordingsDialog()`、`showRecordingActions()`、`showRecordingRevisions()`、`confirmDeleteOldRevisions()`、`startRetranscription()`、`beginRetranscription()`、`pollRetranscription()`、`handleRetranscriptionDone()`、`saveCurrentRecording()`、`pollWavReady()`、`pullWavChunks()`、`showRecordingFileSettings()`、`showKeepCountChooser()`、`onRecordingFinishedInPage()`；`RecordingStore.java`（`addRevision()`、`setCurrentRevision()`、`deleteOldRevisions()`、`writeMeta()`、`rename()`、`list()`）；`RecordingNaming.java`；`RecordingProvider.java` |
| 录音 WAV 页面钩子 | `tools/prepare_web_assets.py` → `__tinyasrRecordingMeta` / `__tinyasrStartWavPrep` / `__tinyasrWavStatus` / `__tinyasrWavChunk` / `__tinyasrClearWav`；`stopMic()` 的 `onRecordingStopped` |
| 时间轴显示（页面） | `tools/prepare_web_assets.py` 注入的 `tlSegments` / `tlBuildFrozen` / `tlLiveHtml` / 覆盖 `renderFrozen()`、`show()` / `#player` `timeupdate` 高亮与自动滚动（v1.4.2）；helper `__tinyasrTimelineData`、`__tinyasrGetTimelineEncoded`、`__tinyasrRecordingTimelineEncoded` |
| 时间轴 / 字幕（原生） | `MainActivity.java` `showTimelineMenu()`、`showRecordingSubtitleChooser()`、`showSubtitleShareChooser()`、`shareSubtitleFile()`、`exportSubtitleZip()`、`exportMergedSrt()`、`exportSubtitle()`、`shareSubtitleText()`、`subtitleFileName()`、`writePublicText()`/`writePublicBytes()`、`parseTimeline()`、`parseSegments()`、`currentTimelineJsonOrNull()`；`SubtitleFormatter.java`（`mergeWithOffsets()`）；`RecordingStore.java`（schema 2 `writeMeta`, `list`, `rename`, `addRevision`, `setCurrentRevision`, `deleteOldRevisions`）；`RecordingProvider.java`（`/recordings/`、`/subtitles/`、`subtitleDir()`、`subtitleUriFor()`） |
| 内置播放器（v1.4.2） | `MainActivity.java` `playRecording()`（构建对话框）、`openPlayer()`、`togglePlayer()`、`startPlayer()`、`pausePlayer()`、`selectPlayerRow()`、`updatePlayerPosition()`、`playerTick`、`highlightPlayerRow()`、`setActivePlayerRow()`、`scrollPlayerRow()`、`releasePlayer()`；`onPause()` 暂停、`onDestroy()` 释放 |
| 底部“时间轴”按钮 | `activity_main.xml` `btn_timeline`；`strings.xml` `btn_timeline`；`MainActivity.onCreate` 绑定 `showTimelineMenu()` |
| 识别上下文（v1.5.1） | `AppSettings.java`（`contextTitle/Description/Caption/Score`、`setRecognitionContext()`、`clearRecognitionContext()`、`recognitionContextJson()`；上限 2,000/10,000/10,000，强度 0.5–3.0）；`MainActivity.java` `showRecognitionContextDialog()`、`addContextField()`、`showMenuDialog()`（入口与“已设置”后缀）、`NativeBridge.getRecognitionContext()`；`tools/prepare_web_assets.py` 的 `window.__tinyasrGetContext/SetContext`、Worker `contextPtr/applyContext` 与 start/replay/file 的 `context` 消息；`tools/e2e_web_test.py`（file/start/replay/清空断言） |
| Web 补丁 | `tools/prepare_web_assets.py`（CSP、中文化、中文模型名、录音状态条、字数、麦克风回退、分享导入钩子、v1.4.0 录音 WAV 导出与停止通知、v1.4.1 时间轴渲染与字幕 helper、v1.4.2 播放自动滚动当前句、v1.5.0 `__tinyasrLastTranscription` 状态钩子、v1.5.1 Worker 上下文注入 `applyContext` / `tinyasr_session_set_context` / `tinyasr_file_set_context` 与 `__tinyasrGetContext/SetContext`；v1.6.0 `fetchModelFile` 读取非 2xx 响应体且仅 404 回退明文、`getModel` 错误提示分类） |
| 页面下载错误（v1.6.0） | `tools/prepare_web_assets.py`（`fetchModelFile` 优先 `.gz` 并读取错误体、非 404 直接抛出；`getModel` 对存储/空间/Wi‑Fi/取消/无网络错误不追加“请检查网络后重试”）；`WebAssetServer.serveModel()` 中文错误正文；`tools/test_web_patch.py` 新增 `await plain.text()` 必需标记（40 必需 + 9 禁止） |
| 界面语言（v1.6.1） | `UiLocale.java`（`pref()`/`systemLanguage()`/`effective()`/`wrap()`）；`UiText.java`（`resolve()`/`setLanguage()`/`translate()`/`t()`，由 `tools/ui_i18n_en.json` 经 `tools/gen_ui_text.py` 生成）；`AppSettings.uiLanguage()/setUiLanguage()`；`MainActivity.attachBaseContext()`、`showLanguageDialog()`、`applyUiLanguage()`、`recreate()`；`DownloadService`/`BackgroundRecordingService.attachBaseContext()`；`res/values-en/strings.xml` |
| 英文 Web 页面（v1.6.1） | `tools/web_i18n_en.json`（96 条替换）；`tools/prepare_web_assets.py` `make_english_page()` 生成 `assets/web/index_en.html`；`WebAssetServer.WEB_ASSETS` 与 `/web/index.html` 按 `UiText.isEnglish()` 映射；`tools/test_web_patch.py` 英文标记/无 CJK/确定性检查；`tools/check_apk.py` 英文页校验 |
| 界面语言测试（v1.6.1） | `tools/java-tests/UiTextTest.java`（33 项断言）、`tools/java-tests/com/tinyasr/mobile/UiTextBridge.java`；`tools/test_web_patch.py` `check_i18n()`（当前 579 条映射覆盖 571 条中文文案/未包裹/译文/占位符） |
| 长录音修复与引擎恢复（v1.6.2） | `tools/patches/tinyasr-session-overdue.patch`（`tinyasr/src/session.rs` 的 `overdue` 条件）；重编 `app/src/main/assets/web/tinyasr*.wasm`；`tools/prepare_web_assets.py` 中 `__tinyasrEngineError`/`__tinyasrRecoverEngine`/`__tinyasrOnWorker`/`engineWorker` 包装/诊断快照；`MainActivity.NativeBridge.onEngineError` |
| 诊断搜索/分享与无障碍（v1.6.3） | `LogFilter.java`（filter/parse）；`MainActivity.showLogsDialog()`（搜索框/计数/两行按钮）、`shareDiagnosticsAsync()`、`withPageSnapshot()`、`buttonRow()`、`setupButtonText()`、`showRecordingSettingsDialog()`、`notificationPermissionStatusLabel()`、`manageNotificationPermission()`、`openAppNotificationSettings()`；`DiagLog.buildDiagnosticZip()`/`writeDiagnosticShareFile()`；`RecordingProvider.diagnosticUriFor()`；`tools/e2e_web_test.py` 英文页用例 |
| 结构化阶段事件与英文文档（v1.6.4） | `DiagLog.java`（`events.jsonl`/`event()`/`readEvents()`/`clear()`、报告 Structured events）；`DiagnosticPack.buildZip` 4 条目；`MainActivity.NativeBridge.event()`/`page_ready`、`docAsset()`、`showLogsDialog()` 动态日志区+外层 ScrollView；`WebAssetServer` `model_cache_hit`/`model_download`；`prepare_web_assets.py` `__tinyasrDiagEvent`/`startedAt`/`__tinyasrOnWorker`；根目录与包内 `*_en.md`；`build-apk.ps1`/`check_apk.py` 英文文档同步与校验 |
| 自动检测优先与诊断脱敏（v1.6.5） | `prepare_web_assets.py`（`detectFirst`/`waiting`/`switching`、`switchTo`/`finalCheck` 回退、97 条 web i18n）；`e2e_web_test.py` `run_live_detect_tests()`（Chrome fake microphone 3 场景）；`DiagnosticRedactor.java`（设备/UA/路径/URI/文件名脱敏）；`DiagLog` 的 `boolean redact` 重载与 `Redaction:` 报告头；`MainActivity.redactCheckBox()`/`showDiagnosticConfirmDialog()`；`ui_i18n_en.json` 524 条；`check_apk.py` 必需类 `DiagnosticRedactor` |
| 长录音连续提交修复（v1.6.6） | `tools/patches/tinyasr-session-commit.patch`（`tinyasr/src/session.rs` 的 `Session::commit()`：最近已确认句末、单词语 CAP 强制冻结且 `ctx=0`）；重编 `tinyasr.wasm` 888,328 字节 / `6963555c…`、`tinyasr-relaxed.wasm` 884,414 字节 / `68450da6…`；`tools/e2e_web_test.py` `make_long_zh_sample()` / `run_live_continuous_commit_test()`（60 秒连续中文，录音中须 `paragraphs>0`、`timelineSegments>0`）；未改 Java/页面/模型 |
| 清单生成 | `tools/build_model_manifest.py` → `app/src/main/assets/model-manifest.json` |
| 构建 | `build-apk.ps1`（同步文档 → aapt2 → javac → d8 → zipalign → apksigner；密钥走环境变量） |
| 测试 | `tools/e2e_web_test.py`、`tools/test_release_artifacts.py`、`tools/release_artifacts.py`；`TEST-REPORT.md`（逐版本验证记录） |
| 下载管理 UI | `MainActivity.java` `showDownloadManagerDialog()`、`populateDownloadManager()`（v1.6.0 活动项“暂停/继续”+“取消”）、`showQuotaChooser()`、`confirmDeleteCached()`、`ensureNotificationPermission()`（首次“正在下载”且 API 33+ 未授权时请求 `POST_NOTIFICATIONS`） |
| 下载状态/续传/淘汰 | `WebAssetServer.java` `DlState`（含 v1.6.0 `PAUSED`）、`downloadStates()`、`cancelDownload()`、`deleteCached()`、`enforceQuota()`、`promoteExistingPart()`；v1.6.0：`DownloadHandle.paused/pauseLock`、`setPaused()`、`pauseDownload()`、`resumeDownload()`、`isPaused()`、`hasActiveDownloads()`、`getCurrent()`；`ResumePlanner.java`；`QuotaPlanner.java` |
| 下载通知（v1.6.0） | `DownloadService.java`（`ensureRunning()`、`onStartCommand()`、`buildNotification()`、`downloadSnapshot()`、`ACTION_PAUSE_ALL/RESUME_ALL/CANCEL_ALL`、`CHANNEL_ID = tinyasr_downloads`、通知 ID 43）；`AndroidManifest.xml`（`FOREGROUND_SERVICE_DATA_SYNC`、`<service android:name=".DownloadService" android:foregroundServiceType="dataSync" android:exported="false" />`）；`tools/check_apk.py`（7 权限、`DownloadService` 必需类） |
| 设置 | `AppSettings.java`（后台策略/仅 Wi‑Fi/缓存上限/首启标记/自动保存录音/保留条数） |
| 首启引导 | `MainActivity.java` `maybeShowOnboarding()` → `showOnboardingStep(step)`（v1.6.0 三步：准备模型与下载/存储 → 麦克风与权限 → 开始使用与隐私；下一步/跳过/完成/查看功能清单，均写入 `onboardingDone`） |
| 首启失败页（v1.6.0） | `MainActivity.java` `NativeBridge.log`（检测 `page-status` 的“启动失败”与 `page-download/page-status` 的“模型下载失败”）、`maybeShowPreparationFailure()`（15 秒去重、错误摘要 + 建议）、`retryPageLoad()`、`openNetworkSettings()`、`showOfflineGuideDialog()`；`prepFailureDialog` 字段 |
| 自动化测试 | `tools/run-java-tests.ps1`（**271 项断言**，含 `DiagnosticPackTest` 50、`LogFilterTest` 31、`UiTextTest` 33、`OfflineImportPolicyTest` 36、`WebViewCapabilityPolicyTest` 11）、`tools/java-tests/*`、`tools/check_manifest.py`、`tools/check_apk.py`、`tools/test_release_artifacts.py`（**51 项**）、`tools/test_web_patch.py`（中文 62 必需 + 11 禁止、英文 23 必需 + 无 CJK、i18n 579 条映射/571 条中文覆盖）、`tools/android_smoke.py`（可选模拟器冒烟）、`tools/e2e_web_test.py`（中文页全量 + 英文页 UI/转写/时间轴/诊断/恢复 + v1.6.5 3 个虚拟麦克风实时用例 + v1.6.6 连续中文实时提交用例） |
| 发布门禁 / 可复现（v1.4.3–v1.7.0） | `tools/ci.ps1`（`-CheckRepro`；可选 `-SmokeAvd`、`-WithLint`）、`tools/test_web_patch.py`（中文 62 必需 + 11 禁止；英文 23 必需 + 无 CJK；i18n 579）、`tools/check_apk.py`（7 权限、23 类、37 条目、英文文档无 CJK/版本行、能力探针页字节一致）、`tools/package_apk.py`、`tools/prepare_web_assets.py --src/--out`、`tools/test_release_artifacts.py`（52 项）与 `tools/release_artifacts.py --root <root> --upstream <dir>`（输出 `SPDX_OK files=62`、`SOURCE_PACKAGE_OK entries=172`、`RELEASE_MANIFEST_OK`）、`tools/android_smoke.py`（`SMOKE_OK`）、`tools/android_lint.py`（`LINT_OK errors=0 warnings=41`）与 `tools/test_android_lint.py`（35 项）、`tools/fetch_ci_models.py` 与 `tools/test_fetch_ci_models.py`（17 项）、`.github/workflows/ci.yml`（`host` + `apk-smoke`） |

---

## 7. 结论

v1.1.1 解决了安全与合规底线，v1.2.0 完成主要体验缺口，v1.2.1 补齐后台录音可选行为与应用内版本信息，v1.3.0 完成下载可控性、首启引导与 40 项离线断言，v1.4.0 补齐录音文件管理（70 项），v1.4.1 增加句级时间轴与字幕导出（101 项），v1.4.2 完成内置播放器与当前句自动滚动，v1.4.3 补齐发布工程，v1.5.0 完成语音记录工作台，v1.5.1 完成识别上下文/热词偏置，v1.6.0 完成下载通知/首启体验，v1.6.1 完成界面语言双语 UI，v1.6.2 完成 `overdue` 上限/引擎恢复与诊断包，v1.6.3 完成日志搜索/筛选/分享与无障碍，v1.6.4 完成 `events.jsonl` 与完整英文文档，v1.6.5 完成自动检测优先与脱敏导出，v1.6.6 修复长录音连续提交（双补丁 WASM），v1.6.7 完成发布工程与合规收尾，v1.6.8 完成日志保存与检索优化，v1.6.9 完成离线模型导入、WebView 启动前能力预检与模拟器冒烟，**v1.7.0 完成工程加固：GitHub Actions 工作流（Windows/Ubuntu host + Ubuntu 临时密钥 apk-smoke）、跨平台构建/门禁（Windows PS5.1 与 WSL Linux PS7 实测）与 Android Lint（0 error / 41 warning），E-03 关闭**。当前 52 条审计项中 **36 条已完成、16 条部分完成、0 条待办**（按 §1 各域重算，纠正此前合计行 1 项加总偏差）；E-01/E-06/S-07/O-10 因托管 E2E 跳过、专用 SAST、签名/渠道与跨平台 E2E 保持部分完成。v1.7.0 最终门禁覆盖 JVM **271 项**、发布工具 **52 项**、Lint 包装器 **35 项**、模型夹具 **17 项**、SPDX **62 文件**、源码包 **172 条目**、页面契约中文 62 必需 + 11 禁止 / 英文 23 必需、4 个 Chrome 虚拟麦克风实时用例、两次构建一致、APK 校验（37 条目、23 类、10,367 行、7 权限）与源码包/发布清单；最终 APK **1,059,615 字节 / `b77e05b6fcc1ccfbc36c19198edcd8dc3e00626529f3a1e8c71c6e9fe314a942`**（versionCode 23）。Windows 主机门禁与完整发布门禁、WSL Linux 主机门禁/临时密钥构建/APK 校验通过；GitHub Actions 首次托管运行（run [#9](https://github.com/rickqi/TinyASR/actions/runs/52721840366)，2026-12-30，提交 `bcdf130…`）三个作业通过（Windows/Ubuntu host + Ubuntu 临时密钥 apk-smoke；Windows host 因 runner 无 Zira+Huihui 语音跳过 E2E，Ubuntu host 始终跳过 E2E），macOS/Linux E2E 未验证；真机 **64 项**仍全部待实体设备。原 v1.7.0 建议中的 E-02、U-05～U-07、C-08、F-10、E-04、S-09/S-10 尚未实施，移至 v1.7.1/v1.8.0 路线。


---

## 8. 新增发现（v1.2.x 实施中暴露）

| ID | 级别 | 问题 | 状态 | 建议 |
|---|---|---|---|---|
| N-01 | P2 | **构建产物不可复现**：同一源码两次构建 SHA-256 不同（zip 条目时间戳），导致文档记录的校验和必须随每次重建更新 | ✅ 1.4.3 | 原因：`package_apk.py` 写入 `classes.dex` 时带入当前 mtime；改为固定 1980-01-01 时间戳的 `ZipInfo`。RSA/SHA-384 签名确定性 → `ci.ps1 -CheckRepro` 两次构建 5 个阶段与最终 APK 全部一致。**边界**：同机同工具链验证；ECDSA/DSA 或跨工具版本需重新验证 |
| N-02 | P1 | **继续录音模式在定制系统（鸿蒙/卓易通）可能受限**：后台麦克风或前台服务可能被拦截 | 🟡 已提示 + 记日志 | 真机矩阵验证；失败时回退“停止录音”并提示；必要时引导加入电池优化白名单 |
| N-03 | P2 | **功能清单/CHANGELOG 为随包内置文本**，无在线检查更新 | 🟡 | 增加可配置发布清单 URL + 版本比较，默认关闭并尊重网络策略 |
| N-04 | P2 | **前台服务依赖通知权限**：用户拒绝通知后仍录音但无停止按钮 | ✅ 1.6.3 | “录制与后台设置”已显示通知权限状态（已允许/未允许/Android 12 及以下无需授权），点按可申请权限或跳转系统通知设置（见 `MainActivity.showRecordingSettingsDialog()` / `manageNotificationPermission()`）；相关真机点按/恢复授权项见 `DEVICE-VALIDATION.md` |
| N-05 | P1 | **镜像限流（HTTP 429）**：短时间内反复下载会被 hf-mirror 限流，且回退源 `huggingface.co` 在部分网络（如模拟器 IPv6）不可达 | 🟡 1.3.0 | 每源最多 3 次指数退避重试（1.5/3 s），再切换下一源；失败给出可读错误与日志。**剩余**：可配置额外镜像（当前固定 `hf-mirror.com` 与 `huggingface.co` 两个源） |
| N-06 | P2 | **下载进度无系统通知**：进度仅在应用内弹窗，切到后台看不到 | ✅ 1.6.0 | 已完成：`DownloadService`（`dataSync` 前台服务）通知栏进度（单文件 MiB/百分比或多文件聚合）、暂停/继续/取消下载动作、点击通知回应用；下载期间保持 WebView；通知权限拒绝时应用内下载继续；完成后通知/服务自动结束。**边界**：通知动作聚合全部活动任务；实际通知栏点按与权限拒绝/后台下载待真机（D-D1～D-D6） |
| N-07 | P2 | **录音文件仍只有单次转写快照**：无多轮转写历史、不能对已保存 WAV 重新转写；重命名只改显示名，磁盘文件名不变；多片段时 SRT/VTT 仅导出当前片段 | ✅ 1.5.0 | 已完成：`.json` schema 2 转写修订（每条最多 10 个，正文 ≤200,000 字符、时间轴 ≤4,000 条）、对已保存 WAV 重新转写（旧版本/音频保留、失败无副作用）、版本切换/删除旧版、全部片段字幕 ZIP 与按顺序合并 SRT、字幕 `.srt/.vtt` 文件分享（v1.5.0）；重命名只改显示名（保留磁盘 `rec-*.wav` 名，重命名不丢版本）；单文件 SRT/VTT 仍只导出当前片段（另有 ZIP/合并）。**剩余（转入 F-10）**：页面级多轮历史、热词偏置 → v1.5.1 |
| N-08 | P1 | **诊断日志保存/检索与自观测缺陷（v1.6.7 真机包发现）**：单段 1.5 MiB 滚动后旧日志不进诊断包；致命 page-status 错误记 INFO，按提示 `tag:engine`/`level:error` 查不到；对话框静态快照、导出后筛选/计数/复制缓冲错位；清空无确认；进程异常更替无退出原因 | ✅ 1.6.8 | 单段 2 MiB 并合并当前/旧日志与事件、page-status 错误 ERROR + 提示改为 `tag:page-status`、`LogFilter.Index` 后台筛选 + 刷新按钮 + 导出/清空后刷新、清空二次确认、复制失败提示、操作摘要日志、每进程一次进程开始与 clean/absent 退出标记、`onTrimMemory`/`onLowMemory`；Android 15 ATD 模拟器实测通过（见 `TEST-REPORT.md` §v1.6.8）；原生崩溃/ANR 仍需系统 logcat，真机大字体/长时滚动待复验 |


---

## 9. 后续优化计划分析（v1.4.2 之后）

> 本节是对 v1.4.2 之后路线的分析，不计入 §1 的 52 条审计项。基线：v1.4.2（versionCode 9，846,254 字节；14 个 Java 类 5,644 行，其中 `MainActivity.java` 2,896 行；页面生成脚本 827 行，产物 `assets/web/index.html` 89,092 字节）；测试 101 项 JVM 断言 + Chrome E2E（时间轴/点击回放/自动滚动）+ 模拟器设备验证。已核对 `tinyasr.wasm` 的 45 个导出：包含 `tinyasr_session_set_context` 与 `tinyasr_file_set_context`，说明“热词/上下文偏置”无需重编引擎即可接入。

### 9.1 现状判断

- **已完成**：安全/合规底线；后台录音策略；下载可控性（续传/取消/限额/仅 Wi‑Fi/按项删除/429 退避）与通知栏进度/暂停继续/空间预检；首启三步引导与失败页；离线模型导入（v1.6.9）；录音库（WAV、内置播放、重命名、导出/分享、字幕、schema 2 转写版本/重新转写/批量字幕）；句级时间轴/回放；识别上下文/热词偏置；v1.6.1 双语界面；v1.6.2 `overdue` 上限、引擎恢复与诊断包；v1.6.3 日志筛选/分享与无障碍；v1.6.4 `events.jsonl` 与完整英文文档；v1.6.5 自动检测优先与脱敏导出；v1.6.6 连续中文实时提交修复；v1.6.7 发布工程与合规收尾；v1.6.8 日志保存与检索优化；v1.6.9 WebView 启动前能力预检与模拟器冒烟；**v1.7.0 工程加固（GitHub Actions 工作流、跨平台构建/门禁、Android Lint、模型夹具下载器）**；**v1.8.0 日志缓存/分页/脱敏修复；v1.8.1 下载体验（ETA、失败行内重试、41 个模型/组件本地化名称与缓存下载时间/校验状态、网络能力判定）；v1.8.2 隐私与安全收口（可选敏感模式、移除旧版原始日志公共导出）**。详见 §0.1 与 `TEST-REPORT.md`。
- **最高风险：验证缺口**。现有设备证据来自 Android 15 ATD 静音模拟器（`-no-audio`）与桌面 Chrome 虚拟麦克风：真实麦克风采集、v1.6.6 长中文连续提交、后台/锁屏 30 分钟、MediaPlayer 实际出声与蓝牙/耳机路由、第三方应用接收分享、Android 8–9 导出回退、真实文件选择器/旧 WebView、鸿蒙/卓易通均未在实体机确认；v1.7.0 未改应用行为，**64 项**清单仍待实体设备执行。按用户决定真机验证暂缓（用户反馈真机 1.7 运行正常、可获取日志，不作为 64 项通过证据）。
- **剩余功能缺口**：页面级多轮转写历史（默认关，F-10）、分屏向导、U-05 真机 TalkBack/200% 走查与 U-06 设计 token、E-02 Web 补丁注入收敛；工程侧剩余为托管 E2E 观测（当前 Windows/Ubuntu 均跳过）、专用 SAST、更完整的下载/转写冒烟、Linux/macOS E2E 与渠道包；发布签名自动化延后至 v2.0 前。F-11 与 S-06 于 v1.6.9 关闭，E-03 于 v1.7.0 关闭，U-04/U-07 与 S-10 于 v1.8.1 关闭，C-08/S-09 于 v1.8.2 关闭。
- **台账剩余（v1.8.2 后，41/11/0）**：P1 为 E-01 更完整自动化与托管 E2E 观测、S-07/O-10 专用 SAST 与渠道（发布签名自动化延后至 v2.0 前）、E-02 补丁治理、E-06 跨平台 E2E；P2 为 F-10 页面级多轮历史与偏置人工样本、U-05/U-06 无障碍与视觉、E-04 状态对账/遥测、F-07 原生统一采集、F-08 蓝牙 SCO/路由矩阵、N-02 定制系统真机矩阵、N-03 在线检查更新（暂缓）；另有 **64 项**真机验证待实体设备（暂缓）。v1.6.8 关闭 N-08，v1.6.9 关闭 F-11 与 S-06，v1.7.0 关闭 E-03，v1.8.1 关闭 U-04、U-07 与 S-10，v1.8.2 关闭 C-08、S-09；§1 审计项现为 **41/11/0**（按各域重算）。
- **v1.8.0 进展（2026-12-30，验证构建通过；正式签名延后至 v2.0 前）**：日志增量缓存与分页显示、复制当前页、脱敏导出相对路径/事件修复、`android_smoke.py` 全按钮验证已完成；版本号/`CHANGELOG`/`CHANGES`/文档已更新至 1.8.0/24；临时密钥验证构建通过完整门禁（`CI_OK version=1.8.0 (24) ... e2e=ok repro=identical release=ok`，APK 1,063,711 字节 / `ed95ced5…`；副本中 `check_apk` 使用临时证书指纹），JVM 285、UiText 583、Lint 0 error/41 warning、`SMOKE_OK ui_actions=93`、发布工具 52、SPDX 62、源码包 172；正式签名发布延后至 v2.0 前，现有正式 APK 仍为 1.7.0。
- **v1.8.1 进展（2026-12-30，验证构建通过；正式签名延后至 v2.0 前）**：下载 ETA（`DownloadProgress` 16 项断言）、失败/取消/遗留暂停行内重试（`WebAssetServer.retryDownload()` 复用原下载管线）、41 个模型/组件本地化名称（`ModelNames`，UiText 629 条）、缓存条目下载时间与 `.verified` 校验状态、`NET_CAPABILITY_VALIDATED`/`NOT_SUSPENDED` 网络判定；JVM **306**、SPDX **67**、源码包 **177**；临时密钥验证 APK **1,071,903 字节 / `b4d1b123…`**，完整门禁 `CI_OK version=1.8.1 (25) ... e2e=ok repro=identical release=ok`；Android 15 ATD 实测下载管理器 Wi‑Fi/上限切换与本地化缓存列表、删除确认。正式签名发布延后至 v2.0 前；ETA/重试的实时下载路径受离线 ATD 限制未在模拟器执行。
- **v1.8.2 进展（2026-12-30，验证构建通过；正式签名延后至 v2.0 前）**：可选敏感模式（`FLAG_SECURE`，默认关闭，`secure_screen` 偏好；菜单“隐私与安全（敏感模式）”）与移除旧版原始日志公共导出（删除 `DiagLog.export(Context)` 与 5 条死文案）；JVM **309**（`UiTextTest` 41）、UiText **633**（625 中文 + 8 标点）、SPDX **67**、源码包 **177**；临时密钥验证 APK **1,071,903 字节 / `29475e3f…`**，完整门禁 `CI_OK version=1.8.2 (26) ... e2e=ok repro=identical release=ok`；Android 15 ATD 实测敏感模式默认 Off、开启后窗口出现 `SECURE`、冷启动仍保留且对话框为 On、关闭后清除并恢复 Off；无头 ATD `screencap` 前后均黑图，截屏拦截以窗口标志为准。C-08/S-09 关闭（41/11/0）；真机 64 项暂缓（用户反馈真机 1.7 运行正常、可获取日志；不连接 adb/不直接安装）；正式签名发布延后至 v2.0 前。

### 9.2 候选优化项评估

| 候选 | 用户价值 | 工作量 | 风险 / 依赖 | 建议 |
|---|---|---|---|---|
| 真实设备验证与兼容性修复 | 高（发布质量） | S（1–2 天，含设备） | 需真机（原生 Android 与鸿蒙/卓易通）；可能暴露需修复的问题 | **P0，立即**（当前最高优先） |
| 发布工程：CI、APK 校验脚本、Web 补丁契约、可复现构建 | 中（研发效率/可发布性） | S–M（1–2 天） | E2E 需 Chrome + 约 37 MB 模型运行子集；先 Windows runner | P1 → v1.4.3（已交付） |
| 发布工程收尾：SPDX 头、自动源码包、发布清单、CI 第 6 步 | 中（合规/可交付性） | S–M（已完成） | 上游源码快照与文档/二进制一致性；哈希自引用需规避；WASM 路径敏感 | ✅ 已交付 v1.6.7（源码包 156 条目、发布清单、工具单测 51 项） |
| 诊断日志保存与检索修复 | 中高（真机排障可靠性/易用性） | S–M（已完成） | 日志体积/滚动、段合并、旧日志兼容；退出原因只能区分 clean/absent，原生崩溃需 logcat | ✅ 已交付 v1.6.8（2 MiB×2、ERROR 分级、Index 后台筛选、刷新/清空确认/操作留痕、退出标记；模拟器实测） |
| 离线模型导入与 WebView 启动预检 | 中高（离线可用性/兼容性） | M（已完成） | SAF/文件来源差异、ZIP 路径安全、缓存互斥与配额、旧 WebView 负向 UI；ATD 无系统文件选择器 | ✅ 已交付 v1.6.9（F-11、S-06、模拟器冒烟；JVM 271；真机 D-O/D-W 待验证） |
| 托管 CI、跨平台构建与 Android Lint | 中高（发布质量/研发效率） | M（已完成工程子集） | GitHub 托管运行尚未发生；Windows 托管 E2E 依赖 SAPI 语音；镜像可能限流；Linux E2E 跳过、macOS 未测 | ✅ 已交付 v1.7.0 工程子集（GitHub Actions 工作流、跨平台脚本、Lint 0 error / 41 warning、模型夹具下载器；E-03 关闭；E-01/E-06/S-07/O-10 仍部分） |
| 录音版本与重新转写（数据模型 v2） | 高（把录音变成可反复利用的资料） | M（3–4 天） | `.json` 兼容迁移；页面完成信号；需回归保存/播放/字幕 | P1 → v1.5.0 |
| 批量字幕 / 字幕文件分享（zip、分片段文件、`.srt/.vtt` 附件） | 中高（会议/课程场景） | S–M（1–2 天） | 字幕偏移合并、MediaStore 子目录、Provider 扩展或缓存文件分享 | P1 → v1.5.0（与上项一起） |
| 热词/上下文偏置 | 高（人名/术语识别） | M（2–3 天） | 需补丁 worker（start/replay/file 三条路径）；效果无自动断言，需人工样本；WASM 导出已确认存在 | P1 → v1.5.1 |
| 系统通知栏下载 + 暂停/继续 + 剩余空间检查 | 中高（后台可见性、避免失败） | M–L（2–4 天） | 前台服务类型/权限（Android 14+ 需 `FOREGROUND_SERVICE_DATA_SYNC` 等，需 Manifest 与隐私政策更新）；WebAssetServer 状态机 | P2 → v1.6.0 |
| 首启失败页、重试、离线指引、自动检测优先 | 中高（首次成功率） | M（2–3 天；O-03 单独 M–L） | 页面状态机与错误分类；O-03 需要“先缓冲音频等 LID 结果再下载/补喂” | P2 → v1.6.0 |
| 无障碍、大字体、小屏、设计 token | 中 | S–M（1–2 天） | 需 TalkBack/字体 200%/小屏验证；4 按钮栏在极小屏可能换行 | P2 → v1.6.1 |
| 诊断日志搜索/筛选/分享、结构化日志 | 中低 | S（0.5–1 天） | 无 | P2/P3（可顺带） |
| 在线检查更新 | 低 | S–M | 需托管发布清单与隐私评估 | P3 暂缓 |
| v2.0 原生 Rust 引擎 | 潜在高，不确定 | XL（数周） | NDK/Rust 交叉编译、模型与音频链路重写 | P3 观察；不在 v1.5 排期 |

### 9.3 版本路线建议

| 版本 | 主题 | 建议内容 | 退出条件 |
|---|---|---|---|
| **v1.4.3** | 真机验证与发布工程 | 真机矩阵（至少 1 台类原生 Android 15 + 1 台鸿蒙/卓易通或国产 ROM）；Android 8–9 导出回退；`tools/ci.ps1`（单测+E2E+构建+APK 校验）；`tools/check_apk.py`；Web 补丁契约测试；固定 zip 时间戳尝试可复现构建；把真机结论写回 TEST-REPORT | 真机无 P0/P1 缺陷或已修；CI 一条命令通过；两次构建哈希一致或记录差异原因 |
| **v1.5.0** | 语音记录工作台 | 录音 `.json` schema v2 + 转写修订；重新转写已保存 WAV；“设为当前版本/比较/删除旧版本”；批量字幕（zip 或按片段分文件；可选偏移合并）；字幕文件 `.srt/.vtt` 分享；录音库入口“重新转写” | 旧录音可读可播放；重新转写不改原音频、不覆盖旧版本且失败无副作用；批量字幕与 v1.4.2 单片段输出一致；新增逻辑有单测、E2E/设备覆盖 |
| **v1.5.1** | 识别准确率（热词/上下文） | “识别上下文”设置（标题/关键词、补充说明、相关文本、权重）；session/replay/file 三处应用；导入/清空；界面可查看当前生效内容；对历史录音重转录同样生效 | 无上下文时识别结果不变；上下文仅本地传给引擎；三类入口日志可确认生效；带 5–10 个专名样本的人工对比 |
| **v1.6.0（已交付 2026-12-29）** | 下载与首启体验 | 前台服务通知显示下载进度/取消/暂停（已交付）；显式暂停与恢复（已交付）；下载前剩余空间检查（已交付）；首启失败页（重试、网络设置、离线说明，已交付）与三步引导（已交付）；“自动检测优先”（O-03，未并入，仍待办）、分屏向导（未做） | 模拟器已验证：前台服务 `dataSync` 合规（`isForeground=true`、类型 0x1）、通知/服务随任务结束清理、下载前空间检查代码路径、失败页与重试；**真机待验证**：通知权限允许/拒绝/重新授权、实际点按通知栏、后台/锁屏下载、真实存储不足（D-D1～D-D8） |
| **v1.6.1（已交付 2026-12-29）** | 界面多语言自动检测 | 跟随系统语言（zh*→简体中文，其他→English）、菜单手动切换并确认重载、原生 474 条文案与英文页面 `index_en.html`、`UiTextTest` 与中英文页面/i18n 契约（已交付）；真实麦克风/通知点按与英文完整文档（仍中文）待后续 | 模拟器已验证 en-US/zh-CN 自动检测、手动切换、英文转写与失败页重试；真机 52 项待执行 |
| **v1.6.2（已交付 2026-12-29）** | 长录音修复与诊断包 | 上游 issue #72 `overdue` 上限重编 WASM；Worker 出错自动停录/释放麦克风/保留文字/重建 Worker；原生错误弹窗与“下载诊断” ZIP（设备/WebView/页面状态/日志，不含正文）；已交付并通过模拟器/主机验证 | 模拟器/CI 已验证重建 WASM 转写、错误恢复后重转写、中英文诊断包下载与内容；真机长录音与真实崩溃恢复待 D-E1～D-E5 |
| **v1.6.3（已交付 2026-12-29）** | 无障碍与诊断增强 | 日志关键词/tag:/level: 筛选与计数；分享诊断包（只读 Provider）；通知权限状态入口；主界面/对话框 48dp+自适应字号+无障碍标签；英文页自动 E2E（已交付）。**未并入**：真实 TalkBack 走查（无设备）、英文完整文档、JSON lines 日志 | 模拟器/CI：200% 字体无截断、日志可筛选/复制/分享触发、英文页 E2E 通过；真实 TalkBack/系统设置/ZIP 接收方待真机 D-A1～D-A5 |
| **v1.6.4（已交付 2026-12-29）** | 结构化阶段日志与英文完整文档 | `events.jsonl`（`page_ready`/`model_download`/`model_cache_hit`/`model_loaded`/`first_text`）与四条目诊断包；完整英文 PRIVACY/CHANGES/CHANGELOG 并在 English 界面读取；150% 字体/横屏适配（标签缩短、动态日志区+外层滚动）；`DiagnosticPackTest` 30（JVM 194） | 模拟器/CI：真实模型下载与加载事件、诊断包四条目/合法 JSON、三份英文文档打开、150% 竖屏与横屏默认/150% 无截断；真机 `first_text` 与真机小屏仍待验证 |
| **v1.6.5（已交付 2026-12-29）** | 自动检测优先与诊断脱敏 | 首次自动模式检测优先（O-03）、诊断下载/分享脱敏选项（O-07）、可滚动大字体确认框、Chrome 虚拟麦克风实时 E2E、`DiagnosticRedactor` 与 20 项脱敏断言（JVM 214） | 模拟器/CI：语言包请求仅检测语种、已保存语种快路径、未脱敏/脱敏 ZIP 对比与 150% 确认框；真机麦克风与脱敏覆盖留待真机 |
| **v1.6.6（已交付 2026-12-29）** | 长录音连续提交修复 | 修复 `Session::commit()` 对中文单词片开放区永不冻结；`dec_len > CAP` 单词语强制冻结并令 `ctx=0`；重编两个单线程 WASM（overdue + commit 双补丁）；新增 60 秒连续中文虚拟麦克风实时提交回归；真机 1.6.2 诊断包证据（29 分 17 秒仅 330 字草稿、0 段）与桌面复现 | 主机 E2E：`live-long-zh-commit` 在约 22.1 秒时 `paragraphs=1`、`segments=5`；开发期 80 秒探针约 300 字/8 段、Worker 跟上实时；真机 D-E1 仍待执行 |
| **v1.6.7（已交付 2026-12-30）** | 发布工程与合规收尾 | 50 个自有源码文件 SPDX 许可头（C-05）；`tools/release_artifacts.py` 生成确定性源码包（Android 工程 + 已打补丁的上游源码快照 + `SOURCE-README.md` + `SOURCE-MANIFEST.sha256`，156 条，C-07）与 `release.json` 发布清单；`test_release_artifacts.py` 51 项；`ci.ps1` 第 6 步与 `-UpstreamDir`/`-SkipReleaseArtifacts` | 最终 `CI_OK ... release=ok`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`；APK 1,022,679 字节 / `9bc4182d…`；真机无新增行为，62 项仍待验证 |
| **v1.6.8（已交付 2026-12-30）** | 日志保存与检索优化 | `tinyasr.log` 2 MiB 分段并合并当前/旧段与事件；page-status 错误 ERROR；`LogFilter.Index` 后台防抖筛选；刷新按钮/导出后筛选一致/清空确认/操作留痕；每进程一次进程开始与 clean/absent 退出标记；`LogFilterTest` 31（JVM 224）、UiText 528 | 最终 `CI_OK ... release=ok`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`；Android 15 模拟器实测日志筛选/刷新/复制/导出/清空/退出标记/旧段合并；真机 D-A2/D-A3 与大字体/长时滚动待复验 |
| **v1.6.9（已交付 2026-12-30）** | 离线模型导入、WebView 启动预检与模拟器冒烟 | F-11 离线导入（SAF 原始 `.gz`/ZIP、内置清单大小+SHA-256、`.importing` 原子缓存、配额/空间/互斥/取消/摘要）；S-06 启动前能力预检（本地 `capability.html`、3 秒超时、缺失能力阻断与重试/设置/退出、JS 桥隔离）；首版 `android_smoke.py` + 可选 `ci.ps1 -SmokeAvd`（E-01 部分）；JVM 271、UiText 579、SPDX 58、源码包 165 | 最终 `CI_OK ... release=ok`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`、`SMOKE_OK`；Android 15 模拟器离线导入正/负路径、限额拒绝、路径穿越拒绝、离线重启转写与预检通过；真机 D-O1～D-O4、D-W1～D-W3 与 64 项清单待验证 |
| **v1.7.0（已交付 2026-12-30，工程加固子集）** | 托管 CI、跨平台构建与 Android Lint | GitHub Actions 工作流（Windows/Ubuntu `host` + Ubuntu 临时密钥 `apk-smoke`）；`build-apk.ps1`/`ci.ps1`/`run-java-tests.ps1` 跨平台并实测 WSL Linux 主机门禁、临时密钥构建与 APK 校验；`android_lint.py`（Error/Fatal 阻断，0 error / 41 warning，35 项单测）与 `ci.ps1 -WithLint`；`fetch_ci_models.py`（4 个固定模型、17 项单测）；`release_artifacts.py` 纳入 workflow；JVM 271、UiText 579、页面/WASM/模型/权限未改 | 最终 `CI_OK ... e2e=ok repro=identical release=ok`、`LINT_OK errors=0 warnings=41`、`SMOKE_OK`、SPDX 62、源码包 172、发布工具 52；APK 1,059,615 字节 / `b77e05b6…`；**首次托管运行 run [#9](https://github.com/rickqi/TinyASR/actions/runs/52721840366)（2026-12-30，提交 `bcdf130…`）已通过三个作业（Windows/Ubuntu host + Ubuntu 临时密钥 apk-smoke；Windows host 因 runner 无 Zira+Huihui 语音跳过 E2E，Ubuntu host 始终跳过 E2E）**；macOS 与 Linux E2E 未验证；原建议中 E-02/U-05～U-07/C-08/F-10/E-04/S-09/S-10 未实施 |
| **v1.7.1（建议）** | 验证收口与告警清理 | 持续观察后续推送/PR 的 GitHub Actions 运行（host 两平台、Windows 语音可用性、模型缓存、`apk-smoke`）；评估/清理 41 条 Lint warning 或建立受控 baseline；为 Linux E2E 提供外部 `--en-wav/--zh-wav` 路径并验证 Chrome/Playwright Chromium 发现；调研发布签名 Secret 注入 | 托管门禁持续可观测并有记录（首次 run #9 已通过）；Warning 有清单或受控基线；Linux E2E 有可重复路径；真机项继续推进且未验证项如实记录 |
| **v1.8.0（2026-12-30，验证构建通过；正式签名延后至 v2.0 前）** | 日志与诊断包 UI 缓存、分页与验证 | `DiagLog` 增量缓存；`LogFilter.Index.page()` 与日志对话框每页 100 条分页、上一页/下一页、页码指示、默认最新页、只复制当前页；`DiagnosticRedactor` 修复相对路径/文件名及事件流脱敏；`android_smoke.py` 93 次 UI 操作覆盖全部日志/诊断按钮并解包校验 ZIP/剪贴板/清空结果；版本号/`CHANGELOG`/`CHANGES` 升至 1.8.0/24 | 临时密钥验证构建完整门禁（副本中 `check_apk --cert-sha256` 使用临时证书指纹）：`CI_OK version=1.8.0 (24) ... e2e=ok repro=identical release=ok`、JVM 285、UiText 583、E2E_OK、REPRODUCIBLE_OK、APK_CHECK_OK、Lint 0 error/41 warning、`SMOKE_OK ui_actions=93`、发布工具 52、SPDX 62、源码包 172；APK 1,063,711 字节 / `ed95ced5…`；**正式签名发布延后至 v2.0 前，暂不生成 dist 1.8.0 正式产物** |
| **v1.8.1（2026-12-30，验证构建通过；正式签名延后至 v2.0 前）** | 下载与缓存体验（U-04/U-07/S-10） | `DownloadProgress` ETA；失败/取消/遗留暂停条目行内重试；`ModelNames` 41 个模型/组件本地化名称；缓存下载时间与 `.verified` 校验状态；活动网络 `VALIDATED` + `NOT_SUSPENDED` 判定；版本/`CHANGELOG`/`CHANGES` 升至 1.8.1/25 | 临时密钥完整门禁：`CI_OK version=1.8.1 (25) ... e2e=ok repro=identical release=ok`、JVM 306、UiText 629、E2E_OK、REPRODUCIBLE_OK、APK_CHECK_OK（临时证书）、Lint 0/41、SMOKE 93、发布工具 52、SPDX 67、源码包 177；模拟器实测 Wi‑Fi/上限/本地化缓存列表与删除确认；**正式签名发布延后至 v2.0 前**；实时下载 ETA/重试路径待联网/真机验证（真机验证暂缓） |
| **v1.8.2（2026-12-30，验证构建通过；正式签名延后至 v2.0 前）** | 隐私与安全收口（C-08/S-09） | 可选敏感模式（`FLAG_SECURE`，默认关，`secure_screen` 偏好）；移除旧版原始日志公共导出，保留用户主动诊断包下载/分享；版本/`CHANGELOG`/`PRIVACY` 升至 1.8.2/26 | 临时密钥完整门禁：`CI_OK version=1.8.2 (26) ... e2e=ok repro=identical release=ok`、JVM 309、UiText 633、E2E、可复现、APK 1,071,903 字节 / `29475e3f…`、Lint 0/41、93 步冒烟、发布工具 52、SPDX 67、源码包 177；Android 15 ATD 实测敏感模式开关、冷启动持久化与窗口 `SECURE` 标志；无头截屏黑图限制；真机 64 项暂缓，**正式签名发布延后至 v2.0 前** |
| **v1.9.0（建议）** | 体验与补丁治理 | E-02 Web 补丁注入收敛；U-05/U-06 无障碍与视觉；F-10 页面级多轮历史；E-04 状态对账/遥测；E-06 跨平台 E2E | 真实用户可见体验改善；契约测试、文档、真机/模拟器证据同步，未验证项如实记录 |
| **v2.0（评估）** | 原生引擎 | 仅在“WebView 兼容性/性能/离线音频”成为主要阻塞且有指标证明时启动；先做技术 spike 评估体积、耗时、内存与模型复用 | 技术可行性与收益量化通过，另立计划 |

> **执行进度（v1.7.0，2026-12-30）**：本版交付原 v1.7.0 建议中的工程加固子集。GitHub Actions 工作流 `.github/workflows/ci.yml` 包含 Windows/Ubuntu `host` 与 Ubuntu `apk-smoke`（临时测试密钥，不是发布密钥）；跨平台脚本在 Windows PowerShell 5.1（完整发布门禁）与 WSL Ubuntu 22.04 PowerShell 7.7.1（主机门禁、临时密钥构建、`check_apk.py`）实测通过；Android Lint 包装器在无 Gradle 工程上注入 minSdk 26/targetSdk 35，`-WithLint` 运行 35 项包装器单测与 Lint（当前 0 error / 41 warning）；模型夹具下载器固定 manifest revision/大小/SHA-256 下载 4 个 E2E 模型（17 项单测，真实镜像分次下载校验全部通过）。发布工具单测 52 项、SPDX 62 个自有源码文件、源码包 172 条目；JVM 271、UiText 579、页面/WASM/模型清单/权限未改。最终 APK **1,059,615 字节 / `b77e05b6fcc1ccfbc36c19198edcd8dc3e00626529f3a1e8c71c6e9fe314a942`**（versionCode 23，37 条目、23 类、10,367 行、7 权限），最终本地门禁 `CI_OK ... e2e=ok repro=identical release=ok`、`LINT_OK errors=0 warnings=41`、`SMOKE_OK`。**首次托管运行 run [#9](https://github.com/rickqi/TinyASR/actions/runs/52721840366)（2026-12-30，提交 `bcdf130…`）三个作业通过（Windows/Ubuntu host + Ubuntu apk-smoke；Windows host 因 runner 无 Zira+Huihui 语音跳过 E2E，Ubuntu host 始终跳过 E2E）**。E-03 关闭，台账更新为 **36/16/0**；E-01/E-06/S-07/O-10 仍为部分完成。**未验证/未交付**：macOS、Linux 主机 E2E 未验证；无专用 SAST；发布签名/渠道未自动化；原建议中的 E-02、U-05～U-07、C-08、F-10、E-04、S-09/S-10 未实施；真机 **64 项**仍全部待实体设备。

> **历史执行进度（v1.6.9，2026-12-30）**：v1.4.3–v1.6.8 的既定交付（发布工程、语音记录工作台、识别上下文、下载/首启、界面多语言、长录音 WASM 修复与诊断包、无障碍/诊断、结构化日志/英文文档、自动检测优先/脱敏、连续提交修复、发布合规、日志保存/检索优化）均已交付；**v1.6.9 新增离线模型导入（F-11）、WebView 启动前能力预检（S-06）与模拟器冒烟脚本（E-01 部分）**。离线导入以 SAF 选择原始 `.gz`/ZIP，按 `model-manifest.json` 校验精确大小+SHA-256 后写 `.importing`→私有缓存并写 `.verified`，导入与下载/删除/清空互斥，检查配额与空间并支持取消；预检用本地 `capability.html` 检测必需 WebAssembly/Worker/fetch/Blob/TextDecoder/AudioContext/AudioWorklet/OfflineAudioContext 能力，缺失/超时/提供方不可用则 fail-closed 并给出重试/设置/退出，`mediaDevices`/`SharedArrayBuffer` 可选。JVM **271**（新增策略 36+11）、`UiText` **579**、SPDX **58**、源码包 **165**、APK **1,055,519 字节 / `85b4211545c193fa7a86f6b0258b0d5c0df0087d3aa62fb73f1d37e04b7a9dbd`**（versionCode 22，37 条目、23 类、10,367 行、7 权限）；Android 15 ATD 无网络实测 ZIP 4 文件约 0.36 秒导入、离线重启转写、原始多选 1 成功/2 失败、60 MiB 限额拒绝、路径穿越 ZIP 拒绝、预检约 0.17 秒通过、`android_smoke.py --avd` 通过；ATD 无系统文件选择器，使用不随包发布的临时测试选择器。页面/WASM/模型清单/权限未改；真机 64 项与旧 WebView 负向 UI 仍待执行。

### 9.4 关键设计要点（供后续实施）

> **已落地与设计差异（v1.5.0）**：A 采用最近 10 个修订（单修订正文 200,000 字符、`segments` 4,000 条、元数据读取上限 12 MiB），未单独拆纯 JVM 修订类（逻辑在 `RecordingStore`）；B 的完成信号为 `window.__tinyasrLastTranscription`（busy/done/error）+ `__tinyasrGetLastTranscriptionEncoded()`，原生每 300 ms 轮询、180 s 超时，全局 `retranscribing` 防重入，确认框说明“页面结果将被替换”；C 尚未实施（v1.5.1）；D 的 ZIP 为 `part-NN.srt` + `part-NN.vtt` + `README.txt`，合并固定 gap=500 ms，字幕文件写入 `cacheDir/subtitles/`（非 `filesDir/subtitles/`），分享子菜单提供 SRT/VTT 文本与文件 4 项。

**A. 录音数据模型 v2（v1.5.0 前置）**

- 建议结构（保持 `.json` 向后兼容）：
```json
{
  "schema": 2,
  "name": "会议记录",
  "lang": "zh-Hans",
  "durationSec": 42,
  "savedAt": 1798514793811,
  "current": 1,
  "transcript": "……",
  "segments": [{"startMs": 0, "endMs": 1200, "text": "……"}],
  "revisions": [
    {"id": "rev-…", "createdAt": 1798514793811, "source": "microphone", "lang": "zh-Hans", "transcript": "……", "segments": [ … ]},
    {"id": "rev-…", "createdAt": 1798520000000, "source": "retranscribe", "lang": "zh-Hans", "transcript": "……", "segments": [ … ]}
  ]
}
```
- **兼容**：`schema=1` 旧文件读取时视为 1 个修订（`current=0`，其 `transcript/segments` 即该修订）；顶层 `transcript`/`segments` 始终镜像当前修订，旧版 APK 仍可读取当前文本；未知字段被旧版 `JSONObject` 忽略。
- **上限**：修订保留最近 N 个（如 10）或总大小上限（如 2 MB）；溢出删除最旧的非当前版本；删除录音/清理时一并删除。修订选择/裁剪/迁移逻辑尽量抽为纯 JVM 类并加断言（避免依赖 `org.json` 才能测）。**已落地（v1.5.0）**：`MAX_REVISIONS=10`，超出丢弃最旧版本；单修订正文 200,000 字符、segments 4,000 条；元数据读取上限 12 MiB；逻辑位于 `RecordingStore`（未单独拆纯 JVM 修订类），偏移合并纯函数位于 `SubtitleFormatter`。

**B. 重新转写（v1.5.0）**

- 复用现有分享导入通道：把 `files/recordings/<name>.wav` 复制到 `cacheDir/shared_import.dat`（或新增只读路由 `/shared/recordings/<name>`，做文件名白名单/长度限制），页面继续用 `transcribeFile` 与现有模型选择（手动/自动 LID）；引擎、解码、语种检测不变，无需改 WASM。
- 需要新的完成信号：当前页面只在 `#status` 显示“完成（…）”与 `filedone`；建议注入 `window.__tinyasrLastResult()` 返回 `{state:'idle|busy|done|error', text, timeline, lang}`（由 `filedone`/error 路径维护），原生轮询或桥回调读取；成功后追加修订并切换 `current`。失败时旧版本保持不变。**已落地（v1.5.0）**：状态对象为 `window.__tinyasrLastTranscription`（`busy/done/error`，完成时含 `lang/text/timeline`，错误时含 `error`），并通过 `__tinyasrGetLastTranscriptionEncoded()` 读取；原生每 300 ms 轮询、180 s 超时；成功后追加修订（`source=retranscribe`）并设为当前，失败不动旧版本。
- 页面 `transcribeFile` 会清空当前结果并进入 `fileMode`，重转录属于“离开当前页面结果”的操作：需提示“当前页面结果将被替换”（若内存里还有未保存录音，先提示保存）；v1.5.0 先做“显式确认后替换”，后台独立转写留待后续。
- 重转录期间禁止删除/重命名该录音（或完成后按 id/name 重新校验）；同一录音同时只允许一个重转录任务。

**C. 热词/上下文偏置（v1.5.1）**

- 上游 `tinyasr.h` 提供 `tinyasr_session_set_context(s, title, description, caption, score)` 与 `tinyasr_file_set_context(f, ...)`；`tinyasr.wasm` 导出中已确认存在（45 exports）。需在页面 `worker-src` 脚本中：`start`/`replay` 的 `newSession` 之后、`file` 的 `tinyasr_file_new` 之后调用 `set_context`；字符串用现有 `cstr()` 分配并在用后释放（或在会话/文件生命周期内保留）。
- 页面把 AppSettings 中的上下文随 `postMessage({type:"start"|"replay"|"file", ..., context:{title, description, caption, score}})` 带入 worker；上下文修改只影响下一次开始/重放/文件转写；录音中修改提示“下次录音生效”。
- UI：设置 → “识别上下文（热词/术语）”：`title`（关键词/人名/术语，最高优先级）、`description`（补充说明）、`caption`（相关文本）、`score`（默认 1.5，范围 0.5–3，可按需简化）；可清空。仅本地存储并只传入本机引擎，需更新隐私政策说明“上下文文本在本机参与识别，不上传”。
- **风险**：对 `worker-src` 的修改属于上游脚本补丁，必须配合 E-02 契约测试；上下文对准确率的影响无法用现有 E2E 断言，只能验证“调用成功、不崩、无上下文时结果不变”，真实收益用人工样本对比（建议先做 0.5 天 spike）。
- **已落地（v1.5.1）**：设置项位于“菜单 → 识别上下文（热词 / 术语）”；上限为关键词 2,000 字符、补充说明与相关文本各 10,000 字符，强度 0.5–3.0（默认 1.5），保存/读取双重 trim+截断，越界回退 1.5；页面 helper `__tinyasrGetContext()` 优先取 `__tinyasrSetContext()` 的测试覆盖值，否则通过 JS 桥 `tinyasrAndroid.getRecognitionContext()` 实时读取本机设置；Worker 在 `newSession`（start/replay）与 `tinyasr_file_new`（file）之后调用 `set_context`（UTF-8 临时字符串，`finally` 释放；空值 NULL、score=0 默认），并回传 `{type:"context", kind, titleChars, descriptionChars, captionChars, score}`；页面记录 `window.__tinyasrLastContext` 与 `[context] engine applied; …`（仅字符数/强度）。日志 `[ctx] page read recognition context; …` 同样不含正文。

**D. 批量字幕 / 字幕文件分享（v1.5.0）**

- `SubtitleFormatter` 增加纯函数：`mergeWithOffsets(List<List<Segment>>, gapMs)`（按片段时长累加偏移；纯 JVM 可测）。批量导出可选：a) zip：`Download/TinyASR/tinyasr-<ts>-subtitles.zip`，内含 `part-01.srt`… 与说明；b) 偏移合并成一份字幕（标注“按片段顺序累加”）。默认 zip，合并作为选项。**已落地（v1.5.0）**：前者写入 `part-NN.srt` + `part-NN.vtt` + `README.txt`（每个非空片段都包含 SRT 与 VTT），后者为菜单独立项 `导出合并字幕 SRT`，固定 gap=500 ms。
- 字幕文件分享：在现有 `RecordingProvider` 增加 `subtitles` 目录白名单（`filesDir/subtitles/`，导出时生成临时 `.srt/.vtt`）或把生成文件放入只读 Provider 可服务的目录，`ACTION_SEND` 类型 `application/x-subrip` / `text/vtt` + `ClipData` + 读取授权；继续保留“纯文本分享”。需测试清理策略（临时字幕文件删除/覆盖）。**已落地（v1.5.0）**：目录为 `cacheDir/subtitles/`（系统可清理），URI `/subtitles/<name>`；`shareSubtitleFile()` 写文件、`ClipData` + `FLAG_GRANT_READ_URI_PERMISSION` 分享；文本/文件共 4 项在“分享字幕…”子菜单；未做显式清理（依赖缓存目录与同名文件覆盖）。

**E. 下载通知/暂停与首启失败页（v1.6.0，已落地）**

- **已落地——下载通知**：新增 `DownloadService`（`foregroundServiceType="dataSync"`，权限 `FOREGROUND_SERVICE_DATA_SYNC`；`FOREGROUND_SERVICE` 与 `POST_NOTIFICATIONS` 原已声明）。`ensureRunning()` 在 `serveModel()` 通过网络/仅 Wi‑Fi/空间预检后调用；500 ms 轮询 `WebAssetServer` 当前实例的活动下载；通知渠道 `tinyasr_downloads`（IMPORTANCE_LOW、静音、无角标）、通知 ID 43；单文件显示 `name  got/total MiB (pct%)` 与进度条，多文件显示聚合数量；动作全部作用于当前所有活动下载：有运行项显示“暂停”，有暂停项显示“继续”，始终显示“取消下载”；点击通知打开 `MainActivity`；没有活动下载后移除通知并 `stopSelf`。通知权限拒绝时应用内下载面板继续可用（代码路径；真机拒绝路径未测）。
- **已落地——暂停/继续**：`WebAssetServer` 的 `DlState` 新增 `PAUSED`（“已暂停”），`DownloadHandle.paused/pauseLock`；`startStreamingResponse()` 读取循环在暂停时等待，继续后沿同一连接恢复并保留 `.part`；新增 `pauseDownload()/resumeDownload()/isPaused()/hasActiveDownloads()/getCurrent()`；下载管理器活动项增加“暂停/继续”按钮并与“取消”并列；下载期间切后台不暂停 WebView。暂停期间若网络中断/超时，继续可能失败并需重新发起（保留续传）。
- **已落地——空间预检与可读错误**：网络下载前用 `StatFs(modelsDir)` 检查 `freeBytes < meta.size + 16 MiB`，不足返回 HTTP 507 中文提示“存储空间不足…请清理存储后重试”并写日志；服务端错误（无网络、仅 Wi‑Fi、缓存清理中、取消、一般失败、无法创建缓存目录）改为中文；页面 `fetchModelFile` 读取 `.gz` 非 2xx 响应体，非 404 直接抛出可读错误，仅 404 回退明文并读错误体；`getModel` 对存储/空间/Wi‑Fi/取消/无网络类错误不再追加“请检查网络后重试”。
- **已落地——失败页与引导**：`NativeBridge.log` 检测 `page-status` 的“启动失败”与 `page-download/page-status` 的“模型下载失败”，在 UI 线程调用 `maybeShowPreparationFailure(detail)`（同 key 15 秒去重、错误摘要 ≤260 字、建议列表）；对话框标题首次“首次准备未完成”，否则“模型/组件准备失败”；按钮“重试”（重载 `START_URL`）、“网络设置”（`ACTION_WIRELESS_SETTINGS`，失败回退 `ACTION_WIFI_SETTINGS`）、“离线说明”（首次准备/下载与存储/离线使用/诊断日志/隐私；含“重试/关闭”）。首启引导改为 `showOnboardingStep(0..2)` 三步：准备模型与下载/存储 → 麦克风与权限 → 开始使用与隐私；完成/跳过/查看功能清单都写入 `onboardingDone`；仍只在首次未完成时显示。
- **未并入/剩余**：O-03“自动检测优先于默认语言包下载”需要改页面会话状态机（缓冲音频、LID 后再启动/补喂模型），本版未做；失败页未逐项列出三类基础组件/语言包的缓存与网络计费状态（当前以错误信息与建议呈现）；分屏向导未做；通知动作为聚合操作，不支持在通知里单独暂停/取消某一个文件；Android 15 `dataSync` 前台服务累计 6 小时/24 小时限制；停止/重试行为需真机验证。
- **验证记录**：`TEST-REPORT.md` §v1.6.0（CI 输出、模拟器实测、未验证边界）；`DEVICE-VALIDATION.md` §3.1 新增 D-D1～D-D8（共 47 项，均待真机）。

**F. 工程质量（v1.4.3）**

- `tools/ci.ps1`（或 GitHub Actions windows-latest）：a) 生成页面到临时目录并与现有 `assets/web/index.html` 比对（补丁脚本确定性）；b) `node --check` 生成脚本；c) `run-java-tests.ps1`；d) `e2e_web_test.py`（Chrome + 模型缓存 en-ru-uk 与 3 个基础组件约 37 MB；允许 `-SkipE2e` 供本地无模型时使用）；e) `build-apk.ps1` 带密钥；f) `check_apk.py`（versionName/versionCode 与参数一致、无模型、签名 v2/v3、zipalign、权限列表、包内 CHANGELOG/页面/许可与源一致）；g) 产出 SHA-256 摘要。
- Web 补丁契约测试（`tools/test_web_patch.py`）：运行 `prepare_web_assets.py --out <tmp>`（需增加 `--out`），断言 CSP meta、CJK 中文化、必需 helper（`__tinyasrGetPlainText`、`__tinyasrStartWavPrep`、`__tinyasrGetTimelineEncoded`、`__tinyasrRecordingTimelineEncoded`、`__tinyasrImportSharedFile`、`__tinyasrNativeStopRecording` 等）、`renderFrozen/show` 覆盖、`#save` 隐藏、`stopMic` 的 `onRecordingStopped`、Service Worker 分支移除、后续 Worker 的 `set_context` 钩子存在。
- 可复现构建：在 `package_apk.py`/zip 写入时固定条目时间戳（`SOURCE_DATE_EPOCH` 或固定 1980-01-01），验证两次 `build-apk.ps1` 的 `classes.dex` 与最终 APK 哈希一致（d8/aapt2 若引入非确定因素需单独记录）；README/TEST-REPORT 中的哈希尽量由脚本生成，减少手工同步。
- 代码结构：`MainActivity.java` 已 2,896 行；在 v1.5.0 之前建议把内置播放器（对话框 + MediaPlayer 逻辑）拆为包内 `RecordingPlayer`（或 `PlayerController`），把字幕/时间轴动作拆出 helper，降低继续加功能的回归面；`RecordingStore` 的修订逻辑先抽纯逻辑类并加 JVM 测试。

**G. 界面多语言自动检测（v1.6.1 初版、v1.6.2 扩充文案；已落地）**

- **语言检测**：`UiLocale` 读取共享偏好 `ui_language`（默认 `auto`）与系统语言；`auto` 下 `zh*`→`zh`，其他→`en`。`UiText.resolve()` 纯 Java 可测；`UiLocale.systemLanguage()` 始终读取 `Resources.getSystem()`，避免被覆盖的 Activity locale 影响“跟随系统”。
- **双语资源**：所有中文 Java 字面量经 `UiText.t()` 包裹，`tools/ui_i18n_en.json` 保存 497 条原生映射（v1.6.2：489 条中文文案 + 8 条标点辅助）并由 `tools/gen_ui_text.py` 生成 `UiText.java`；`values-en/strings.xml` 提供顶部标题/副标题/四按钮/菜单英文资源。`MainActivity`、`DownloadService`、`BackgroundRecordingService` 的 `attachBaseContext` 应用 locale 并设置进程 `UiText` 语言。
- **Web 页面**：中文 `index.html` 字节保持不变；`prepare_web_assets.py` 使用 `tools/web_i18n_en.json`（v1.6.2：96 条有序替换）生成 `index_en.html`，断言无 CJK；`WebAssetServer` 按 `UiText.isEnglish()` 在 `/web/index.html` 返回对应页面。页面状态前缀与 `UiText` 的 `正在下载`/`启动失败`/`模型下载失败` 英文值对齐，保证英文失败页检测。
- **手动切换**：菜单新增“界面语言（跟随系统 / 简体中文 / English）”；确认后写入 `ui_language`、`recreate()`；录音/重新转写/下载中拒绝切换；切换会丢失当前页面未保存转写。未新增权限或网络访问。
- **验证与边界**：`UiTextTest` 33 项断言（JVM 共 143）、页面契约新增英文页 14 标记/无 CJK/确定性、482 条映射（474 条中文文案 + 8 条标点辅助）覆盖/包裹/占位符检查；模拟器 en-US→English（含英文引导、主界面、失败页重试、TTS 文件转写 239 字/4 句）、zh-CN→中文、手动切换并返回跟随系统；英文主要对话框无未翻译中文；空间预检 `mkdirs()` 修复。v1.6.4 起 English 模式已提供完整英文版隐私政策/更新日志/修改说明（见 J）；真实设备项见 `DEVICE-VALIDATION.md` D-I1～D-I5。


**H. 长录音修复与诊断包（v1.6.2，已落地）**

- **引擎**：`tinyasr/src/session.rs` 的 `Session::frame()` 增加 `overdue = pos - open0 >= CAP && pos - full_at >= CAP / 4`，未提交区达到 20 秒且新增音频 5 秒时强制重解码，避免慢设备 `gap` 增长导致未提交区/内存无界增长（上游 issue #72）；补丁 `tools/patches/tinyasr-session-overdue.patch`，重编 `tinyasr.wasm`（888,359 字节 / `695bb665…`）与 `tinyasr-relaxed.wasm`（884,445 字节 / `bda9254d…`），模型与 API 未变。 **v1.6.6 追加提交修复并再次重编，当前 WASM 哈希见 L 与 `TEST-REPORT.md` §v1.6.6；上述 888,359/884,445 字节哈希仅指 v1.6.2 产物。**
- **页面恢复**：Worker `error` 消息与 `onerror` 进入同一处理；有录音时 `closeMic`/停计时/结束“识别中”/合并未提交文字/保留 WAV 回放与保存/调用原生错误弹窗/触发自动保存，随后终止旧 Worker 并在当前页面重建（清模型表，按需重载）；恢复后提示并恢复按钮。文件模式保留 error 状态与已有文字。测试钩子 `__tinyasrSimulateEngineError` 仅用于 E2E/调试构建。
- **诊断快照与下载**：页面 `__tinyasrDiagnosticSnapshot()` 只输出状态/计数/错误（无正文/音频）；`DiagnosticPack.buildZip()` 输出确定性 `report.txt`/`page-diagnostic.json`/`tinyasr.log`；`DiagLog.exportDiagnostics()` 写 MediaStore `下载/TinyASR/tinyasr-diagnostics-*.zip`（旧系统/失败回退）。诊断日志对话框“下载诊断/Download”与引擎错误弹窗“下载诊断包/Download bundle”均触发；英文文案与中文同步。
- **测试**：`DiagnosticPackTest` 23 项（JVM 共 166）；`test_web_patch.py` 增加恢复/诊断钩子与禁止旧错误格式；E2E 增加诊断快照、模拟引擎错误恢复与恢复后真实转写；模拟器验证中英文菜单/对话框、ZIP 内容与调试构建错误弹窗一键下载。真机 57 项待执行（D-E1～D-E5）。

**I. 无障碍与诊断增强（v1.6.3，已落地）**

- **诊断筛选**：`LogFilter` 将时间戳条目与堆栈续行归组，支持普通关键词、`tag:`、`level:` 与多条件 AND；诊断对话框增加搜索框（大字体可换行）、实时计数、固定 300dp 日志区、两行三列按钮；复制当前筛选结果，下载/分享完整诊断包。
- **分享诊断包**：`DiagLog.buildDiagnosticZip()` + `writeDiagnosticShareFile()` 写 cache；`RecordingProvider` 新增 `/diagnostics/<file>`（application/zip、防穿越、只读、每次授权）；原生 `ACTION_SEND` + 临时读授权 + 系统 Chooser。不新增权限。
- **通知权限入口**：录制与后台设置列表显示策略✓、通知权限状态/点按管理、录音文件设置；已允许跳系统通知设置，未允许申请运行时权限，拒绝后显示说明；Android 12- 显示无需授权。
- **无障碍/大字体**：底部按钮与诊断按钮 ≥48dp、自适应字号、最多两行；标题 accessibilityHeading、WebView/加载进度 contentDescription、计数 live region；模拟器默认与 200% 字体验证无截断。
- **测试**：`LogFilterTest` 21（JVM 187）；E2E 英文页 UI/转写/时间轴/诊断/错误恢复重转写；模拟器验证筛选、分享 Chooser、通知权限允许/未允许/请求/拒绝说明、200% 字体。真机 62 项待验证（D-A1～D-A5）。英文完整文档与 JSON lines 日志未并入（v1.6.4 已补齐，见 J）。

**J. 结构化阶段事件与英文完整文档（v1.6.4，已落地）**

- **事件模型**：`DiagLog.event(kind, tag, fieldsJson)` 写 JSON Lines 到 `filesDir/logs/events.jsonl`（约 1 MiB 轮转至 `events.old.jsonl`，`clear()` 同步清空）；字段 `ts/uptimeMs/sinceInitMs/kind/tag/fields`，解析失败的字段存入 `raw`；`readEvents()` 供诊断包读取当前文件。`NativeBridge.event(kind, fieldsJson)` 复用 `trustedPage` 校验并限制长度；`NativeBridge.log` 首次页面就绪写 `page_ready`。
- **阶段接线**：`WebAssetServer.openCached` 写 `model_cache_hit`；`startStreamingResponse` 在流式响应开始计时、校验改名后写 `model_download`；`prepare_web_assets.py` 注入 `__tinyasrDiagEvent` 与录音 `startedAt`，`__tinyasrOnWorker` 在 `loaded` 写 `model_loaded`、在实时录音首次出现非空 `words/open/tail` 时写一次 `first_text`（仅实时录音；文件转写不触发）。
- **诊断包与测试**：`DiagnosticPack.buildZip` 按确定性顺序写入 4 条目并在 `report.txt` 末尾列 Structured events；`DiagnosticPackTest` 由 23 增至 30 项，JVM 合计 194。
- **英文文档**：根目录 `PRIVACY_en.md`/`CHANGES_en.md`/`CHANGELOG_en.md` 完整英文版；`build-apk.ps1` 同步进 `assets/licenses/`；`MainActivity.docAsset()` 按 `UiText.isEnglish()` 选择中/英文；`check_apk.py` 校验资产、逐字节一致、无 CJK 与当前版本行。
- **字体/横屏**：英文自动检测标签缩短为 `Auto-detect language`；`showLogsDialog()` 日志区高度 `min(300dp, max(72dp, heightPixels - 360dp))` 并外层 `ScrollView`；模拟器验证 150% 竖屏、横屏默认/150% 下主界面、菜单与诊断对话框完整可点。
- **验证与边界**：模拟器真实模型下载（33,400,935 字节，约 7 秒）与加载（406 ms）产生事件，`first_text`（1238 ms）由合成录音状态验证页面钩子；最终 APK 诊断包 11,509 字节、4 条目、39 行合法 JSON（含历史事件）；英文三份文档可打开；真实麦克风首字延迟、事件轮转、真机小屏/分屏、TalkBack/系统设置/接收方仍待真机。


**K. 自动检测优先与诊断脱敏（v1.6.5，已落地）**

- **检测优先（O-03）**：页面自动模式无 `savedLang()` 时 `detectFirst=true`，录音先开始并仅在内存缓冲（`rec.waiting`），不向 Worker 发 `audio`；tinylid 阈值命中后 `switchTo()` 下载检测语种、`replay` 回填缓冲 chunks 与 context；`finalCheck()` 对停止时无可信结果按最可能/已记住/默认语种回退转写；`switching`/`confirmed`/`done` 防并发；保存语种快路径与手动/文件路径不变。
- **诊断脱敏（O-07）**：`DiagnosticRedactor` 纯 Java 模式脱敏（设备字段/指纹/display/系统属性/UA/页面 UA、常见路径、URI、媒体与文档文件名）；`DiagLog` 报告/导出/分享支持 `redact` 重载，ZIP 仍四条目并在 `report.txt` 标记 `Redaction: enabled`；默认不勾选，引擎错误弹窗保持完整诊断；脱敏为尽力而为。
- **界面与测试**：`MainActivity` 下载/分享确认框改为可滚动自定义视图（正文 ScrollView + 脱敏复选框 + Cancel/确认按钮），验证 150% 字体；`web_i18n_en.json` 97 条、`ui_i18n_en.json`/UiText 524 条；页面契约 62/11 + 英文 23；`DiagnosticPackTest` 50、JVM 214；E2E 新增 3 个 Chrome 虚拟麦克风实时用例（最终 CI：中文环境英文语音仅请求 en、英文环境中文语音仅请求 zh、已保存 en 约 1 秒预加载）；模拟器最终包验证未脱敏/脱敏 ZIP 对比与 150% 确认框。真实麦克风检测/准确率与真实 ROM 脱敏覆盖待真机。


**L. 长录音实时提交修复（v1.6.6，已落地）**

- **证据**：真机 1.6.2 诊断包（HUAWEI SGT-AL10 / Android 16 / WebView 114）最新会话 29 分 17 秒后台录音 `audioChunks=87301`、`audioSeconds=1756`、`transcript.chars=330`，但 `paragraphs=0`、`timelineSegments=0`、`lastError=""`、`recoveryCount=0`；旧版 1.5.1/1.6.0 出现 `capacity_overflow`/`rust_oom`。桌面 Chrome 虚拟麦克风连续中文 130 秒复现 0 commit、0 段、停止后仍积压。
- **根因**：中文长句在 `Session.open` 常只有一个词片（`ws.len()==1`）；`commit(false)` 的句末分支只遍历 `0..ws.len()-1`，CAP 分支要求 `ws.len()>1`，两者均无法冻结；`dec_len` 与原始开放区无限增长，v1.6.2 的 `overdue` 强制重解码反而让 Worker 反复完整解码越来越大的区间，逐渐落后实时。
- **修复**：`tools/patches/tinyasr-session-commit.patch` 在 `Session::commit()` 中查找最近一个同时满足 `full_at - te >= SURE` 且稳定出现在 `prev_ends`（0.12 秒内同词）的句末，避免最新句末未就绪时直接返回；`dec_len > CAP` 时若为单词片（或无多词停顿候选）则在当前 `pos` 强制冻结整个开放区并令 `ctx=0`（跨切点携带上下文会让中文词片被 `w.t >= o0` 整段过滤，开发中已实测导致提交后 30 秒无新词）。多词路径仍优先最长停顿并保留 `CTX`。
- **构建与验证**：重编单线程 WASM：`tinyasr.wasm` 888,328 字节 / `6963555c…`、`tinyasr-relaxed.wasm` 884,414 字节 / `68450da6…`；模型、页面、FFI、权限与 `tinyasr-mt*` 未改。`e2e_web_test.py` 新增 `run_live_continuous_commit_test()`（60 秒连续中文虚拟麦克风），最终 CI：`audio_s=22 chars=79 paragraphs=1 segments=5 elapsed=22.1s active=True error=''`；开发期 80 秒探针：约 300 字、时间轴 8 段、Worker 接近实时。JVM 维持 214；最终 APK 1,018,583 字节 / `6fe3d1fae6b6a21903eb7f06b5831d5143de1b743555cf233d7e7f0393885354`。真实设备长录音/后台/锁屏、不同语速与噪声下强制切分准确率仍待 D-E1。


**M. 发布工程与合规收尾（v1.6.7，已交付）**

- **SPDX 许可头（C-05）**：既有 48 个 + 本版新增 2 个自有 `.java`/`.py`/`.ps1`（共 50 个）加入 `SPDX-License-Identifier: GPL-3.0-or-later` 与 `Copyright (C) 2026 TinyASR Android contributors`；Java 位于 `package` 前、Python 位于 shebang 后、PowerShell 位于 `#requires` 后；`tools/gen_ui_text.py` 的模板同步，重新生成 `UiText.java`（524 条映射，581 行）与仓库一致；`release_artifacts.py --check-spdx` 检查前 4 行，缺失或过晚都失败。上游 TinyASR 源码未改。
- **对应源码包（C-07）**：`tools/release_artifacts.py` 按白名单打包 `app/src`、`docs`、`tools`、14 个根目录文档/脚本与上游快照（`Cargo.toml`、`Cargo.lock`、`LICENSE`、`README.md`、`src`、`include`、`web`），跳过 `.git`、`__pycache__`、`node_modules`、`target`、`models`、`.gradle`、`.idea` 与 `.pyc`/`.pyo`；包内 `SOURCE-README.md`（布局、APK 复现命令、WASM 重建命令与路径敏感说明）与 `SOURCE-MANIFEST.sha256`（其余 155 个条目）；固定 1980-01-01 时间戳、0644 权限、排序条目；内部两次生成到临时目录要求 SHA-256 相同并校验结构与清单；最终 156 条目、约 5.8 MB，`dist/TinyASR-Android-1.6.7-source.zip`。不含模型权重、签名密钥、构建缓存。
- **发布清单（O-10 部分）**：`dist/TinyASR-Android-1.6.7-release.json`（`schema=1`，`sort_keys=True`，UTF-8/LF）记录版本、APK 与源码包的文件/大小/SHA-256、两个单线程 WASM、中英文页面、模型清单（revision `fd84d0d9…f056`、41 文件、哈希）、上游基线 `39021c5…`、两个补丁哈希、SPDX 文件数 50 与 `GPL-3.0-or-later`；写出后由 `verify_release_manifest()` 重新读取并与重新计算的结果比较。源码包与发布清单自身哈希只写入发布清单，不写入包内文档以避免自引用。
- **CI 第 6 步（E-01/O-10 部分）**：`tools/ci.ps1` 由 5 步扩为 6 步，在 APK 校验后运行 `tools/test_release_artifacts.py`（51 项：SPDX、白名单/排除、固定时间戳/排序、两次生成一致、mtime 与内容敏感性、内部清单/发布清单篡改检测、缺失 APK、CLI 默认版本）与 `release_artifacts.py`；新增参数 `-UpstreamDir`（默认同级 `tinyasr`）与 `-SkipReleaseArtifacts`；`CI_OK` 追加 `release=ok|skipped`。`release_artifacts.py` 未给版本时从 `build-apk.ps1` 读取。
- **验证与边界**：最终 `CI_OK version=1.6.7 (20) ... e2e=ok repro=identical release=ok`；`SPDX_OK files=50`、`SOURCE_PACKAGE_OK entries=156`、`RELEASE_MANIFEST_OK`、`RELEASE_ARTIFACT_TESTS_OK passed=51`、`REPRODUCIBLE_OK`、`APK_CHECK_OK`；APK 1,022,679 字节 / `9bc4182d…`（较 v1.6.6 +4,096 字节，来自随包文档与版本信息更新；Java 逻辑、页面、WASM、模型清单与权限未变）。源码包不含模型与签名密钥，无法离线重建已签名 APK；WASM 路径敏感；托管 CI、Linux/Lint、渠道包与签名发布自动化仍待办；真机 62 项与 D-E1 复验仍待执行；本次未 commit/push。

**N. 日志保存与检索优化（v1.6.8，已交付）**

- **触发证据**：1.6.7 真机包（HUAWEI SGT-AL10 / Android 16；08:38:50）日志 1,396,827 字节已达旧 1.5 MiB 上限约 91%，22 小时内 21 次进程/Activity 启动、12 个版本混在一起；7 条致命 WASM 错误全为 INFO `[page-status]`，按提示 `tag:engine`/`level:error` 均查不到；1.6.7 期间两次打开日志/导出后出现无 `onDestroy`/无崩溃记录的新进程启动；对话框 93 秒无操作记录、导出后筛选状态错位；日志 `tinyasr.old.log`/`events.old.jsonl` 不进诊断包。
- **保存**：`DiagLog.MAX_BYTES=2 MiB`；`readAll()` 合并 `tinyasr.old.log`+`tinyasr.log`，`readEvents()` 合并 `events.old.jsonl`+`events.jsonl`（保证换行边界，取消按字节截断）；诊断包仍 4 条目（`tinyasr.log`、`events.jsonl` 内容为合并历史），`report.txt` 增 `Log retention: …`；`clear()`（清空确认后）仍删除两段日志与事件。`init` 用 `processStartLogged` 每真实进程只记一次 `app process start`，进程内 Activity 重建清理 stale clean marker；`DiagLog.init` 首次检查 `diag_state.clean_exit_ms` 输出 clean/absent 退出标记；`MainActivity.onDestroy` 在 `isFinishing()` 时 `markCleanExit()`；`onTrimMemory(level≥UI_HIDDEN)` 与 `onLowMemory` 记录（`lifecycle` tag）。原生崩溃/ANR 仍需系统 logcat。
- **检索与对话框**：`LogFilter.Index`（一次解析、缓存小写文本与全文，空查询 O(1)）；`MainActivity.showLogsDialog()` 150 ms 防抖 + `ioExecutor` 后台筛选 + `filterGen`/`loadGen` 取消过期结果，计数行新增“刷新”；导出改为 `exportDiagnosticsAsync(reload[0], …)` 完成后再加载并按当前筛选重算；清空二次确认；复制失败捕获并提示；操作日志覆盖打开/关闭（长度、筛选状态、匹配/总数）、刷新、筛选（只记 queryLen/matched/total/ms，不记原文）、复制（filtered/chars）、下载/分享确认打开、清空请求/取消/确认；关闭事件给出本次会话摘要。
- **接口与分级**：`NativeBridge.log()` 对 `page-status` 的 `出错：`/`Error: `、启动失败、模型下载失败使用 `ERROR` 交给限频的 `fromJs`（页面自身未改，页字节不变）；`LogFilter.Javadoc`/搜索提示改为 `tag:page-status`；新增映射“刷新”“清空诊断日志？”及确认文案、“复制失败”“出错：”，移除旧 `tag:engine` 提示与“(仅显示最近日志；更早内容已滚动)”。
- **验证与边界**：JVM **224 项**（`LogFilterTest` 31，新增 Index 复用、真实 page-status 错误、CRLF/空值、2000 条日志复用）；Android 15 ATD 模拟器 v1.6.8 实测：打开日志（509 entries）、筛选 `tag:page-status` 37/509、复制 3,721 chars、刷新保持筛选 37/514、导出 4 条目 + `Log retention:`、导出后筛选仍生效、清空取消/确认（确认后 2 entries 且筛选保留）、干净退出→新进程 `clean onDestroy at …`、`am kill`→`absent`、后台 `onTrimMemory level=20`、注入 `tinyasr.old.log`/`events.old.jsonl` 后 `rotation` 搜索命中 1/123 且导出 ZIP 含旧日志行与 `old_event_marker`。最终 APK 1,030,871 字节 / `6a6a5ac0…`；真机 150%/200% 字体计数行与长时滚动/真实崩溃对照 logcat 待 D-A2/D-A3；长录音/WASM 未改。

### 9.5 不建议 / 暂缓

- **翻译、摘要/LLM 改写、云同步/云备份**：当前引擎只做转写（无翻译 API/模型），需要云端或新模型，违背“音频与文字不上传”的既有隐私承诺，并显著增加合规与成本；暂不做。
- **说话人分离（谁在说话）**：WASM 导出与模型没有 diarization 能力，需要新模型与算法；暂不做。
- **多线程 WASM（`tinyasr-mt`）**：页面没有 COOP/COEP 跨源隔离，当前单线程已可用；留待 v2.0 或独立容器方案。
- **复杂字幕编辑器（拖拽改时间、波形对齐）**：需求未验证；先做版本/重转录/批导出，若真实用户有强需求再立项。
- **原生 Rust 引擎 v2.0**：风险与投入高；仅在 WebView/性能成为主要瓶颈且有量化证据时启动。
- **在线检查更新、应用商店分发、AAB**：等有发布渠道与托管能力后再做。

### 9.6 风险、依赖与验收门禁

| 类别 | 风险 / 依赖 | 应对 |
|---|---|---|
| 真实设备 | 静音模拟器掩盖麦克风、音频路由、分享接收、Android 8–9 问题；v1.6.0–v1.6.8 既有项（通知权限/后台下载/真实存储不足、系统语言与英文流程、真实麦克风 `first_text` 与检测耗时、脱敏覆盖、长录音连续提交、日志刷新/退出标记）；v1.6.9 新增离线导入真实系统文件选择器/文件来源、旧 WebView 负向对话框、导入取消/空间不足/下载中互斥、真机大字体下的导入按钮/摘要；鸿蒙/卓易通无设备 | `DEVICE-VALIDATION.md` 真机清单 v1.6.9（**64 项**，含 D-D1～D-D8、D-I1～D-I5、D-E1～D-E5、D-A1～D-A5、D-O1～D-O4、D-W1～D-W3）；在 TEST-REPORT 记录设备/系统/WebView/语言；关键路径至少 1 台真机 + 若可借到鸿蒙/卓易通则补测 |
| 数据兼容 | `.json` v2 迁移/旧版 APK 读取；修订膨胀 | 保持顶层镜像字段；schema 校验与回退；修订上限 + 体积上限；专项单测与“v1.4.2 安装包读取新文件”验证 |
| 发布合规 | 源码包需与发布字节对应、包含上游已打补丁源码；包内文档若在最终门禁后修改会与源码包不一致；源码包/清单自身哈希自引用 | v1.6.7 起第 6 步自动生成两次构建字节一致的源码包与发布清单并在写后复核；`SOURCE-MANIFEST.sha256` 校验全部条目；最终门禁之后不再修改源码包内文件；源码包/清单最终哈希只写入 `release.json`；模型与签名密钥不入包 |
| 日志与诊断 | 旧 1.5 MiB 单段滚动会丢前半段；page-status 致命错误记 INFO；对话框快照/导出后状态错位/清空无确认；退出原因不可辨别；原生崩溃/ANR 无应用层堆栈 | v1.6.8 单段 2 MiB 并合并当前/旧段与事件、ERROR 分级、Index 后台筛选+刷新+状态修复+清空确认+操作留痕+退出标记/内存回调；长日志/大字体真机验证待 D-A2/D-A3；原生崩溃/ANR 需系统 logcat；`selectedTree` 相关日志不写入敏感原文 |
| 离线导入与启动预检 | SAF 选择器缺失/差异；ZIP 路径穿越/重复/超限；导入与下载竞态；配额/空间不足；旧 WebView 特性缺失；测试用选择器不代表真机 | `OfflineImportPolicy`（36 项）+ `WebViewCapabilityPolicy`（11 项）纯 Java 断言；ZIP 预检/流式大小+SHA-256/`.importing` 原子替换/互斥；模拟器以临时外部测试选择器覆盖离线导入正/负路径与离线转写；ATD 无系统选择器、无旧 WebView，对应真机 D-O/D-W 清单保持待验证；首版冒烟不覆盖下载/转写 |
| 页面补丁 | 上游页面/Worker 文案与结构脆弱（E-02）；热词需改 Worker | 补丁契约测试；集中注入；每次升级上游先跑契约测试与 E2E；Worker 补丁保留无上下文回退路径 |
| 权限与隐私 | 下载通知前台服务/权限；热词、修订、字幕分享与界面语言偏好带来新的数据说明 | 每个新权限/偏好同步 Manifest/README/PRIVACY（v1.6.0 新增 `FOREGROUND_SERVICE_DATA_SYNC`；v1.6.1 新增本机 `ui_language` 偏好并同步 PRIVACY，无新增权限；v1.6.9 新增 `<queries>` 与离线导入/预检说明，无新增权限）；`check_apk.py` 精确校验 7 权限；下载通知拒绝时无通知但应用内继续；热词/界面语言仅本地；导出/分享仅用户触发 |
| 维护性 | `MainActivity` 已 4,480 行、`WebAssetServer` 1,161 行、`DiagLog` 646 行、`OfflineModelImporter` 570 行、`OfflineImportPolicy` 155 行、`WebViewCapabilityPolicy` 88 行、`LogFilter` 174 行、`UiText` 映射 579 条（571 中文 + 8 标点），继续堆功能易回归；v1.6.9 新增 SAF 导入、ZIP 安全、缓存互斥、能力预检与模拟器冒烟自动化，但真机 TalkBack/系统设置/接收方、真实麦克风检测、真实 ROM 脱敏与 v1.6.6 真机长录音仍缺 | 新增界面中文文案必须同步 `ui_i18n_en.json` 并重新生成 `UiText.java`（契约测试会拦截遗漏）；同步更新英文文档、页面事件与脱敏测试；新增纯逻辑配 JVM 测试；模拟器 smoke 已脚本化（可选 `-SmokeAvd`，首版范围仍小）；v1.6.7 起自有源码带 SPDX 头，`release_artifacts.py`/`test_release_artifacts.py` 自动校验许可头、源码包与发布清单，文档/源码改动后需在最终门禁重建源码包 |
| 测试时间 | 模拟器冷启动与真机占用时间 | 首版 `android_smoke.py` 已覆盖安装→启动→预检→主页面→菜单/诊断→干净退出，可复用已有 `--serial` 或 `--avd` 启动；下载/转写/TTS 导入/字幕/播放器自动化留待后续与有加速的 runner |

**每版本统一验收门禁**：`JAVA_TESTS_OK`（v1.6.9 为 271 项，含 `OfflineImportPolicyTest` 36、`WebViewCapabilityPolicyTest` 11）；`E2E_OK`（含 4 个 Chrome 虚拟麦克风实时用例）；`build-apk.ps1` 成功且 `apksigner` v2+v3、`zipalign` 通过；37 条目无模型文件、权限清单与预期一致；包内 CHANGELOG（中英文）/页面/探针页/许可/英文文档与源同步；v1.6.7 起第 6 步 `RELEASE_ARTIFACT_TESTS_OK passed=51`、`SPDX_OK files=58`、`SOURCE_PACKAGE_OK entries=165`、`RELEASE_MANIFEST_OK`，`CI_OK` 带 `release=ok`；可选 `android_smoke.py`/`ci.ps1 -SmokeAvd` 输出 `SMOKE_OK`；源码包/发布清单最终哈希只写入 `release.json`；`TEST-REPORT.md` 新增对应摘要（测试/静态/模拟器/设备/限制）；未验证的真实设备项明确列出，不默认已通过。

### 9.7 推荐结论

- **如果只做一件事**：做**真机验证 + 兼容性修复**（成本最低、信息量最大；`DEVICE-VALIDATION.md` 现有 **64 项**，新增 v1.6.9 D-O1～D-O4 离线导入与 D-W1～D-W3 WebView 预检；加上 v1.6.0–v1.6.8 既有通知/下载、系统语言、长中文录音、引擎恢复、日志、真实 TalkBack、分享接收、小屏/横屏项）。
- **v1.6.3 已交付**：无障碍与诊断增强——`LogFilter` 关键词/`tag:`/`level:` 搜索筛选与计数、两行三列诊断按钮、复制筛选结果；分享诊断包（cache + 只读 Provider + 系统分享）；通知权限状态/管理入口与拒绝说明；主界面/对话框 ≥48dp、自适应字号、两行标题与无障碍标签；英文页完整自动 E2E；`LogFilterTest` 21 项使 JVM 合计 187；最终 APK 969,204 字节 / `b0cea4407d4f231dfb918d7ca462d287e1eef261cfe23df84e87fd24da9373ec`，`ci.ps1 -CheckRepro`、E2E 与 APK 校验均通过；模拟器已验证中英文对话框、tag/level 筛选、分享 Chooser、通知权限请求与 200% 字体。
- **v1.6.4 已交付**：结构化阶段事件 `events.jsonl`（页面就绪/模型下载/缓存/加载/首字延迟）与四条目诊断包；English 界面完整英文 PRIVACY/CHANGES/CHANGELOG；150% 字体与横屏布局修复；`DiagnosticPackTest` 30 项使 JVM 合计 194；最终 APK 1,010,391 字节 / `1c18b01fc29f455946f674be2935398ceabc495a2a15fdf07a5a63731cd56ee2`（36 条目、7 权限），`CI_OK`。
- **v1.6.5 已交付**：自动检测优先（O-03，首次不预下载错误语种；Chrome 虚拟麦克风 3 场景验证）与诊断脱敏导出（O-07，`DiagnosticRedactor`、下载/分享确认框脱敏复选框、150% 可滚动确认框）；`DiagnosticPackTest` 50 项、JVM 合计 214；最终 APK 1,018,583 字节 / `9162ad5ecbbe5b4389fd2190a6e89e00392633c7ee10332752fb1ffb6107ed9f`（36 条目、20 类、7 权限），`CI_OK`。
- **v1.6.6 已交付**：修复长录音连续语音永不提交（`Session::commit()` 单词语片 CAP 冻结、句末选择、强制切点 `ctx=0`），重编两个单线程 WASM；真机 1.6.2 的 29 分 17 秒仅 330 字草稿/0 段问题与桌面 130 秒 0 commit 复现均已定位；新增 `live-long-zh-commit` 回归（最终 CI：22.1 秒时 `paragraphs=1`、`segments=5`），JVM 维持 214；最终 APK 1,018,583 字节 / `6fe3d1fae6b6a21903eb7f06b5831d5143de1b743555cf233d7e7f0393885354`（36 条目、20 类、7 权限），`CI_OK`。
- **v1.6.7 已交付**：发布工程与合规收尾——50 个自有源码文件 SPDX 头；`tools/release_artifacts.py` 自动生成可复现源码包（156 条目，Android 工程 + 已打补丁上游源码 + README + 清单）与发布清单（APK/源码包/WASM/页面/模型清单/补丁哈希）；`test_release_artifacts.py` 51 项；`ci.ps1` 6 步、`CI_OK ... release=ok`；最终 APK 1,022,679 字节 / `9bc4182d598b74cc62944f6a11e44a264987c60a53a98c62b0da6a2ef7739ae1`（36 条目、20 类、7 权限）；真机无新增行为，62 项仍待执行。
- **v1.6.8 已交付**：日志保存与检索优化——`tinyasr.log` 2 MiB 分段并合并当前/旧段与事件（诊断包仍 4 条目，report 加 `Log retention:`）；页面 `page-status` 错误/启动/模型失败改记 ERROR；`LogFilter.Index` 复用 + 150 ms 防抖后台筛选；刷新按钮、导出/清空后筛选一致、清空二次确认、复制失败提示、操作摘要日志；每进程一次进程启动与 clean/absent 退出标记、`onTrimMemory`/`onLowMemory`；JVM 224（`LogFilterTest` 31）、`UiText` 528；Android 15 ATD 模拟器实测日志筛选/刷新/复制/导出/清空/退出标记/旧段合并；最终 APK 1,030,871 字节 / `6a6a5ac0705ff9fe825125e96adf6269d81233754ce7920b2b39d660e7fdb290`（versionCode 21，36 条目、20 类、9,043 行、7 权限），`CI_OK ... release=ok`；页面/WASM/模型/权限未改。
- **v1.7.0 已交付（工程加固子集）**：GitHub Actions 工作流（Windows/Ubuntu `host` + Ubuntu 临时密钥 `apk-smoke`）、跨平台脚本（Windows PS5.1 完整门禁；WSL Linux 主机门禁、临时密钥构建与 APK 校验）、Android Lint（0 error / 41 warning，35 项包装器单测）、模型夹具下载器（4 个固定模型，17 项单测）与发布工具 52 项/SPDX 62/源码包 172；E-03 关闭。APK 1,059,615 字节 / `b77e05b6fcc1ccfbc36c19198edcd8dc3e00626529f3a1e8c71c6e9fe314a942`（versionCode 23，37 条目、23 类、10,367 行、7 权限），`CI_OK ... release=ok`、`LINT_OK errors=0 warnings=41`、`SMOKE_OK`。首次托管运行 run #9（2026-12-30，提交 `bcdf130…`）三个作业已通过（host E2E 在 Windows 因缺 SAPI 语音跳过、在 Ubuntu 始终跳过）；原 v1.7.0 建议中的体验项未实施。
- **v1.8.0（2026-12-30，临时密钥验证构建通过；正式签名延后至 v2.0 前）**：日志与诊断包 UI 收口——`DiagLog.snapshot()` 增量缓存（正常追加只读新增尾部，第二次刷新 `readBytes=292` 对 `chars=15678`）、`LogFilter.Index.page()` 每页 100 条分页与日志对话框“上一页/下一页/页码指示”、默认最新页与搜索回第 1 页、复制改为“复制本页”（粘贴回读 5663 字符一致）；修复脱敏导出仍含相对路径/文件名及事件流未脱敏的问题；`android_smoke.py` 从 4 次扩展为 93 次 UI 操作并解包校验导出的 4 条目 ZIP、脱敏结果、Chrome/Chooser、清空后日志（359 字符、无 app process start）和干净退出。JVM **285**（LogFilter 44、DiagnosticPack 51）、UiText **583**、`LINT_OK errors=0 warnings=41`、`SMOKE_OK ui_actions=93`；临时测试密钥 APK 在 Android 15 ATD 通过。版本号/`CHANGELOG`/`CHANGES`/文档已更新至 1.8.0/24；完整门禁（临时密钥，副本中 `check_apk --cert-sha256` 使用临时证书指纹）→ `CI_OK version=1.8.0 (24) ... e2e=ok repro=identical release=ok`、`E2E_OK`、`REPRODUCIBLE_OK`、`RELEASE_ARTIFACT_TESTS_OK passed=52`、SPDX 62、源码包 172；验证 APK **1,063,711 字节 / `ed95ced5…`**。**正式签名发布延后至 v2.0 前，未生成正式签名 APK 与 `dist/` 1.8.0 产物**；系统蓝牙进程在分享目标上的崩溃已记录为非本应用崩溃。
- **v1.8.1（2026-12-30，临时密钥验证构建通过；正式签名延后至 v2.0 前）**：下载与缓存体验——`DownloadProgress` 根据刷新间隔估算 ETA（16 项 JVM 断言），失败/取消/遗留暂停条目提供行内“重试”（复用校验/续传/单飞/配额流程），41 个模型/组件拥有中英文名称并在下载列表、缓存列表、删除确认、Toast 与前台通知中使用；缓存条目显示本地化名称、大小、下载时间（mtime）与“已校验/待校验”；`hasUsableNetwork()` 增加 `NET_CAPABILITY_VALIDATED`/`NOT_SUSPENDED`。JVM **306**、UiText **629**、SPDX **67**、源码包 **177**；临时密钥验证 APK **1,071,903 字节 / `b4d1b123…`**，完整门禁 `CI_OK version=1.8.1 (25) ... e2e=ok repro=identical release=ok`、Lint 0 error/41 warning、`SMOKE_OK ui_actions=93`；Android 15 ATD 实测下载管理器 Wi‑Fi 开关、缓存上限 300→150→300 MiB、本地化缓存列表（已校验/待校验、下载时间）与删除确认。**U-04/U-07/S-10 在台账关闭（当时 39/13/0）**；正式签名发布延后至 v2.0 前；ETA/重试的实时网络路径未在离线 ATD 模拟器执行，真机 64 项仍待测。
- **v1.8.2（2026-12-30，临时密钥验证构建通过；正式签名延后至 v2.0 前）**：隐私与安全收口——菜单新增“隐私与安全（敏感模式）”，默认关闭，开启后主窗口设置 `FLAG_SECURE` 阻止截屏/录屏并隐藏最近任务预览，关闭立即清除，偏好仅本机 `secure_screen`，不联网/不新增权限；删除无调用方的旧版 `DiagLog.export(Context)` 与 5 条死文案，不再写公共 `tinyasr-log-*.txt`，保留用户主动诊断包下载/分享与复制。JVM **309**（`UiTextTest` 41）、UiText **633**（625 中文 + 8 标点）、SPDX **67**、源码包 **177**；APK **1,071,903 字节 / `29475e3f…`**；完整门禁 `CI_OK version=1.8.2 (26) ...`、Lint 0 error/41 warning、`SMOKE_OK ui_actions=93`。Android 15 ATD 实测默认 Off→开启后窗口 `SECURE`→冷启动仍为 `SECURE` 且对话框 On→关闭后清除并恢复 Off；无头 ATD `screencap` 前后均为黑图，截屏拦截以窗口标志为准。**C-08、S-09 在台账关闭（41/11/0）**；真机 64 项暂缓（用户反馈真机 1.7 运行正常、可获取日志；不连接 adb/不直接安装）；正式签名发布延后至 v2.0 前。
- **下一步**：优先推进不依赖正式签名与真机的优化项——v1.7.1 验证收口（评估/清理 41 条 Lint warning、Linux E2E 外部 WAV 路径、Playwright Chromium 发现、托管 E2E 观测）与后续 E-02 Web 补丁治理、F-10 页面级多轮历史、E-04 状态对账/遥测、E-06 跨平台 E2E 等；按用户决定，v2.0 前不提示、不推进正式签名发布，真机 64 项验证暂缓（不连接 adb、不直接安装 APK）；热词偏置准确率增益仍需人工样本，暂不提示真机执行。
- **v2.0 原生引擎** 暂缓，不建议在 v1.6 周期启动；界面多语言与下载/首启体验不改变“音频不上传”的架构。

