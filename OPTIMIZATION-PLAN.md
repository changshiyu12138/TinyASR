# TinyASR 安卓项目：代码审计与优化完善建议方案（含实施状态）

- 审计对象：`D:\codes\tinyasr-android`（安卓封装）
- 关联上游：`D:\codes\tinyasr`（dkaraush/tinyasr，commit `39021c5`，GPL-3.0-or-later）
- 首次审计：2026-12-29；**状态更新：2026-12-29（对应已交付 v1.6.2）**
- 范围：UI、操作性/易用性、功能、安全性、版权合规，以及支撑上述方面的工程质量与测试

> 本文档同时是**实施台账**：每条问题都带状态（✅ 已完成 / 🟡 部分完成 / ⬜ 待办）与落地版本。
> 代码引用格式为“文件:行号”。“已完成”均指在本机模拟器（Android 15 / API 35）与主机 Chrome 上通过验证，证据见 `TEST-REPORT.md`。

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
| **1.6.2** | **15** | **961,012** | **修复长中文录音 WASM 崩溃（上游 issue #72 overdue 上限，重编单线程 WASM）；引擎出错自动停录/释放麦克风/保留文字/重建 Worker+原生弹窗；诊断包 ZIP 下载（设备/WebView/页面状态/日志）+ DiagnosticPackTest 23 项** | **当前交付** |

当前 APK：`dist/TinyASR-Android-1.6.2.apk`，SHA-256 `bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861`（961,012 字节，versionCode 15），7 项权限，v2+v3 签名，签名证书 SHA-256 `b2f72800…65c7`（与 1.1.x 起一致，可覆盖升级并保留模型缓存、设置、已保存录音、时间轴、转写版本、识别上下文与界面语言偏好）。上一版 1.6.1（924,148 字节 / `4557090c…`）与 1.6.0（874,926 字节 / `9644ca76…`）归档在 `dist/old/`。

### 0.2 代码规模现状

| 模块 | 行数 | 说明 |
|---|---:|---|
| `MainActivity.java` | 3728 | | WebView 宿主、权限、文件/分享导入、剪贴板与编辑、菜单/诊断/许可/更新、录音生命周期与后台策略、音频焦点；v1.4.0–1.4.2：录音库、时间轴字幕、内置播放器；v1.5.0：重新转写、版本管理、批量字幕、字幕文件分享；v1.5.1：识别上下文；v1.6.0：下载暂停/继续、通知权限、首启失败页、三步引导；v1.6.1：界面语言菜单/确认/阻止切换、`recreate()` 重载；v1.6.2：引擎错误弹窗/一键诊断包、诊断包下载、`onEngineError` 桥 |
| `WebAssetServer.java` | 1072 | | 本地虚拟 https 源、模型单飞下载、SHA-256 清单校验、缓存与清理互斥、外部请求拦截；v1.6.0：暂停/继续、空间预检 +16 MiB、当前实例与下载状态；v1.6.1：`index_en.html` 资产与按界面语言选择中/英文页面，空间预检前确保缓存目录存在，错误文本经 `UiText.t()` |
| `DownloadService.java` | 275 | | v1.6.0 新增：`dataSync` 前台服务，通知栏进度与暂停/继续/取消下载动作；500 ms 轮询并自动结束；v1.6.1：通知/渠道/动作文案经 `UiText.t()` 随界面语言切换 |
| `DiagLog.java` | 443 | | 异步有界队列日志、JS 限频、滚动、脱敏展示、纯日志导出；v1.6.1：文案双语；v1.6.2：设备/应用/页面状态诊断报告与 ZIP 导出 |
| `NativeMic.java` | 279 | 原生 AudioRecord 回退、音源/采样率协商、重采样、非阻塞读取与安全释放 |
| `BackgroundRecordingService.java` | 139 | | v1.2.1：`microphone` 类型前台服务 + 常驻通知（含停止动作）；v1.6.1：通知/动作文案经 `UiText.t()` 并随界面语言切换 |
| `AppSettings.java` | 165 | | 设置单一来源（后台策略 / 仅 Wi‑Fi / 缓存上限 / 首启标记；v1.4.0：自动保存/保留条数；v1.5.1：识别上下文；v1.6.1：`ui_language` 偏好 `auto`/`zh`/`en`） |
| `PcmResampler.java` | 59 | v1.3.0：从 `NativeMic` 抽出的流式重采样（可单测） |
| `UiText.java` | 552 | v1.6.1 新增、v1.6.2 扩充：纯 Java 原生映射（497 条：489 条中文文案 + 8 条标点辅助）与界面语言解析/翻译，供全部原生模块调用 |
| `DiagnosticPack.java` | 38 | v1.6.2 新增：纯 Java 确定性诊断 ZIP 构建（report.txt / page-diagnostic.json / tinyasr.log），可被 JVM 测试 |
| `UiLocale.java` | 77 | v1.6.1 新增：读取 `ui_language` 与系统语言，包装 `Context`（资源 locale）并设置 `UiText` 语言 |
| `ResumePlanner.java` | 86 | v1.3.0：断点续传/重试决策状态机（23 项单测） |
| `QuotaPlanner.java` | 69 | v1.3.0：缓存配额 LRU 淘汰策略（8 项单测） |
| `RecordingNaming.java` | 98 | v1.4.0：录音文件名/时长/大小规则与净化（纯 JVM，30 项单测） |
| `RecordingStore.java` | 686 | | v1.4.0/1.4.1：录音库（WAV+JSON、列表、重命名、删除、裁剪、导出、分享意图、时间轴 segments）；v1.5.0：schema 2 转写版本、迁移；v1.6.1：导出提示经 `UiText.t()` |
| `RecordingProvider.java` | 157 | v1.4.0：只读 ContentProvider（`files/recordings` 白名单、拒绝路径穿越）；v1.5.0：新增 `/subtitles/<file>` → `cacheDir/subtitles/`，MIME 支持 `.srt`/`.vtt` |
| `SubtitleFormatter.java` | 162 | v1.4.1：`mm:ss`/`h:mm:ss`、SRT/VTT 生成与转义、带时间轴文本；v1.5.0：`mergeWithOffsets(paragraphs, gapMs)` 多片段偏移合并（纯 JVM，40 项单测） |
| `AllowedModels.java` | 51 | 41 个官方模型文件名白名单（由官方树生成） |
| **Java 合计** | **8136** | 18 个 Java 类；工具：`prepare_web_assets.py` 约 1,240 行、`e2e_web_test.py` 约 374 行、`ci.ps1` 145 行、`test_web_patch.py` 约 350 行、`check_apk.py` 约 231 行、`package_apk.py` 35 行、`run-java-tests.ps1` 约 84 行、`gen_ui_text.py` 94 行、`build-apk.ps1` 127 行 |

### 0.3 问题修复进度

| 领域 | 条目数 | ✅ 已完成 | 🟡 部分完成 | ⬜ 待办 |
|---|---:|---:|---:|---:|
| 功能与可靠性（F） | 11 | 7 | 3 | 1 |
| UI / 体验（U） | 7 | 3 | 4 | 0 |
| 操作性 / 运维（O） | 10 | 7 | 2 | 1 |
| 安全性（S） | 10 | 6 | 4 | 0 |
| 版权合规（C） | 8 | 5 | 3 | 0 |
| 工程质量（E） | 6 | 0 | 5 | 1 |
| **合计** | **52** | **28** | **21** | **3** |

