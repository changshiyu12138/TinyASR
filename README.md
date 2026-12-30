# TinyASR 安卓版

**把 [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) 的开源语音识别引擎装进 Android：离线语音转写、自动语种检测、模型按需下载、界面语言自动检测（简体中文 / English），长录音更稳（v1.6.6 修复连续语音只出草稿不提交），支持诊断日志搜索/筛选、下载与分享诊断包（可选脱敏），自动检测优先，并提供结构化阶段日志、完整英文文档，可复现源码包与发布清单（v1.6.7），以及更可靠的诊断日志保存与检索（v1.6.8）。**

![version](https://img.shields.io/badge/version-1.6.8-2f6feb)
![platform](https://img.shields.io/badge/Android-8.0%2B-3ddc84)
![license](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)
![apk](https://img.shields.io/badge/APK-0.98%20MiB-informational)

> **非官方项目**：本应用是社区对 TinyASR 官方 WebAssembly 引擎与网页演示的原生 Android 封装，与 Telegram、dkaraush 及上游作者无隶属或背书关系；未使用 Telegram 名称或 Logo。应用及分发的 TinyASR 引擎、模型适用 **GPL-3.0-or-later**。

## 操作截屏

| 主界面 | 文件转写与时间轴 | 下载与缓存（下载中） |
|:---:|:---:|:---:|
| <img src="docs/screenshots/01-home.png" width="250" alt="主界面：选择语言、开始录音或导入音视频"> | <img src="docs/screenshots/02-transcription.png" width="250" alt="真实文件转写结果：自动检测语种、时间轴与句级回放"> | <img src="docs/screenshots/03-download-active.png" width="250" alt="下载与缓存：下载中，可暂停或取消"> |
| 选择语言、开始录音或导入音视频 | 自动检测语种，逐句显示时间并支持点击回放 | 实时进度与来源；可暂停或取消 |
| **下载与缓存（已暂停）** | **首次使用引导（1/3）** | **首次准备失败页** |
| <img src="docs/screenshots/04-download-paused.png" width="250" alt="下载与缓存：已暂停，可继续或取消"> | <img src="docs/screenshots/05-onboarding.png" width="250" alt="首次使用引导第一步：准备模型与下载设置"> | <img src="docs/screenshots/06-failure.png" width="250" alt="首次准备未完成：错误摘要、重试、网络设置与离线说明"> |
| 暂停后保留已下载进度；可继续或取消 | 三步了解模型下载、权限与隐私 | 断网或失败时给出原因与可操作建议 |

> 简体中文截图采集自 v1.6.0（v1.6.1 的中文界面与页面保持不变）；English 截图采集自 v1.6.1（v1.6.4 将英文自动检测选项缩短为 “Auto-detect language”，其余界面一致）；诊断日志截图 12/13 采集自 v1.6.3 最终 APK（v1.6.4/v1.6.5 未改诊断对话框竖屏外观；v1.6.5 的脱敏选项位于下载/分享确认框；v1.6.6 仅替换 WASM、v1.6.7 仅调整许可头与发布制品，界面不变；v1.6.8 在诊断日志计数行新增“刷新”按钮并更新搜索提示，故截图 12/13 的控件与新版本略有差异）。截图均为 Android 15（API 35）ATD 模拟器、1080×1920、浅色主题，未做界面合成；示例转写使用本机合成的 17 秒英文 TTS 音频。该模拟器镜像不含系统状态栏，因此截图未展示通知栏（通知栏下载功能已实现并验证，见 [TEST-REPORT.md](TEST-REPORT.md)）。

### 诊断与无障碍（v1.6.3）

| 中文诊断日志：搜索/筛选/下载/分享 | English 诊断日志 | 200% 字体下的诊断对话框 |
|:---:|:---:|:---:|
| <img src="docs/screenshots/12-diagnostics-zh.png" width="250" alt="中文诊断日志：搜索框、匹配计数、两行按钮（复制/下载诊断/分享诊断；清空/关于/关闭）"> | <img src="docs/screenshots/13-diagnostics-en.png" width="250" alt="English diagnostic log with search box and Copy/Download/Share, Clear/About/Close"> | 搜索提示自动换行、按钮两行三列且文字不截断；200% 字体布局见 [TEST-REPORT.md](TEST-REPORT.md) |
| 清空日志并重启后的中文界面：共 30 条日志，两行三列按钮完整可见 | 英文界面完整显示搜索、计数与按钮 | 验证见 D-A1/D-A2 与 TEST-REPORT |

#### 截图 12 详解：中文诊断日志对话框

截图采集自 v1.6.3 最终 APK（Android 15 ATD 模拟器，浅色主题）。画面由“搜索框、结果计数、等宽字体日志区、两行三列按钮”组成：日志区在清空日志并重启后显示 30 条启动记录（包括应用版本、设备与 WebView 信息、模型清单加载和页面启动日志），当前未输入筛选条件，因此计数显示“共 30 条日志”。

- **搜索与筛选**：在顶部输入普通关键词（不区分大小写）、`tag:app` / `tag:page-status` 等标签条件，或 `level:debug` / `level:info` / `level:warn` / `level:error` 等级条件；多个条件用空格分隔并须同时满足（AND），例如 `level:error tag:page-status`。输入会先做 150 ms 防抖再在后台线程筛选（不阻塞界面）；清空搜索框恢复完整日志。堆栈续行归属于其日志条目，命中时保留完整堆栈。页面引擎/启动/模型下载错误现按 `ERROR` 级别记录（v1.6.8）。
- **结果计数**：未筛选时显示“共 N 条日志”，筛选后显示“匹配 M / N 条日志”，无匹配时日志区提示“没有匹配的日志。”；计数右侧有 **刷新** 按钮，可重新读取最新日志并保留当前搜索条件（v1.6.8）；该计数是切到后台时也可读取的无障碍实时区域。日志区显示当前与上一滚动段的合并内容。
- **日志区**：每条日志以时间戳、级别和 tag 开头，使用等宽字体并自动换行，文字可长按选中复制；竖屏保持 300dp 高度，横屏/矮屏自动收缩，可独立滚动，不会把底部按钮顶出屏幕。对话框打开期间是快照，录音等持续产生新日志时请点“刷新”。
- **第一行按钮**：**复制**写入当前筛选结果（无匹配时提示“没有可复制的日志”，复制失败会提示并记录日志）；**下载诊断**经确认后把完整诊断 ZIP 保存到“下载/TinyASR/”（Android 8–9 回退到应用专属外部目录并提示路径）；**分享诊断**经确认后把内容相同的 ZIP 写入应用私有缓存，再经只读 `ContentProvider` 交给系统分享面板，由您选择接收应用。导出完成后会重新加载并按当前搜索条件筛选。
- **第二行按钮**：**清空**打开确认框（v1.6.8；确认前不会删除），确认后清空当前日志、上一滚动日志与结构化事件并刷新列表（不影响模型缓存、设置、已保存录音或识别上下文）；**关于**打开应用关于对话框；**关闭**返回主界面。
- **筛选与导出的关系**：搜索只改变屏幕显示的日志内容和“复制”的结果；**下载诊断 / 分享诊断始终导出完整诊断包**（v1.6.5 起可在确认框勾选“脱敏导出”，此时导出脱敏版本但仍保留四个条目），不受当前搜索条件影响。诊断包包含 `report.txt`、`page-diagnostic.json`、`tinyasr.log`、`events.jsonl`（v1.6.4 起），以及设备/系统属性、WebView 版本、权限、下载、页面引擎状态与错误堆栈，**不包含转写正文、录音音频、文件内容、位置或联系人**；仅在您主动下载或分享时离开应用私有目录。

### English 界面（v1.6.1）

| English 主界面 | 英文文件转写与时间轴 | Language 设置 |
|:---:|:---:|:---:|
| <img src="docs/screenshots/07-home-en.png" width="250" alt="English home: Start recording, auto-detect language, transcript area"> | <img src="docs/screenshots/08-transcription-en.png" width="250" alt="English transcription result with timeline and a 239-character transcript"> | <img src="docs/screenshots/09-language-en.png" width="250" alt="Language dialog with Follow system, Simplified Chinese and English"> |
| 系统语言为 English 时自动进入英文界面 | 同一段英文 TTS 在英文界面下的转写结果与时间轴 | 默认跟随系统；可手动选择简体中文或 English |
| **English 首次使用引导** | **English 首次准备失败页** | 环境说明 |
| <img src="docs/screenshots/10-onboarding-en.png" width="250" alt="English onboarding step 1 of 3"> | <img src="docs/screenshots/11-failure-en.png" width="250" alt="English first-time setup incomplete dialog"> | 截图来自 Android 15 ATD 模拟器，未含系统状态栏；实体机麦克风、音频路由与通知栏点按等真机项见 [DEVICE-VALIDATION.md](DEVICE-VALIDATION.md)。 |
| 清空数据后首次启动的三步引导（1/3） | 断网首启显示英文失败页；恢复网络后可重试 | 当前真机验证清单共 62 项 |

## 功能亮点

- **完全本机识别**：语音识别、时间轴与字幕生成都在本机完成，音频和转写文字不上传；无账号、无广告、无统计/追踪 SDK。
- **轻量 APK，模型按需下载**：APK 仅约 0.97 MiB，不内置任何模型；内置 41 个官方模型清单（38 个语言包 + 3 个基础/可选组件），首次联网下载基础组件（约 6.23 MiB），语言包（30–38 MiB）在首次使用对应语种时下载，校验通过后缓存，可离线使用。
- **双语界面，自动检测系统语言（v1.6.1）**：简体中文系统（`zh*`）显示中文界面，其他系统语言自动显示 **English** 界面（非中文统一回退 English）；原生界面（菜单、对话框、Toast、通知）与 WebView 页面同步切换。菜单“界面语言（跟随系统 / 简体中文 / English）”可手动覆盖并持久化，默认“跟随系统”；无需新增权限或网络访问。
- **三种输入方式**：实时麦克风录音、选择音频/视频文件、从其他应用分享音频/视频直接转写（单文件 ≤300 MiB）。
- **时间轴与字幕**：转写结果按句显示起止时间，点击时间或文字回放并高亮；可复制带时间轴文本，导出 SRT/VTT、全部片段字幕 ZIP 或按片段顺序合并的 SRT，也可把字幕文本或 `.srt`/`.vtt` 文件分享给其他应用。
- **录音库与转写版本**：可把本次录音保存为 WAV（16 kHz 单声道 16-bit PCM），也可开启“录音结束后自动保存”；录音库内置播放器（逐句跳转、高亮当前句、旧录音兼容）、重命名、删除、导出与分享；已保存录音可重新转写，每条最多保留 10 个转写版本并支持切换/删除旧版。
- **热词/术语偏置**：菜单“识别上下文（热词 / 术语）”支持关键词/人名/术语、补充说明、相关文本与偏置强度 0.5–3.0；仅保存在本机，对下一次录音、语言切换重放、文件转写/重新转写生效。
- **可控下载**：应用内显示进度，可暂停/继续/取消、断点续传、按项删除；支持仅 Wi‑Fi 下载、缓存上限（默认 300 MiB，LRU 淘汰语言包，基础组件与在途下载受保护）；下载前检查“文件大小 + 16 MiB”余量；下载期间由前台服务在通知栏显示进度并提供暂停/继续/取消下载（Android 13+ 首次下载会请求通知权限，拒绝后下载仍可继续但不显示通知）。
- **体验与兼容**：自动/手动选择语言、深色模式、实时录音计时与电平、三步首启引导；启动或模型下载失败时给出原生失败页（重试 / 网络设置 / 离线说明）；可选“后台继续录音”（前台服务 + 通知），默认切后台停止录音以释放麦克风；WebView 音频不可用时自动回退原生 `AudioRecord`（面向鸿蒙/卓易通等环境）；内置诊断日志、版本更新信息、功能清单与开源许可查看。
- **长录音修复与诊断包（v1.6.2）**：为 WASM 引擎应用上游 issue #72 的未提交区上限（`CAP` 后强制重解码），避免慢设备长时间中文录音的内存/解码区无界增长；引擎若仍出错，页面立即停录、释放麦克风、保留已识别文字并自动重建 Worker，原生弹窗提供一键“下载诊断包”。诊断包（ZIP）包含设备/Android/WebView 信息、应用状态、页面引擎状态与完整日志，保存到“下载/TinyASR/”。
- **无障碍与诊断增强（v1.6.3）**：诊断日志支持关键词、`tag:`、`level:` 多条件筛选（堆栈续行随条目保留，实时显示匹配/总条数），可复制当前筛选结果；“下载诊断”之外新增“分享诊断”（经只读 ContentProvider 将缓存 ZIP 交给系统分享面板）；“录制与后台设置”新增通知权限状态与管理入口；主界面/对话框支持大字体换行、自动字号与 ≥48dp 触控目标，补充标题/WebView/加载进度无障碍标签；英文页面新增自动 Playwright E2E。
- **结构化阶段日志与英文完整文档（v1.6.4）**：本机 `events.jsonl` 记录页面就绪、模型下载/缓存命中、模型加载与实时录音首字延迟（不记录转写正文/音频）；诊断包新增 `events.jsonl` 条目（`report.txt` 附 Structured events 段）。English 界面下“Privacy policy / Modification notes / Version updates”读取英文版 `PRIVACY_en.md` / `CHANGES_en.md` / `CHANGELOG_en.md`，简体中文界面保持中文版。150% 字体与横屏适配：英文自动检测选项缩短为 `Auto-detect language`；诊断对话框日志区按可用高度动态调整并加入外层滚动，横屏/大字体下两行按钮保持可见可点。
- **自动检测优先与诊断脱敏（v1.6.5）**：首次使用且尚未记住语种时，自动检测模式先在本机采集并缓冲录音，由 tinylid 检测出语种后再仅下载该语言模型并回填转写，避免错误语种下载与乱码预览；记住语种后仍即时预加载该语种，停止前无可信结果时回退到最可能/已记住/默认语种并转写缓冲音频。诊断“下载/分享”确认框新增“脱敏导出”复选框（默认不勾选），勾选后隐藏设备标识、系统属性、UA 及日志中的常见路径与文件名，保留 Android/WebView 版本、模型缓存诊断与 `events.jsonl`；确认框改为可滚动内容与页内按钮，150% 字体下可用。
- **长录音连续提交修复（v1.6.6）**：修复中文长句在 `Session.open` 只有一个词片时提交逻辑永不触发的问题（句末分支需至少 2 个词片、CAP 回退同样要求 >1 个词片），并避免最新句末未就绪时提前返回而跳过 CAP 回退；未提交区达到 20 秒即强制冻结整个词片，切点不携带左上下文以避免跨切点词片被过滤。录音过程中即可看到已提交段落与时间轴分段，Worker 不再因开放区反复扩大而落后于实时；补丁见 `tools/patches/tinyasr-session-commit.patch`。
- **发布工程与合规收尾（v1.6.7）**：全部自有源码（Java、Python、PowerShell，含生成器模板与新发布工具）统一加入 `SPDX-License-Identifier: GPL-3.0-or-later` 与版权行；`tools/ci.ps1` 新增第 6 步，运行发布工具单测并自动生成 `dist/TinyASR-Android-1.6.7-source.zip`（Android 工程 + 已应用 v1.6.2/v1.6.6 补丁的上游引擎源码快照，含 `SOURCE-README.md` 与 `SOURCE-MANIFEST.sha256`）和 `dist/TinyASR-Android-1.6.7-release.json`（APK、源码包、WASM、页面、模型清单与补丁的哈希/大小）；源码包两次生成字节一致，发布清单写入后重新计算结果校验。本版未改功能、页面、WASM 或模型。
- **日志保存与检索修复（v1.6.8）**：`tinyasr.log` 单段上限提高到 2 MiB，保留当前段与上一滚动段，查看/搜索/导出时合并读取（`events.jsonl` 同样合并 `events.old.jsonl`），长录音滚动后不再丢前半段；页面引擎/启动/模型下载错误改记为 `ERROR`，搜索提示改为实际存在的 `tag:page-status / level:error`；日志搜索改用可复用索引在后台执行（150 ms 防抖），新增“刷新”按钮；导出/清空后保持搜索筛选一致，清空增加二次确认，复制失败有提示与日志；对话框打开/关闭、刷新、筛选、复制、清空等操作写入日志摘要（不记录搜索原文）；每进程只记一次 `app process start`，并用 `clean exit marker`、`onTrimMemory`/`onLowMemory` 辅助区分正常退出、强停/系统杀进程或异常退出。

## 下载与安装

### 当前版本：1.6.8（versionCode 21）

| 项目 | 内容 |
|---|---|
| 安装包 | [dist/TinyASR-Android-1.6.8.apk](dist/TinyASR-Android-1.6.8.apk)（1,030,871 字节 / 0.98 MiB） |
| SHA-256 | `6a6a5ac0705ff9fe825125e96adf6269d81233754ce7920b2b39d660e7fdb290` |
| 源码包 / 发布清单 | [dist/TinyASR-Android-1.6.8-source.zip](dist/TinyASR-Android-1.6.8-source.zip) / [dist/TinyASR-Android-1.6.8-release.json](dist/TinyASR-Android-1.6.8-release.json)（哈希与大小见发布清单） |
| 包名 / 签名 | `com.tinyasr.mobile`；v2+v3 签名；证书 SHA-256 `b2f7280033e7a71af466f9129d1d3188e5d1d2434ffaf0508fcaec12994f65c7`（与 1.1.x 相同，可直接覆盖升级并保留缓存、设置、已保存录音、时间轴、转写版本与识别上下文） |
| 系统要求 | Android 8.0+（minSdk 26，targetSdk 35）；系统 WebView 需支持 WebAssembly SIMD 与 `DecompressionStream`（Chromium/WebView 91+，建议 110+） |

**安装步骤**

1. 下载 [APK](dist/TinyASR-Android-1.6.8.apk)，在系统提示中允许安装未知来源应用；或 `adb install -r dist/TinyASR-Android-1.6.8.apk`。
2. 首次打开保持联网：应用会自动下载并校验基础组件，状态变为“准备就绪”。
3. 按三步引导了解模型下载、麦克风权限和隐私；首次录音时允许麦克风权限。默认可自动检测语种，也可手动选择语言。
4. 首次使用某种语言时将下载对应语言包；下载完成后即可离线使用。

> 本版本新增（1.6.8）：日志保存与检索优化——单段 2 MiB 并合并当前与滚动日志/事件、页面错误改为 `ERROR`、可复用索引后台搜索、刷新按钮、导出/清空后筛选一致、清空二次确认、操作留痕与退出标记；JVM 增至 **224 项**（`LogFilterTest` 31 项）。页面、WASM、模型清单与权限未改。上一版 1.6.7 的发布工程与合规收尾及更早功能全部保留。完整历史见 [CHANGELOG.md](CHANGELOG.md)，英文版见 [CHANGELOG_en.md](CHANGELOG_en.md)。

## 快速上手

- **录音**：点击“● 开始录音”→ 说话 → “■ 停止”。结果逐句显示时间；点击时间或文字可从该处回放。
- **文件**：点击“选择音频/视频…”导入；或在相册/文件管理器中把文件“分享”给 TinyASR，应用会自动导入并转写。
- **使用结果**：底部“复制转写”复制全文；“编辑 / 粘贴”可粘贴或修改文本。
- **保存声音**：菜单 → 录音文件 → 保存本次录音；或在“录制与后台设置 → 录音文件设置”开启录音结束后自动保存。录音库中可播放、重命名、分享、导出、删除，或对已保存 WAV 重新转写。
- **字幕**：底部“时间轴”可复制带时间轴文本、导出当前片段 SRT/VTT、导出全部片段字幕 ZIP、导出合并 SRT，或分享字幕文本/文件。
- **热词**：菜单 → 识别上下文（热词 / 术语）；保存后对下一次识别生效，菜单会显示“已设置”。
- **下载管理**：底部“模型缓存”或菜单 → 下载与缓存；可暂停/继续/取消、按项删除、设置仅 Wi‑Fi 与缓存上限。下载期间切到后台，系统通知栏会显示进度。
- **界面语言**：菜单 → 界面语言（跟随系统 / 简体中文 / English）；选择后确认会重新加载界面与页面（当前页面未保存的转写文字会丢失），录音、重新转写或模型下载进行中时请先结束。
- **诊断**：菜单 → 诊断日志，可按关键词、`tag:`、`level:` 筛选并查看计数（多个条件用空格分隔并同时满足，如 `level:error tag:page-status`；不区分大小写），输入后稍候即可看到后台筛选结果；计数右侧点“刷新”可读取最新日志并保留当前搜索条件。“复制”只复制当前筛选结果；“下载诊断”生成 ZIP 到“下载/TinyASR/”或“分享诊断”交给其他应用（含 `report.txt`、`page-diagnostic.json`、`tinyasr.log`、`events.jsonl`，不受当前筛选影响，日志包含当前与上一滚动段）；确认框可勾选“脱敏导出”隐藏设备标识、系统属性及日志中的路径/文件名（默认不勾选；掩码为尽力而为）。“清空”会先要求确认，并同时清除滚动日志与结构化事件。求助时请附上诊断包，其中不含转写正文或音频。
- **通知权限**：菜单 → 录制与后台设置，可查看通知权限状态（已允许 / 未允许 / Android 12 及以下无需授权）；点按可申请权限或进入系统通知设置。

## 权限与隐私

**本应用只申请功能必需的权限，不申请存储、位置、通讯录、电话、短信或相机权限。**

| 权限 | 用途 | 说明 |
|---|---|---|
| `RECORD_AUDIO` | 实时录音转写 | 仅在点击“开始录音”时使用，可随时在系统设置撤销；拒绝后仍可尝试文件转写 |
| `INTERNET`、`ACCESS_NETWORK_STATE` | 下载模型/组件及判断网络 | 仅首次准备或新语种时联网；识别过程不联网 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MICROPHONE` | 可选“后台继续录音”模式的前台服务 | 默认“切后台停止录音”不启动该服务 |
| `FOREGROUND_SERVICE_DATA_SYNC` | 下载模型期间的 `dataSync` 前台服务 | 用于系统通知栏显示下载进度、暂停/继续/取消下载 |
| `POST_NOTIFICATIONS` | Android 13+ 显示下载/录音通知 | 首次下载时请求；拒绝后下载仍继续，只是不显示通知 |

- **本机处理**：语音识别、转写、时间轴与字幕生成全部在本机完成，音频与转写文字不会上传；应用无账号、无广告、无统计或追踪 SDK。
- **界面语言（v1.6.1）**：应用读取系统语言以自动选择简体中文或 English 界面；手动选择仅保存在本机 SharedPreferences（`settings` 的 `ui_language`），不上传，不改变音频、转写或模型；切换语言会重新加载界面与页面。
- **录音与导出**：默认不保存录音；只有点击“保存本次录音”或开启自动保存后，才以 WAV 写入应用私有目录并生成 `.json` 元数据。字幕/日志在您主动点击导出时写入公共“下载/TinyASR/”；录音导出在 Android 10+ 通过 MediaStore 写入“音乐/TinyASR/”，不新增存储权限。
- **诊断日志与诊断包**：仅在本机生成，包含设备/系统属性、WebView 版本、权限、下载、页面引擎状态（录音/音频统计、转写字数、恢复次数）、错误堆栈与 v1.6.4 结构化阶段事件（`events.jsonl`：启动就绪、模型下载/缓存/加载、首字延迟），不包含转写正文、录音音频、文件内容、位置或联系人；仅在您点击“下载诊断/复制/分享”时离开设备。v1.6.5 可在确认框勾选“脱敏导出”以隐藏设备标识、系统属性、UA、常见路径/文件名（尽力而为；默认不勾选，详细说明见 [PRIVACY.md](PRIVACY.md)）。
- **配置**：`allowBackup=false`、`usesCleartextTraffic=false`；WebView 启用 CSP、限制外部请求、关闭文件 URL 跨域/定位/表单保存，JS 桥仅保留必要方法并校验受信页面；复制文本在 Android 13+ 标记为敏感剪贴板内容。
- **彻底清除**：菜单中“清空已保存”可清除识别上下文，“模型缓存”可清除模型，“诊断日志 → 清空”可清除日志与结构化事件；卸载应用会删除全部应用私有数据（已导出到公共目录或已分享出去的文件除外）。

完整说明见 [PRIVACY.md](PRIVACY.md)；第三方组件与数据许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 兼容性与已知限制

- **验证范围**：v1.6.8 在主机 Chrome E2E、本地发布门禁与 Android 15（API 35）ATD 模拟器（WebView 124）中验证。自动化门禁通过：**224 项 JVM 断言**（`DiagnosticPackTest` 50、`LogFilterTest` 31、`UiTextTest` 33 等；日志索引复用、page-status 错误检索、2000 条日志检索）；中英文页面契约（中文 62 必需 + 11 禁止、英文 23 必需，页面字节与 v1.6.7 相同）；`UiText` 映射 528 条；APK 静态校验；中文/英文页面 E2E（真实 WASM 文件转写、诊断快照、引擎错误恢复、4 个虚拟麦克风实时用例：3 个语言检测 + 1 个连续中文提交，约 22–23 秒时 `paragraphs=1`、`segments=5`）；浏览器端两次运行与两次构建分别一致；SPDX 头 50 个文件、源码包与发布清单门禁通过。**模拟器实测（v1.6.8）**：诊断日志打开（509 条目）、`tag:page-status` 筛选（37/509）、复制当前筛选结果（3,721 字符）、刷新后保留筛选并更新计数（37/514）、导出 ZIP 为 4 条目且 `report.txt` 含 `Log retention:`、导出后筛选仍为 `tag:page-status` 且计数更新；清空确认框的取消/确认均生效并记录日志；干净退出后新进程记录 `previous exit marker: clean onDestroy at …`，`am kill` 后新进程记录 `absent`，后台切换记录 `onTrimMemory level=20`；向模拟器注入 `tinyasr.old.log`/`events.old.jsonl` 后，合并检索命中的旧日志可在导出 ZIP 的 `tinyasr.log` 与 `events.jsonl` 中找到。v1.6.5 的模拟器实测保留：未脱敏诊断 ZIP 含原始设备标识；勾选脱敏后 ZIP 为 4 条目且无原始型号/UA/系统属性/路径泄露、保留 Android 版本与模型缓存诊断；150% 字体下下载/分享确认框按钮与复选框完整。**v1.6.6 的 WASM 修复与 v1.6.8 的日志对话框/新保存策略尚未在实体真机上复测**，**62 项**真机清单见 [DEVICE-VALIDATION.md](DEVICE-VALIDATION.md)。
- **WebView 要求**：系统 WebView 需支持 WebAssembly SIMD 与 `DecompressionStream`（Chromium 91+，建议 110+）；过旧时页面启动失败，可更新 Android System WebView。
- **离线与模型**：首次使用及新语种需联网下载对应模型；38 个语言包合计约 1.26 GiB，全部下载可离线使用所有语言。模型仅从 `hf-mirror.com` 与 `huggingface.co` 的固定 revision 下载；所在网络均不可达时需自行添加可达镜像并重新发布。
- **界面语言**：界面仅提供简体中文与 English，其他系统语言统一回退 English；手动切换会重新加载界面与页面并丢失当前未保存的转写，录音、重新转写或下载进行中禁止切换。English 界面下内置的 `PRIVACY_en.md`、`CHANGELOG_en.md`、`CHANGES_en.md` 提供完整英文正文，简体中文界面显示对应中文版；GPL 与上游第三方通知保持英文原文；真机系统语言/区域与各厂商 ROM 行为待验证。
- **下载与通知的边界**：通知栏的暂停/继续/取消动作作用于**全部活动下载**，不能单独操作某一个任务；暂停期间保持上游连接，如网络中断/超时，继续可能失败并需重新发起（保留 `.part` 尽可能续传）；应用被强停/进程被杀会中断下载；Android 15 `dataSync` 前台服务有累计时长限制；通知权限被拒或系统设置关闭通知后不再显示通知。真实磁盘不足、后台/锁屏下载与拒绝通知权限的完整体验尚待真机确认。
- **首启失败页**：“重试”会重新加载页面，当前页面尚未保存的转写结果会丢失；该页用于首次准备或模型下载失败阶段。
- **识别上下文**：仅验证保存/读取、三条引擎路径调用和清空；热词/术语偏置对实际识别准确率的增益尚未量化，需用专名样本人工对比；修改仅对下一次录音/重放/文件转写生效。
- **长录音崩溃与连续提交（v1.6.2 应用 `overdue` 上限，v1.6.6 修复连续提交；待真机长录音复验）**：真机 1.6.2 诊断包显示，长中文录音可只显示 330 字未提交草稿、`paragraphs=0`、`timelineSegments=0`，日志无报错但 Worker 落后于实时；旧版 1.5.1/1.6.0 的 `RuntimeError: unreachable` / `pool::zeros` `capacity_overflow` / `rust_oom` 属于同一未提交区增长链条。v1.6.2 的 `overdue` 补丁限制了重解码等待（`tools/patches/tinyasr-session-overdue.patch`），但中文长句只有一个词片时 `commit` 仍无法冻结开放区；v1.6.6 追加 `tools/patches/tinyasr-session-commit.patch` 并重编 WASM，使未提交区约 20 秒内强制提交，保留页面出错停录、释放麦克风、保留文字与 Worker 重建。若仍遇到，请用 1.6.6 或更新版本的“下载诊断”导出 ZIP 并附设备型号、Android/WebView 版本、录音时长、是否持续说话及前后台状态；极慢设备仍可能因内存不足中止。
- **自动检测、脱敏与真机边界（v1.6.5）**：真实 TalkBack 服务走查、真机系统通知设置跳转、第三方接收应用读取分享/诊断 ZIP、真机 200%/小屏/横屏尚未验证（模拟器无 TalkBack/系统设置/接收应用）；真实麦克风的 `first_text` 首字延迟与检测优先的耗时/误判率因模拟器 `-no-audio` 未实测（检测优先由 Chrome 虚拟麦克风 WAV 注入验证，`first_text` 仅验证页面钩子与合成状态）；脱敏为模式匹配的尽力而为，非常规格式的厂商字段或自定义名称可能未被识别，日志细节也会减少；默认导出与引擎错误弹窗“下载诊断包”不脱敏；`events.jsonl` 在 v1.6.8 起合并当前与上一滚动段（更早的旧段在下次滚动时被覆盖）。v1.6.6 连续提交修复仅由桌面 Chrome 虚拟麦克风与回归 E2E 验证，真机长时间连续中文、后台/锁屏与 150% 字体尚待复测。
- **诊断日志保存与检索边界（v1.6.8）**：日志最多保留当前段 + 上一滚动段（每段约 2 MiB，超过后写新段；更早内容会被覆盖），清空（有确认）会同时删除两段日志与结构化事件；对话框是打开/刷新时的快照，录音等持续写日志时需点“刷新”。`previous exit marker` 只能在 Activity 正常 `onDestroy(isFinishing)` 时写入干净标记；无标记只表示上次进程未正常结束，不能区分强制停止、系统杀进程、原生崩溃或 ANR，原生崩溃仍需 `logcat -b crash`/系统日志。自动化覆盖 JVM 与模拟器实测；真实设备上的日志对话框布局、刷新/清空确认与长时滚动保留仍待真机复验。
- **发布制品边界（v1.6.7）**：
- 其他细节（可复现构建边界、模拟器无音频限制、导出回退、合并字幕偏移、版本与字符上限、第三方分享接收等）见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)（“已知限制与验证边界”一节）。

## 构建与测试

**环境要求**：JDK 17+、Android SDK `platforms;android-35` + `build-tools;35.0.0`、Python 3、Node.js（可选，用于脚本语法检查）、Windows PowerShell 5.1；主机 E2E 需要 Chrome/Playwright 与官方模型目录，Windows 上可自动合成 TTS 测试音频。本项目无 Gradle 构建，直接使用 `aapt2`、`javac`、`d8`、`zipalign`、`apksigner`。

```powershell
# 需签名的构建：密钥与口令只通过环境变量或参数提供，切勿写入仓库
$env:TINYASR_KS_PATH = '<密钥库路径>'
$env:TINYASR_KS_PASS = '<密钥库口令>'
$env:TINYASR_KEY_ALIAS = '<密钥别名，默认 tinyasr>'

# 一条命令跑完整发布门禁：页面补丁契约（中文 + English + i18n）→ JVM 224 项 + 模型清单 → Chrome E2E（含英文页与连续中文提交）→ 构建 → 二次构建比对 → APK 校验 → SPDX/源码包/发布清单
powershell -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro

# 或分步执行
python tools\test_web_patch.py
powershell -NoProfile -ExecutionPolicy Bypass -File tools\run-java-tests.ps1
python tools\e2e_web_test.py
powershell -NoProfile -ExecutionPolicy Bypass -File build-apk.ps1
python tools\check_apk.py --apk dist\TinyASR-Android-1.6.8.apk --root . --version-name 1.6.8 --version-code 21
python tools\test_release_artifacts.py
python tools\release_artifacts.py --root .
```

- 产物为 `dist/TinyASR-Android-1.6.8.apk`；`-CheckRepro` 在同机同工具链同签名密钥下验证两次构建 5 个阶段与最终 APK 字节一致（v1.6.8：1,030,871 字节 / `6a6a5ac0…`，36 个 ZIP 条目、7 项权限、20 个 Java 类）。第 6 步同时产出 `dist/TinyASR-Android-1.6.8-source.zip` 与 `dist/TinyASR-Android-1.6.8-release.json`；为避免包内文档自引用，源码包与发布清单自身的哈希只写入发布清单，不写入源码包内文档。
- `prepare_web_assets.py` 默认从本仓库同级的 `tinyasr/web` 读取上游页面与单线程 WASM（也可用 `--src/--out` 指定）；当前 WASM 由同级 `tinyasr/src/session.rs` 依次应用 `tools/patches/tinyasr-session-overdue.patch`（v1.6.2）与 `tools/patches/tinyasr-session-commit.patch`（v1.6.6）后，用 `web/build.sh` 的单线程命令重编（仅 `tinyasr.wasm` 与 `tinyasr-relaxed.wasm`；`tinyasr-mt*` 未改）。`ci.ps1` 默认从同级 `tinyasr/models` 取模型（`-ModelsDir` 可覆盖；无模型时 `-SkipE2e`），并从同级 `tinyasr` 收集源码包所需的上游源码快照（`-UpstreamDir` 可覆盖；`-SkipReleaseArtifacts` 可跳过第 6 步，需自行保证发布合规检查）。页面补丁规则与契约测试需与上游版本同步维护，详见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。
- 签名密钥已移出仓库；请把密钥与口令保存在密码管理器或 CI Secret 中。构建脚本会把 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`CHANGES.md`、`PRIVACY.md`、`CHANGELOG.md` 及其英文版 `*_en.md` 同步进 APK 的 `assets/licenses/`。`tools/release_artifacts.py` 会为源码包写入 `SOURCE-README.md` 与 `SOURCE-MANIFEST.sha256`，并核验全部自有源码的 SPDX 头与发布清单。

## 项目文档

| 文档 | 内容 |
|---|---|
| [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) | 架构与源码结构、WASM 长录音补丁与重建、引擎出错恢复、诊断包、Web 补丁与英文页面生成、界面语言检测、模型下载与校验、下载通知、安全实现、发布门禁、完整限制与截图说明 |
| [CHANGELOG.md](CHANGELOG.md) / [CHANGELOG_en.md](CHANGELOG_en.md) | 全部版本更新日志（应用内“功能与更新 → 版本更新信息”按界面语言离线查看对应版本） |
| [PRIVACY.md](PRIVACY.md) / [PRIVACY_en.md](PRIVACY_en.md) | 隐私政策（本地处理、权限、数据、日志与删除；中英文版本） |
| [DEVICE-VALIDATION.md](DEVICE-VALIDATION.md) | 真机验证清单（62 项，含 v1.6.1 界面语言 5 项、v1.6.2 长录音/诊断包 5 项、v1.6.3 无障碍/诊断 5 项、v1.6.6/1.6.7 连续提交复验与 v1.6.8 日志保存/检索验证说明，当前均待实体设备执行） |
| [TEST-REPORT.md](TEST-REPORT.md) | 构建、自动化测试、模拟器验证记录与最终校验和（含历史版本） |
| [OPTIMIZATION-PLAN.md](OPTIMIZATION-PLAN.md) | 代码审计与实施状态台账、后续路线 |
| [CHANGES.md](CHANGES.md) / [CHANGES_en.md](CHANGES_en.md) | 对上游 Web 页面的修改说明（GPLv3 §5(a)；中英文版本） |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | 第三方组件、模型与数据许可通知 |
| [LICENSE](LICENSE) | GPL-3.0-or-later 许可文本 |

## 许可与声明

- 本项目及新增代码以 **GPL-3.0-or-later** 发布；v1.6.7 起全部自有 Java/Python/PowerShell 源码带 SPDX 许可头与版权行。上游 TinyASR 引擎、网页演示与模型适用 GPL-3.0-or-later（见 [LICENSE](LICENSE) 与上游仓库）。
- 每次发布由第 6 步门禁自动生成 `dist/TinyASR-Android-<version>-source.zip`（含 Android 工程与已打补丁的上游引擎源码快照，不含模型与签名密钥）与 `dist/TinyASR-Android-<version>-release.json`（记录 APK、源码包、WASM、页面、模型清单与补丁的 SHA-256）。
- Silero VAD、Whisper-tiny encoder 为 MIT；YODAS v3 为 CC BY 3.0；完整署名与通知见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 本仓库包含生成当前 APK 的完整对应源码与构建脚本；若向他人分发 APK，请同时提供对应源码/源码获取方式以及本许可与通知文档。
- 本应用为**非官方**开源客户端，与 Telegram、dkaraush 及 TinyASR 上游作者无隶属、赞助或背书关系；未使用 Telegram 名称或 Logo。软件按 GPL 条款“按现状”提供，不附带任何担保。