（统计口径：§1 问题清单逐条状态；不含 §8 新增发现 N-01～N-07。v1.5.0 完成录音 schema 2 转写版本/重新转写/批量字幕/字幕文件分享；v1.5.1 完成识别上下文/热词偏置；**v1.6.0 完成 O-01 首启失败页/离线指引与 O-02 下载通知/暂停继续（O 领域 7 完成/2 部分/1 待办），合计由 26/23/3 变为 28/21/3**。F-10 仍因缺少**页面级多轮转写历史（默认关）**而为 🟡；O-03 自动检测优先仍待办。**v1.6.1 新增界面语言自动检测与双语 UI（非原审计条目，不改变 28/21/3 计数）；修复首次下载空间预检因缓存目录未创建被跳过的问题。**）

### 0.4 下一步优先级（剩余工作）

| 优先级 | 事项 | 关联条目 |
|---|---|---|
| **P1（✅ 已完成于 v1.6.0）** | 系统级下载体验：通知栏进度与取消、暂停/继续、剩余空间前置检查——已交付 `DownloadService`（dataSync 前台服务，通知 43，暂停/继续/取消全部）、应用内暂停/继续、下载前 `StatFs` 检查（文件大小 + 16 MiB，不足 HTTP 507） | O-02 ✅、N-06 ✅、O-08 ✅ |
| **P1（部分完成于 v1.6.0）** | 首启失败页的“重试/检查网络/离线指引”已完成（原生失败对话框：重试/网络设置/离线说明 + 错误建议；三步引导覆盖下载/权限/使用/隐私）；**剩余**：分屏向导、O-03 自动检测优先、F-11 离线包导入 | O-01 ✅、F-11 ⬜、O-03 ⬜ |
| **P1** | CI 后续：本地 `tools/ci.ps1` 与 APK 校验已完成（v1.4.3）；剩余：托管流水线、模拟器 smoke 脚本化、Lint/SAST | E-01、E-03、S-07、E-06 |
| **P1** | Web 补丁治理：契约测试已完成（v1.4.3）；剩余：注入钩子/结构收敛、上游 i18n 化 | E-02 |
| **P2** | 页面级多轮转写历史（默认关）。识别上下文/热词偏置已完成（v1.5.1：三路径调用 WASM set_context；准确率增益需人工样本）；v1.5.0 已提供 schema 2 版本、重新转写、批量字幕与字幕文件分享 | F-10 |
| **P2** | 诊断日志搜索/筛选/系统分享（下载前剩余空间检查已在 v1.6.0 完成） | O-07、U-07 |
| **P2** | 无障碍全量走查（TalkBack、字体 200%）、设计 token 统一 | U-05、U-06 |
| **P2** | 构建可复现已完成（v1.4.3，同机同工具链）；剩余：源码包自动产出、SPDX 头、跨机/CI 复现 | N-01、C-05、C-07 |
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
| F-05 | P1 | 下载不可续传/取消/通知/仅 Wi‑Fi | ✅ 1.3.0 | `Range`+`If-Range` 断点续传、按文件取消（保留 `.part`）、429/5xx 指数退避重试、仅 Wi‑Fi 开关、应用内进度面板；**剩余**：系统通知栏进度 |
| F-06 | P1 | 版本号三处来源可能不一致 | ✅ 1.1.1 | 统一读 `PackageManager`；构建脚本默认值与包内版本一致（1.2.1 / 5） |
| F-07 | P1 | 页面 `openMic` 包装依赖对 `getUserMedia` 的临时替换 | 🟡 1.2.0 | 已加 raw→默认参数重试、失败释放音轨、原生回退兜底；**剩余**：长期改为原生统一采集（v2.0） |
| F-08 | P1 | 音频焦点/来电/耳机拔出/蓝牙路由未处理 | 🟡 1.2.0 | 已实现 `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` + `ACTION_AUDIO_BECOMING_NOISY` 自动停录；**剩余**：输入设备选择、蓝牙 SCO、真机路由矩阵 |
| F-09 | P1 | 无 DocumentsUI 时无法导入文件 | ✅ 1.2.0 | `ACTION_OPEN_DOCUMENT`→`GET_CONTENT` 兜底；新增 `ACTION_SEND` 分享导入（3 种 URI 来源） |
| F-10 | P2 | 无历史/导出/分享结果/热词 | 🟡 1.2.0 / 1.4.0 / 1.4.1 / 1.4.2 / 1.5.0 / 1.5.1 | 已支持分享**导入**音频、WAV 保存/录音库、时间轴、SRT/VTT 导出与文本分享、内置播放器（v1.4.x）；v1.5.0 新增 schema 2 转写版本（每录音最多 10 个）、重新转写 WAV、版本切换/删除、全部片段 ZIP、合并 SRT、字幕 `.srt/.vtt` 文件分享；v1.5.1 新增识别上下文（关键词/说明/相关文本/强度 0.5–3.0，默认 1.5），在 start/replay/file 三路径调用 `tinyasr_*_set_context`。**剩余**：页面级多轮转写历史（默认关）；偏置对准确率的增益需人工样本验证 |
| F-11 | P2 | 首启必须联网下载 6.23 MiB 基础组件 | ⬜ | 待办：三步入引导、离线包导入、失败可重试 |

### 1.2 UI / 体验

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| U-01 | P1 | 原生标题与网页 h1/副标题重复 | ✅ 1.1.1 | 隐藏网页 `main > h1/.sub`，由原生顶栏统一显示 |
| U-02 | P1 | 模型/语言下拉为英文长名 | ✅ 1.2.0 | 38 个中文模型名映射；下拉与下载/加载状态中文 |
| U-03 | P1 | 主操作不聚焦、按钮换行、诊断按钮 36dp | ✅ 1.2.0 | 网格布局：录音按钮独占整行 56dp + 阴影；语言独占整行；两次要操作并排；菜单按钮 48dp |
| U-04 | P1 | 缺状态可视化（下载进度、录音时长、电平、失败重试） | 🟡 1.2.0 | 已加录音状态条（计时 + 电平）、结果字数、下载/加载中文状态卡；**剩余**：基础组件下载进度、ETA、暂停/取消按钮、内联重试 |
| U-05 | P1 | 无障碍不足（TalkBack、字体 200%、深色、横屏） | 🟡 1.2.0 | 已做深色模式（`values-night`）、48dp 触控、文本可选；**剩余**：TalkBack 全量走查、`contentDescription`、字体 200% 与平板/横屏回归 |
| U-06 | P2 | 视觉与原生/网页风格混搭，无品牌与关于入口 | 🟡 1.1.1/1.2.1 | 已加“菜单 → 功能与更新/开源许可/隐私政策”与状态行；**剩余**：设计 token 统一、动效、空状态插画、Material 3 迁移 |
| U-07 | P2 | 模型缓存弹窗仅纯文本文件列表 | 🟡 1.1.1 | 已显示中文条目名 + 大小 + 合计；**剩余**：按语言展示、单项删除、下载时间、容量上限 |

### 1.3 操作性 / 易用性 / 运维

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| O-01 | P1 | 首启失败仅显示技术错误、无重试 | ✅ 1.6.0 | 完成：v1.3.0 首启三步引导与中文错误提示；**v1.6.0** 新增原生“首次准备未完成/模型/组件准备失败”对话框（错误摘要 + 可操作建议 + 重试/网络设置/离线说明，15 秒去重），`retryPageLoad()` 重载页面，`openNetworkSettings()` 跳系统无线设置，`showOfflineGuideDialog()` 说明首次准备/下载与存储/离线使用/隐私；三步引导重写为“准备模型与下载 → 麦克风与权限 → 开始使用与隐私”，支持下一步/跳过/完成/查看功能清单 |
| O-02 | P1 | 下载无仅 Wi‑Fi/通知/暂停 | ✅ 1.6.0 | 完成：v1.3.0 已有仅 Wi‑Fi 开关、取消、进度面板、续传、限额与按项删除；**v1.6.0** 新增 `DownloadService`（`dataSync` 前台服务）通知栏进度与暂停/继续/取消下载动作、应用内下载项暂停/继续、下载期间切后台不暂停 WebView、首次下载请求通知权限；通知权限拒绝时下载继续 |
| O-03 | P1 | 自动模式可能先下默认语言包再切换 | ⬜ | 待办：录音前优先“检测→下载”或允许先选语言 |
| O-04 | P1 | 后台/锁屏/切应用行为不可预期 | ✅ 1.2.1 | 录音期间保持屏幕常亮；默认切后台停止并提示；可选前台服务继续录音（含通知停止按钮） |
| O-05 | P1 | 权限永久拒绝无引导 | ✅ 1.2.0 | 弹窗“重新授权/去设置/取消”+ 直达系统设置；抑制重复请求导致的权限框叠加 |
| O-06 | P1 | 容器缺文件选择器时无法导入 | ✅ 1.2.0 | `GET_CONTENT` 兜底 + 分享导入 + 明确提示 |
| O-07 | P2 | 诊断日志不可搜索/分享、主线程 I/O | 🟡 1.1.1 | 已异步读写、限频、隐私确认、关于入口；**剩余**：搜索/按标签筛选、`FileProvider` 系统分享、脱敏选项 |
| O-08 | P2 | 缓存无法按语言删除、无容量上限、清理与下载竞争 | ✅ 1.3.0 / 1.6.0 | 按项删除、容量上限（60/150/300/600/1200/不限）+ LRU 淘汰（必需组件与在途下载受保护）、清理与下载互斥；**v1.6.0 完成剩余项**：`serveModel()` 下载前用 `StatFs` 检查“文件大小 + 16 MiB”余量，不足返回 HTTP 507 与中文提示并写日志；页面读取服务端错误体 |
| O-09 | P2 | 无关于页/更新说明/许可入口 | ✅ 1.1.1 + 1.2.1 | “菜单 → 功能与更新（版本更新信息/功能清单/后台录音说明）”；许可/隐私/第三方通知齐全 |
| O-10 | P2 | 分发运维：密钥入库、无 CI、无渠道 | 🟡 1.1.1 | 已移出密钥/口令（环境变量注入）、`.gitignore`；**剩余**：CI 流水线、渠道包、发布清单 |

### 1.4 安全性

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| S-01 | P0 | 模型无内容校验、源未固定 | ✅ 1.1.1 | HTTPS + SHA-256 清单 + 固定 HF revision；校验失败不落盘；缓存复用前亦校验 |
| S-02 | P0 | 签名密钥与口令入库 | ✅ 1.1.1 | 密钥移出仓库（`TINYASR_KS_PATH`/`TINYASR_KS_PASS` 注入）；文档不再含口令；`.gitignore` 排除 |
| S-03 | P1 | WebView 未加固（无 CSP、外部请求、桥面过大） | ✅ 1.1.1 | CSP（meta + 响应头）、非本地主机请求 403 并记录、关闭 file URL 跨域/表单/定位/数据库、JS 桥 4 方法 + 受信页面校验、`EXTRA_IS_SENSITIVE` |
| S-04 | P1 | 日志含设备信息且可被页面无限刷 | ✅ 1.1.1/1.2.0 | 页面日志限频 20 行/秒；保存前隐私确认弹窗；显示时清理控制字符 |
| S-05 | P1 | 主线程同步 I/O | ✅ 1.1.1 | 单写线程 + 有界队列；查看/复制/保存移至 `ioExecutor`；崩溃栈同步落盘 |
| S-06 | P1 | 未探测 WebView 能力 | 🟡 1.1.1 | 已记录 WebView 提供方/版本/UA 与页面能力（isolated/mediaDevices/cores）；**剩余**：启动前特征探测并给出升级指引 |
| S-07 | P1 | 发布门禁缺失 | 🟡 1.4.3 | v1.4.3 新增 `tools/check_apk.py`（版本、精确权限集、provider、v2+v3、证书指纹、zipalign、无模型、资产/文档一致性）并接入 `ci.ps1`；**剩余**：托管 CI 中的 Lint/SAST 与签名/发布自动化 |
| S-08 | P1 | TTS 样例与日志公共目录 | ✅ 1.1.1 | 移除 Microsoft TTS 样例（E2E 运行时合成）；日志导出前提示 |
| S-09 | P2 | 剪贴板/截屏敏感 | 🟡 1.1.1 | 已标记 `EXTRA_IS_SENSITIVE`；**剩余**：可选 `FLAG_SECURE` 敏感模式 |
| S-10 | P2 | 网络校验/脏缓存 | 🟡 1.3.0 | 已做 `.part` 清理、原子改名、大小校验、429/5xx 指数退避与续传一致性校验；**剩余**：`NET_CAPABILITY_VALIDATED`/`NOT_SUSPENDED` 判定 |

### 1.5 版权、开源许可与合规

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| C-01 | P0 | 无应用内 GPL/源码获取入口与修改说明 | ✅ 1.1.1 | “菜单 → 开源许可与声明”（GPL-3.0 全文、修改说明）+ `CHANGES.md`（GPLv3 §5(a)）；关于页含上游 commit 与源码说明 |
| C-02 | P0 | 缺 Silero/Whisper/YODAS 第三方通知 | ✅ 1.1.1 | `THIRD_PARTY_NOTICES.md`（MIT 全文、CC BY 3.0 署名）打进 APK 并可查看 |
| C-03 | P0 | Microsoft TTS 样例音频入库 | ✅ 1.1.1 | 删除 `samples/`；E2E 运行时合成到临时目录或 `--en-wav/--zh-wav` |
| C-04 | P1 | 未声明非官方 | ✅ 1.1.1 | 副标题、关于页、README 均标注非官方、无隶属/背书；未使用 Telegram 标识 |
| C-05 | P1 | 新代码无 SPDX 版权头 | 🟡 1.1.1 | 已加 `CHANGES.md`/`NOTICE` 层面的许可说明与 README 许可章节；**剩余**：各 `.java`/`.py`/`.ps1` 首行加 `SPDX-License-Identifier` |
| C-06 | P1 | 无隐私政策/权限说明 | ✅ 1.1.1/1.2.1 | `PRIVACY.md` + 应用内可查；权限用途、网络接收方、日志范围均写明 |
| C-07 | P2 | 未随包提供对应源码/复现说明 | 🟡 1.1.1 | README 写明源码位置与构建步骤、固定上游 commit；**剩余**：发布时自动产出 `*-source.zip` |
| C-08 | P2 | 日志导出到公共 Downloads | 🟡 1.1.1 | 导出前隐私提示 + 清单说明；**剩余**：可切换为私有目录 + `FileProvider` 分享 |

### 1.6 工程质量、测试与构建

| ID | 级别 | 问题 | 状态 | 落地/剩余 |
|---|---|---|---|---|
| E-01 | P1 | 无自动化测试/CI | 🟡 1.3.0–1.6.2 | 已有 `tools/run-java-tests.ps1`：**166 项** JVM 断言（含 `DiagnosticPackTest` 23、`UiTextTest` 33）+ `check_manifest.py` + Playwright E2E（时间轴/自动滚动/`last-transcription`/`error`/上下文三路/清空；v1.6.2 诊断快照与引擎错误恢复后重转写）+ `test_web_patch.py`（中文 50 必需 + 10 禁止、英文 18 标记、i18n 497 条）+ `ci.ps1 -CheckRepro`；**剩余**：托管 CI、模拟器 smoke、英文页独立 E2E |
| E-02 | P1 | Web 补丁依赖英文文案逐条替换（现约 48 条） | 🟡 1.4.3–1.6.2 | `tools/test_web_patch.py`：确定性重生成并与仓库比对、中文页 **50 个必需 + 10 个禁止标记**、英文页 **18 个必需 + 无 CJK**、中英文各 6 个脚本块 `node --check`；`prepare_web_assets.py` 支持 `--src/--out` 并生成 `index_en.html`（`tools/web_i18n_en.json` 96 条替换）；另校验 497 条原生映射（489 条中文文案 + 8 条标点辅助）覆盖全部中文 Java 字面量/包裹/译文/占位符。**剩余**：把逐条替换收敛为注入钩子/结构化补丁，或上游 i18n 化 |
| E-03 | P1 | 构建仅 Windows + 手工 SDK，无 Lint | 🟡 1.4.3 | 脚本化构建与文档完整；v1.4.3 新增 `tools/ci.ps1`、`tools/check_apk.py` 与可复现打包；**剩余**：跨平台/Linux runner、Gradle/Lint 或 CI Lint 步骤 |
| E-04 | P1 | 崩溃恢复与错误边界 | ✅ 1.6.2 | `onRenderProcessGone` 重建、全局异常落盘、下载/导入异常可读提示、v1.6.2 引擎错误自动停录/释放麦克风/保留文字/重建 Worker+原生弹窗+诊断包；**剩余**：状态对账（后台/跨进程崩溃）、遥测指标 |
| E-05 | P2 | 日志非结构化、无耗时指标 | ⬜ | 待办：JSON lines + 阶段计时（下载速度、模型加载、首字延迟） |
| E-06 | P2 | E2E 脚本仅 Windows 且依赖本地模型目录 | 🟡 | 已改为运行时合成音频 + 参数化路径；**剩余**：跨平台（Playwright 自带 Chromium）、模型 fixture |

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

---

## 4. 验收指标（含已验证项）

| 维度 | 指标 | 状态 |
|---|---|---|
| 安装升级 | 覆盖安装保留缓存与设置（同证书 v1.1.0→v1.2.1） | ✅ 已验证 |
| 权限 | 首次允许/拒绝/永久拒绝三条路径均有引导；重复请求被抑制 | ✅ 已验证（永久拒绝分支） |
| 录音 | WebView 路径、原生回退路径、静音降级、后台两模式、焦点/耳机中断 | ✅ 模拟器已验证（真机待测） |
| 模型 | 固定源 + SHA-256 校验 + 旧缓存校验 + 并发单飞 + 清理互斥 + 续传/取消/限额/仅 Wi‑Fi | ✅ 已验证；系统通知栏进度待做 |
| 无障碍 | 触控 ≥48dp、深色可读、TalkBack 主流程、字体 200% | 🟡 48dp/深色已验，其余待做 |
| 安全 | 无模型泄漏、CSP 生效、桥方法受信校验、剪贴板敏感标记、密钥不入库 | ✅ 已验证 |
| 合规 | 包内 6 份许可/隐私/更新文档 + 应用内可查 + 无第三方 TTS 样例 | ✅ 已验证 |
| 录音文件 | 保存为 WAV（可校验）、库列表、重命名、分享（WAV/.txt）、导出、删除、自动保存、保留条数裁剪、重启持久化、内置播放；v1.5.0：schema 2 转写版本（最多 10 个）、重新转写已保存 WAV、切换当前版本、删除旧版本 | ✅ 模拟器已验证（静音采集；重新转写用预置真实 TTS WAV 验证 97 字/3 句作为新版本；旧 schema 1 → 2 迁移、切换、重命名保留、删除旧版、静音失败保护；真实麦克风链路与真机出声待验证） |
| 转写时间轴 / 字幕 | 句级起止时间显示、点击回放与高亮并自动滚动、“识别中”行、复制带时间轴文本、SRT/VTT 导出与文本分享、录音库字幕、底部“时间轴”入口；v1.5.0：全部片段字幕 ZIP、合并 SRT、`.srt/.vtt` 文件分享 | ✅ 主机 E2E + 设备（v1.5.0 真实 TTS 文件转写：ZIP 935 B/1 片段/3 句、合并 SRT 197 B/3 条、SRT 文件分享 197 B 并拉起系统选择器；多片段偏移由 JVM 9 项断言覆盖）；真实麦克风录音整链路待真机 |
| 识别上下文 / 热词偏置 | 关键词/人名/术语、补充说明、相关文本与偏置强度 0.5–3.0（默认 1.5）；仅本机 SharedPreferences 保存并只传给本机 WASM；start/replay/file 三路径调用 set_context；菜单“已设置”标识、清空、非法强度拒绝；日志仅记字符数/强度 | 🟡 功能与调用已验（E2E：真实 WASM 的 file/start/replay 调用与清空默认；模拟器：对话框、非法强度拒绝、保存/清空、重启与覆盖安装持久化、真实 TTS 文件转写 `kind=file` 日志）；**准确率增益未量化**，真实麦克风 start/replay 与人工专名样本待真机 |
| 下载通知与首启（v1.6.0） | dataSync 前台服务通知（进度、暂停/继续/取消下载、自动结束）；应用内下载暂停/继续；下载前剩余空间预检（文件大小 + 16 MiB，不足 HTTP 507）；首启失败页（重试/网络设置/离线说明）；三步引导；页面可读下载错误 | ✅ 模拟器已验证：通知显示与通知/服务自动清理、通知暂停/继续动作（以 `am startservice` 触发通知所用的同一 service action）、应用内真实下载暂停/继续并完成校验、断网清数据后的首启失败页/离线说明/三步引导、恢复网络后“重试”成功下载基础组件；**未验证**：实际点按通知栏按钮、通知“取消下载”、`POST_NOTIFICATIONS` 拒绝/重新授权、后台/锁屏下载、真实磁盘不足、网络设置按钮、引导“跳过/查看功能清单”、真机 47 项（D-D1～D-D8） |
| 界面语言（v1.6.1） | 系统语言自动检测（zh*→简体中文，其他→English）；菜单手动切换（跟随系统/简体中文/English）并确认重载；原生 474 条文案与英文 Web 页面同步；中文页面字节未变 | ✅ 模拟器已验证：en-US 自动 English（首次引导、主界面、失败页/重试）、zh-CN 自动中文、菜单切换 English↔简体中文与“跟随系统”、英文界面真实 TTS 文件转写 239 字/4 句、主要英文对话框无未翻译中文；**未验证**实体机系统语言/区域切换、各 ROM 行为、英文完整文档（仍为中文）、英文页完整自动 E2E、录音/重新转写/下载中阻止切换的全部路径；真机 52 项（含 D-I1～D-I5） |
| 长录音修复与诊断（v1.6.2） | 上游 issue #72 overdue 上限重编 WASM；Worker error/onerror 自动停录、释放麦克风、结束“识别中”、保留文字与回放、重建 Worker；出错弹窗与“下载诊断”生成 ZIP（report.txt/page-diagnostic.json/tinyasr.log） | ✅ 模拟器/主机验证：重建 WASM 真实转写（英文 97 字、中文 38 字）、模拟引擎错误恢复并再次转写成功、中英文菜单/对话框/确认框、MediaStore ZIP 内容与日志、错误弹窗一键下载；**待真机**：真实长中文录音稳定性、真实 AudioRecord 释放与自动保存、Android 8–9 回退（D-E1～D-E5） |
| 工程 | 单测/CI/可复现构建 | ✅ **166 项** JVM 断言（含 `DiagnosticPackTest` 23、`UiTextTest` 33）+ 清单检查 + Chrome E2E（v1.6.2 增加诊断快照与错误恢复后重转写）+ 补丁/i18n 契约（中文 50 必需 + 10 禁止、英文 18 标记、497 条原生映射（489 中文文案 + 8 标点辅助））+ APK 校验（7 权限、18 类、中英文页面）+ `ci.ps1`；同机同工具链两次构建最终 APK 字节一致 |
| 真实设备 | 真实麦克风、真实语音自动保存（含 segments）、重新转写真实录音、MediaPlayer 出声/路由、第三方分享接收、Android 8–9、鸿蒙/卓易通、识别上下文真实录音/准确率；v1.6.0：通知权限/后台下载/真实存储不足等；v1.6.1：系统语言/区域切换、手动切换阻止路径、英文界面完整流程与长文本/小屏布局；v1.6.2：长中文录音稳定性、真实引擎出错后麦克风释放/自动保存、Android 8–9 诊断包回退、真机英文弹窗 | ❌ 未执行：当前无实体设备；**57 项**清单见 `DEVICE-VALIDATION.md` |

---

## 5. 立即行动清单（更新版）

1. **系统级下载体验**（通知栏进度/暂停/空间前置检查）——**v1.6.0 已完成**（`DownloadService` 通知进度与暂停/继续/取消全部、应用内暂停/继续、下载前空间预检 +16 MiB；模拟器验证，真机权限拒绝/后台/锁屏等仍待测）。
2. **首启失败页 + 离线提示 + 自动检测优化**——v1.6.0 已完成原生失败页（重试/网络设置/离线说明）与三步引导；剩余 O-03 自动检测优先（需页面状态机）与分屏向导。
3. **CI 后续**（本地 `tools/ci.ps1` 已完成 166 项 JVM 单测 + E2E + 补丁/i18n 契约 + APK 校验；v1.6.1 新增界面语言自动化检查；剩余托管流水线、模拟器 smoke 脚本化与英文页完整 E2E）。
4. **`prepare_web_assets.py` 契约测试**——保护升级上游时的补丁完整性（v1.4.0 又新增 6 个注入钩子）。
5. **无障碍与字体缩放走查**。
6. **页面级多轮转写历史（默认关）**（热词/上下文偏置已在 v1.5.1 完成：菜单设置、三路径 WASM set_context、39 项契约与 E2E 断言；v1.5.0 完成转写版本/重新转写/批量字幕/字幕文件分享；更早版本完成 WAV 保存、录音库、时间轴与内置播放；v1.6.0 完成下载通知/暂停/空间预检与首启失败页/三步引导，契约增至 40 项）。
7. **源码包自动产出 + SPDX 头**（构建可复现已在 v1.4.3 完成：固定 `classes.dex` 时间戳 + `-CheckRepro`；跨机器/工具链待验证）。
8. 真机矩阵（鸿蒙/卓易通重点）验证后台录音与麦克风，并完成 v1.6.0/v1.6.1/v1.6.2 新增项（长录音、引擎恢复、诊断包）真机验证（共 57 项清单）。

---

## 6. 关键代码位置索引（v1.6.2）

| 主题 | 位置 |
|---|---|
| 版本读取 | `MainActivity.java` `getAppVersionName()`（读 `PackageManager`）；`build-apk.ps1` 默认 1.6.2 / 15 |
| 后台录音策略 | `MainActivity.java` `handleLeavingForeground()`、`stopActiveRecording()`、`showRecordingSettingsDialog()`；`BackgroundRecordingService.java`；v1.6.0 下载进行中（`assetServer.hasActiveDownloads()`）跳过暂停 WebView / 页面前台化由 `DownloadService` 保持 |
| 音频焦点/耳机 | `MainActivity.java` `requestAudioFocus()`、`abandonAudioFocus()`、`noisyReceiver` |
| 菜单/功能与更新 | `MainActivity.java` `showMenuDialog()`、`showFeatureAndUpdateDialog()`、`showFeatureListDialog()`、`showBackgroundBehaviorDocDialog()`、`showChangelogDialog()`、`showLicenseChooser()`、`showTextAssetDialog()` |
| 分享导入 | `MainActivity.java` `handleShareIntent()`、`importSharedUri()`、`copyUriToCache()`、`maybeImportShared()`；`WebAssetServer.java` `/shared/import` 分支 |
| 模型下载与校验 | `WebAssetServer.java` `MODEL_SOURCES`、`loadManifest()`、`serveModel()`、`verifyCached()`、`startStreamingResponse()`、`clearCache()`；v1.6.0：`serveModel()` 的 `StatFs` 空间预检（`SPACE_MARGIN_BYTES = 16 MiB`，不足 HTTP 507）、`DownloadService.ensureRunning()`、中文错误文案 |
| 日志与诊断包 | `DiagLog.java`（队列/限频/导出/sanitize；v1.6.2 `buildDiagnosticReport`/`exportDiagnostics`）、`DiagnosticPack.java`（确定性 ZIP）、`MainActivity.exportDiagnosticsAsync`/`runDiagnosticExport`/`showEngineErrorDialog`/`diagnosticAppState`；`NativeBridge.onEngineError` |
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
| 界面语言测试（v1.6.1） | `tools/java-tests/UiTextTest.java`（33 项断言）、`tools/java-tests/com/tinyasr/mobile/UiTextBridge.java`；`tools/test_web_patch.py` `check_i18n()`（497 条映射覆盖 489 条中文文案/未包裹/译文/占位符） |
| 长录音修复与引擎恢复（v1.6.2） | `tools/patches/tinyasr-session-overdue.patch`（`tinyasr/src/session.rs` 的 `overdue` 条件）；重编 `app/src/main/assets/web/tinyasr*.wasm`；`tools/prepare_web_assets.py` 中 `__tinyasrEngineError`/`__tinyasrRecoverEngine`/`__tinyasrOnWorker`/`engineWorker` 包装/诊断快照；`MainActivity.NativeBridge.onEngineError` |
| 清单生成 | `tools/build_model_manifest.py` → `app/src/main/assets/model-manifest.json` |
| 构建 | `build-apk.ps1`（同步文档 → aapt2 → javac → d8 → zipalign → apksigner；密钥走环境变量） |
| 测试 | `tools/e2e_web_test.py`；`TEST-REPORT.md`（逐版本验证记录） |
| 下载管理 UI | `MainActivity.java` `showDownloadManagerDialog()`、`populateDownloadManager()`（v1.6.0 活动项“暂停/继续”+“取消”）、`showQuotaChooser()`、`confirmDeleteCached()`、`ensureNotificationPermission()`（首次“正在下载”且 API 33+ 未授权时请求 `POST_NOTIFICATIONS`） |
| 下载状态/续传/淘汰 | `WebAssetServer.java` `DlState`（含 v1.6.0 `PAUSED`）、`downloadStates()`、`cancelDownload()`、`deleteCached()`、`enforceQuota()`、`promoteExistingPart()`；v1.6.0：`DownloadHandle.paused/pauseLock`、`setPaused()`、`pauseDownload()`、`resumeDownload()`、`isPaused()`、`hasActiveDownloads()`、`getCurrent()`；`ResumePlanner.java`；`QuotaPlanner.java` |
| 下载通知（v1.6.0） | `DownloadService.java`（`ensureRunning()`、`onStartCommand()`、`buildNotification()`、`downloadSnapshot()`、`ACTION_PAUSE_ALL/RESUME_ALL/CANCEL_ALL`、`CHANNEL_ID = tinyasr_downloads`、通知 ID 43）；`AndroidManifest.xml`（`FOREGROUND_SERVICE_DATA_SYNC`、`<service android:name=".DownloadService" android:foregroundServiceType="dataSync" android:exported="false" />`）；`tools/check_apk.py`（7 权限、`DownloadService` 必需类） |
| 设置 | `AppSettings.java`（后台策略/仅 Wi‑Fi/缓存上限/首启标记/自动保存录音/保留条数） |
| 首启引导 | `MainActivity.java` `maybeShowOnboarding()` → `showOnboardingStep(step)`（v1.6.0 三步：准备模型与下载/存储 → 麦克风与权限 → 开始使用与隐私；下一步/跳过/完成/查看功能清单，均写入 `onboardingDone`） |
| 首启失败页（v1.6.0） | `MainActivity.java` `NativeBridge.log`（检测 `page-status` 的“启动失败”与 `page-download/page-status` 的“模型下载失败”）、`maybeShowPreparationFailure()`（15 秒去重、错误摘要 + 建议）、`retryPageLoad()`、`openNetworkSettings()`、`showOfflineGuideDialog()`；`prepFailureDialog` 字段 |
| 自动化测试 | `tools/run-java-tests.ps1`（166 项断言，含 `DiagnosticPackTest` 23、`UiTextTest` 33）、`tools/java-tests/*`、`tools/check_manifest.py`、`tools/check_apk.py`、`tools/test_web_patch.py`（中文 50+10、英文 18+无 CJK、i18n 497 条映射/489 条中文覆盖/包裹/占位符）、`tools/e2e_web_test.py`（时间轴/自动滚动/`last-transcription`/error/上下文三路径/诊断快照/错误恢复后重转写） |
| 发布门禁 / 可复现（v1.4.3–v1.6.2） | `tools/ci.ps1`（`-CheckRepro`）、`tools/test_web_patch.py`（中文 50 必需 + 10 禁止；英文 18 必需 + 无 CJK；i18n 497）、`tools/check_apk.py`（7 权限、18 类含 `DiagnosticPack`）、`tools/package_apk.py`（固定 `classes.dex` 时间戳）、`tools/prepare_web_assets.py --src/--out`（生成中英文页面与复制重编 WASM） |

---

## 7. 结论

v1.1.1 解决了安全与合规底线，v1.2.0 完成主要体验缺口，v1.2.1 补齐**后台录音可选行为**与**应用内功能/版本信息查询**，v1.3.0 完成**下载可控性**、**首启引导**与 **40 项离线断言**，v1.4.0 补齐**录音文件管理**并把断言扩到 **70 项**，v1.4.1 把转写结果升级为**句级时间轴**并补齐字幕导出（**101 项**），v1.4.2 完成**内置播放器**、字幕文本分享与当前句自动滚动，v1.4.3 补齐**发布工程**（`ci.ps1`、Web 补丁契约、APK 校验、可复现构建、真机验证清单）。**v1.5.0 完成语音记录工作台**：录音 schema 2 转写版本（每条最多 10 个）、重新转写已保存 WAV、版本切换/删除旧版、全部片段字幕 ZIP、合并 SRT、字幕 `.srt/.vtt` 文件分享。**v1.5.1 完成识别上下文（热词/术语偏置）**：关键词/说明/相关文本与强度 0.5–3.0，仅本机保存与使用；页面与 Worker 在 start/replay/file 三路径调用 `tinyasr_session_set_context` / `tinyasr_file_set_context`；补丁契约 39 项，E2E 用真实 WASM 验证三路径与清空，最终 APK 866,734 字节 / `c9a93c7cf5171674bc6cbde765962a577b70b362c6a776401e76b29cabc2dc6f`。**v1.6.0 完成下载与首启体验**：`DownloadService`（`dataSync` 前台服务）通知栏进度与暂停/继续/取消下载动作，应用内暂停/继续，下载前 `StatFs` 空间预检（文件大小 + 16 MiB，不足 HTTP 507），首启原生失败页（重试/网络设置/离线说明），三步引导（准备模型与下载 → 麦克风与权限 → 开始使用与隐私），以及页面读取服务端错误体与提示分类；补丁契约增至 40 项，E2E 与 110 项 JVM 断言通过，最终 APK **874,926 字节 / `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480`**。当前 52 条审计项中 **28 条已完成、21 条部分完成、3 条待办**；O-01、O-02、O-08 与 N-06 已关闭。F-10 仅剩**页面级多轮转写历史（默认关）**与偏置准确率的人工样本验证，N-01 与 N-07 已解决。剩余工作集中在**页面级多轮历史、O-03 自动检测优先、无障碍与诊断（v1.6.2）、英文完整文档/英文页自动 E2E、托管 CI/跨机复现**，以及**实体真机验证（52 项待执行，含 v1.6.0 的 8 项 D-D1～D-D8 与 v1.6.1 的 5 项 D-I1～D-I5）**；热词偏置的实际准确率增益仍需按 `DEVICE-VALIDATION.md` D-C3 用专名样本人工对比。 **v1.6.1 完成界面多语言自动检测**：系统语言 zh*→简体中文、其他→English，菜单可手动切换“跟随系统 / 简体中文 / English”；原生 474 条文案与英文页面 `index_en.html` 同步切换，新增 `UiTextTest` 33 项（JVM 合计 143），修复首次下载空间预检目录未创建问题；最终 APK **924,148 字节 / `4557090c5543f0bc1db6308c012789e31cf2ac47111e730e42427e5b1ce99dc2`**（33 条目）。真机清单 52 项（含 v1.6.1 D-I1～D-I5）仍待执行。

---

## 8. 新增发现（v1.2.x 实施中暴露）

| ID | 级别 | 问题 | 状态 | 建议 |
|---|---|---|---|---|
| N-01 | P2 | **构建产物不可复现**：同一源码两次构建 SHA-256 不同（zip 条目时间戳），导致文档记录的校验和必须随每次重建更新 | ✅ 1.4.3 | 原因：`package_apk.py` 写入 `classes.dex` 时带入当前 mtime；改为固定 1980-01-01 时间戳的 `ZipInfo`。RSA/SHA-384 签名确定性 → `ci.ps1 -CheckRepro` 两次构建 5 个阶段与最终 APK 全部一致。**边界**：同机同工具链验证；ECDSA/DSA 或跨工具版本需重新验证 |
| N-02 | P1 | **继续录音模式在定制系统（鸿蒙/卓易通）可能受限**：后台麦克风或前台服务可能被拦截 | 🟡 已提示 + 记日志 | 真机矩阵验证；失败时回退“停止录音”并提示；必要时引导加入电池优化白名单 |
| N-03 | P2 | **功能清单/CHANGELOG 为随包内置文本**，无在线检查更新 | 🟡 | 增加可配置发布清单 URL + 版本比较，默认关闭并尊重网络策略 |
| N-04 | P2 | **前台服务依赖通知权限**：用户拒绝通知后仍录音但无停止按钮 | 🟡 已提示 | 设置页显示当前通知状态，提供“去开启通知”入口 |
| N-05 | P1 | **镜像限流（HTTP 429）**：短时间内反复下载会被 hf-mirror 限流，且回退源 `huggingface.co` 在部分网络（如模拟器 IPv6）不可达 | ✅ 1.3.0 | 每源最多 3 次指数退避重试（1.5/3 s），再切换下一源；失败给出可读错误与日志。**剩余**：可配置额外镜像 |
| N-06 | P2 | **下载进度无系统通知**：进度仅在应用内弹窗，切到后台看不到 | ✅ 1.6.0 | 已完成：`DownloadService`（`dataSync` 前台服务）通知栏进度（单文件 MiB/百分比或多文件聚合）、暂停/继续/取消下载动作、点击通知回应用；下载期间保持 WebView；通知权限拒绝时应用内下载继续；完成后通知/服务自动结束。**边界**：通知动作聚合全部活动任务；实际通知栏点按与权限拒绝/后台下载待真机（D-D1～D-D6） |
| N-07 | P2 | **录音文件仍只有单次转写快照**：无多轮转写历史、不能对已保存 WAV 重新转写；重命名只改显示名，磁盘文件名不变；多片段时 SRT/VTT 仅导出当前片段 | ✅ 1.5.0 | 已完成：`.json` schema 2 转写修订（每条最多 10 个，正文 ≤200,000 字符、时间轴 ≤4,000 条）、对已保存 WAV 重新转写（旧版本/音频保留、失败无副作用）、版本切换/删除旧版、全部片段字幕 ZIP 与按顺序合并 SRT、字幕 `.srt/.vtt` 文件分享（v1.5.0）；重命名只改显示名（保留磁盘 `rec-*.wav` 名，重命名不丢版本）；单文件 SRT/VTT 仍只导出当前片段（另有 ZIP/合并）。**剩余（转入 F-10）**：页面级多轮历史、热词偏置 → v1.5.1 |


---

## 9. 后续优化计划分析（v1.4.2 之后）

> 本节是对 v1.4.2 之后路线的分析，不计入 §1 的 52 条审计项。基线：v1.4.2（versionCode 9，846,254 字节；14 个 Java 类 5,644 行，其中 `MainActivity.java` 2,896 行；页面生成脚本 827 行，产物 `assets/web/index.html` 89,092 字节）；测试 101 项 JVM 断言 + Chrome E2E（时间轴/点击回放/自动滚动）+ 模拟器设备验证。已核对 `tinyasr.wasm` 的 45 个导出：包含 `tinyasr_session_set_context` 与 `tinyasr_file_set_context`，说明“热词/上下文偏置”无需重编引擎即可接入。

### 9.1 现状判断

- **已完成**：安全/合规底线、后台录音策略、下载可控性（续传/取消/限额/仅 Wi‑Fi/按项删除/429 退避）、首启三步引导、录音保存为 WAV、录音库（内置播放/时间轴/字幕/分享/导出/删除/裁剪）、句级时间轴与字幕（SRT/VTT 导出与文本分享、当前句自动滚动）、主界面底部“时间轴”入口。
- **最高风险：验证缺口**。全部设备测试在 Android 15 ATD `-no-audio` 静音模拟器上完成；真实麦克风采集、真实语音的“转写→自动保存 segments”、MediaPlayer 实际出声与蓝牙/耳机路由、第三方应用接收分享、Android 8–9 导出回退均未在实体机确认；鸿蒙/卓易通仅停留在早期模拟器复现。
- **最大功能缺口**：录音只有单一转写快照，没有多轮历史/版本，不能对已保存 WAV 重新转写；热词/上下文偏置未接入；多片段字幕只能逐片段导出；字幕只能纯文本分享。
- **台账剩余**：P1 为系统级下载体验（O-02/N-06/O-08）、首启失败页（O-01/F-11/O-03）、自动化测试进 CI（E-01/E-03/S-07/E-06）、Web 补丁契约（E-02）；P2 为多轮历史/热词/重新转写/批量字幕（F-10/N-07）、无障碍（U-05/U-06）、诊断搜索分享（O-07/U-07）、构建可复现与源码包（N-01/C-05/C-07）。

### 9.2 候选优化项评估

| 候选 | 用户价值 | 工作量 | 风险 / 依赖 | 建议 |
|---|---|---|---|---|
| 真实设备验证与兼容性修复 | 高（发布质量） | S（1–2 天，含设备） | 需真机（原生 Android 与鸿蒙/卓易通）；可能暴露需修复的问题 | **P0，立即**（v1.4.3 前置） |
| 发布工程：CI、APK 校验脚本、Web 补丁契约、可复现构建 | 中（研发效率/可发布性） | S–M（1–2 天） | E2E 需 Chrome + 约 37 MB 模型运行子集；先 Windows runner | P1 → v1.4.3 |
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
| **v1.6.3（建议）** | 无障碍与诊断增强 | TalkBack、contentDescription、字体 200%、小屏/平板布局；日志搜索/标签筛选/分享；诊断导出结构化（JSON lines）；通知权限状态入口；英文完整文档与英文页自动 E2E | 主流程 TalkBack 无阻断；200% 字体无截断；日志可按标签筛选/分享 |
| **v2.0（评估）** | 原生引擎 | 仅在“WebView 兼容性/性能/离线音频”成为主要阻塞且有指标证明时启动；先做技术 spike 评估体积、耗时、内存与模型复用 | 技术可行性与收益量化通过，另立计划 |

> **执行进度（v1.6.2，2026-12-29）**：v1.4.3 本地发布工程、v1.5.0 语音记录工作台、v1.5.1 识别上下文、v1.6.0 下载与首启体验、v1.6.1 界面多语言自动检测、**v1.6.2 长录音 WASM 修复与诊断包**均已交付。v1.6.2 应用上游 issue #72 的 `overdue` 上限重编单线程 WASM，新增页面引擎错误恢复（停录/释放/保留/重建）、原生错误弹窗与“下载诊断”ZIP（`DiagnosticPack` + `DiagnosticPackTest` 23 项，JVM 合计 166），最终 APK **961,012 字节 / `bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861`**（33 条目）。真机清单 57 项（含 v1.6.2 D-E1～D-E5）仍待执行；上轮 1.6.1 的 143 项/52 项记录保留在测试报告。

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
- **验证与边界**：`UiTextTest` 33 项断言（JVM 共 143）、页面契约新增英文页 14 标记/无 CJK/确定性、482 条映射（474 条中文文案 + 8 条标点辅助）覆盖/包裹/占位符检查；模拟器 en-US→English（含英文引导、主界面、失败页重试、TTS 文件转写 239 字/4 句）、zh-CN→中文、手动切换并返回跟随系统；英文主要对话框无未翻译中文；空间预检 `mkdirs()` 修复。English 模式下完整隐私政策/更新日志/修改说明正文仍为中文；真实设备项见 `DEVICE-VALIDATION.md` D-I1～D-I5。


**H. 长录音修复与诊断包（v1.6.2，已落地）**

- **引擎**：`tinyasr/src/session.rs` 的 `Session::frame()` 增加 `overdue = pos - open0 >= CAP && pos - full_at >= CAP / 4`，未提交区达到 20 秒且新增音频 5 秒时强制重解码，避免慢设备 `gap` 增长导致未提交区/内存无界增长（上游 issue #72）；补丁 `tools/patches/tinyasr-session-overdue.patch`，重编 `tinyasr.wasm`（888,359 字节 / `695bb665…`）与 `tinyasr-relaxed.wasm`（884,445 字节 / `bda9254d…`），模型与 API 未变。
- **页面恢复**：Worker `error` 消息与 `onerror` 进入同一处理；有录音时 `closeMic`/停计时/结束“识别中”/合并未提交文字/保留 WAV 回放与保存/调用原生错误弹窗/触发自动保存，随后终止旧 Worker 并在当前页面重建（清模型表，按需重载）；恢复后提示并恢复按钮。文件模式保留 error 状态与已有文字。测试钩子 `__tinyasrSimulateEngineError` 仅用于 E2E/调试构建。
- **诊断快照与下载**：页面 `__tinyasrDiagnosticSnapshot()` 只输出状态/计数/错误（无正文/音频）；`DiagnosticPack.buildZip()` 输出确定性 `report.txt`/`page-diagnostic.json`/`tinyasr.log`；`DiagLog.exportDiagnostics()` 写 MediaStore `下载/TinyASR/tinyasr-diagnostics-*.zip`（旧系统/失败回退）。诊断日志对话框“下载诊断/Download”与引擎错误弹窗“下载诊断包/Download bundle”均触发；英文文案与中文同步。
- **测试**：`DiagnosticPackTest` 23 项（JVM 共 166）；`test_web_patch.py` 增加恢复/诊断钩子与禁止旧错误格式；E2E 增加诊断快照、模拟引擎错误恢复与恢复后真实转写；模拟器验证中英文菜单/对话框、ZIP 内容与调试构建错误弹窗一键下载。真机 57 项待执行（D-E1～D-E5）。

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
| 真实设备 | 静音模拟器掩盖麦克风、音频路由、分享接收、Android 8–9 问题；v1.6.0 通知权限/后台下载/真实存储不足；v1.6.1 系统语言/区域、各 ROM 行为与英文界面全流程无法由 ATD 覆盖；鸿蒙/卓易通无设备 | `DEVICE-VALIDATION.md` 真机清单 v1.6.2（57 项，含 D-D1～D-D8、D-I1～D-I5、D-E1～D-E5）；在 TEST-REPORT 记录设备/系统/WebView/语言；关键路径至少 1 台真机 + 若可借到鸿蒙/卓易通则补测 |
| 数据兼容 | `.json` v2 迁移/旧版 APK 读取；修订膨胀 | 保持顶层镜像字段；schema 校验与回退；修订上限 + 体积上限；专项单测与“v1.4.2 安装包读取新文件”验证 |
| 页面补丁 | 上游页面/Worker 文案与结构脆弱（E-02）；热词需改 Worker | 补丁契约测试；集中注入；每次升级上游先跑契约测试与 E2E；Worker 补丁保留无上下文回退路径 |
| 权限与隐私 | 下载通知前台服务/权限；热词、修订、字幕分享与界面语言偏好带来新的数据说明 | 每个新权限/偏好同步 Manifest/README/PRIVACY（v1.6.0 新增 `FOREGROUND_SERVICE_DATA_SYNC`；v1.6.1 新增本机 `ui_language` 偏好并同步 PRIVACY，无新增权限）；`check_apk.py` 精确校验 7 权限；下载通知拒绝时无通知但应用内继续；热词/界面语言仅本地；导出/分享仅用户触发 |
| 维护性 | `MainActivity` 已 3,728 行、`WebAssetServer` 1,072 行、`DiagLog` 443 行、`UiText` 映射 497 条（489 中文 + 8 标点），继续堆功能易回归；引擎恢复/诊断包已有 E2E 与 JVM 覆盖，但真机与英文页独立 E2E 仍缺 | 新增界面中文文案必须同步 `ui_i18n_en.json` 并重新生成 `UiText.java`（契约测试会拦截遗漏）；优先拆 Player/字幕/下载通知动作；新增纯逻辑配 JVM 测试；模拟器 smoke 脚本化（E-01） |
| 测试时间 | 模拟器冷启动与真机占用时间 | 把 smoke 脚本化（安装→启动→分享导入 TTS→时间轴→导出→播放器），CI 在有加速的 runner 上跑模拟器 |

**每版本统一验收门禁**：`JAVA_TESTS_OK`（含新增断言）；`E2E_OK`；`build-apk.ps1` 成功且 `apksigner` v2+v3、`zipalign` 通过；33 条目无模型文件、权限清单与预期一致；包内 CHANGELOG/页面/许可与源同步；`TEST-REPORT.md` 新增对应摘要（测试/静态/设备/限制）；未验证的真实设备项明确列出，不默认已通过。

### 9.7 推荐结论

- **如果只做一件事**：做**真机验证 + 兼容性修复**（成本最低、信息量最大；`DEVICE-VALIDATION.md` 现有 **57 项**，含 v1.6.0 D-D1～D-D8、v1.6.1 D-I1～D-I5 与 v1.6.2 D-E1～D-E5：通知权限/实际点按/后台下载/真实存储不足、系统语言与区域、英文界面完整流程、真实长中文录音稳定性、引擎出错后的麦克风释放与诊断包回退）。
- **v1.6.2 已交付**：上游 issue #72 `overdue` 上限重编单线程 WASM（长中文录音未提交区不再无界增长）；引擎出错自动停录、释放麦克风、保留已识别文字并重建 Worker；原生错误弹窗与“下载诊断”ZIP（`report.txt`/`page-diagnostic.json`/`tinyasr.log`，仅状态/计数/错误，不含正文与音频）；`DiagnosticPackTest` 23 项使 JVM 合计 166；最终 APK 961,012 字节 / `bfef8bca1e60a5dcd89d08a4638b1e1f53a32cb14fe646cb3512f4c3e2eb7861`，`ci.ps1 -CheckRepro`、E2E 与 APK 校验均通过；模拟器已验证中英文诊断包下载、错误恢复后再次转写与调试构建一键下载。
- **下一步**：先完成 57 项真机清单（优先 D-E1 长中文录音、D-E2/D-E5 真实引擎错误的麦克风释放与自动保存）；再推进 **v1.6.3 无障碍与诊断增强**（TalkBack、200% 字体、日志搜索/筛选/分享、通知权限状态入口），并补英文完整文档与英文页自动 E2E，单独评估 O-03 自动检测优先与分屏向导；热词偏置实际增益仍需 D-C3 人工样本对比。
- **v2.0 原生引擎** 暂缓，不建议在 v1.6 周期启动；界面多语言与下载/首启体验不改变“音频不上传”的架构。

