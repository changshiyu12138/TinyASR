# TinyASR 安卓版

**把 [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) 的开源语音识别引擎装进 Android：离线语音转写、自动语种检测、模型按需下载。**

![version](https://img.shields.io/badge/version-1.6.0-2f6feb)
![platform](https://img.shields.io/badge/Android-8.0%2B-3ddc84)
![license](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)
![apk](https://img.shields.io/badge/APK-0.83%20MiB-informational)

> **非官方项目**：本应用是社区对 TinyASR 官方 WebAssembly 引擎与网页演示的原生 Android 封装，与 Telegram、dkaraush 及上游作者无隶属或背书关系；未使用 Telegram 名称或 Logo。应用及分发的 TinyASR 引擎、模型适用 **GPL-3.0-or-later**。

## 操作截屏

| 主界面 | 文件转写与时间轴 | 下载与缓存（下载中） |
|:---:|:---:|:---:|
| <img src="docs/screenshots/01-home.png" width="250" alt="主界面：选择语言、开始录音或导入音视频"> | <img src="docs/screenshots/02-transcription.png" width="250" alt="真实文件转写结果：自动检测语种、时间轴与句级回放"> | <img src="docs/screenshots/03-download-active.png" width="250" alt="下载与缓存：下载中，可暂停或取消"> |
| 选择语言、开始录音或导入音视频 | 自动检测语种，逐句显示时间并支持点击回放 | 实时进度与来源；可暂停或取消 |
| **下载与缓存（已暂停）** | **首次使用引导（1/3）** | **首次准备失败页** |
| <img src="docs/screenshots/04-download-paused.png" width="250" alt="下载与缓存：已暂停，可继续或取消"> | <img src="docs/screenshots/05-onboarding.png" width="250" alt="首次使用引导第一步：准备模型与下载设置"> | <img src="docs/screenshots/06-failure.png" width="250" alt="首次准备未完成：错误摘要、重试、网络设置与离线说明"> |
| 暂停后保留已下载进度；可继续或取消 | 三步了解模型下载、权限与隐私 | 断网或失败时给出原因与可操作建议 |

> 截图来自 Android 15（API 35）ATD 模拟器上的 v1.6.0 浅色主题，1080×1920，未做界面合成；示例转写使用本机合成的 17 秒英文 TTS 音频。该模拟器镜像不含系统状态栏，因此截图未展示通知栏（通知栏下载进度与暂停/继续/取消已实现并验证，见 [TEST-REPORT.md](TEST-REPORT.md)）。

## 功能亮点

- **完全本机识别**：语音识别、时间轴与字幕生成都在本机完成，音频和转写文字不上传；无账号、无广告、无统计/追踪 SDK。
- **轻量 APK，模型按需下载**：APK 仅约 0.83 MiB，不内置任何模型；内置 41 个官方模型清单（38 个语言包 + 3 个基础/可选组件），首次联网下载基础组件（约 6.23 MiB），语言包（30–38 MiB）在首次使用对应语种时下载，校验通过后缓存，可离线使用。
- **三种输入方式**：实时麦克风录音、选择音频/视频文件、从其他应用分享音频/视频直接转写（单文件 ≤300 MiB）。
- **时间轴与字幕**：转写结果按句显示起止时间，点击时间或文字回放并高亮；可复制带时间轴文本，导出 SRT/VTT、全部片段字幕 ZIP 或按片段顺序合并的 SRT，也可把字幕文本或 `.srt`/`.vtt` 文件分享给其他应用。
- **录音库与转写版本**：可把本次录音保存为 WAV（16 kHz 单声道 16-bit PCM），也可开启“录音结束后自动保存”；录音库内置播放器（逐句跳转、高亮当前句、旧录音兼容）、重命名、删除、导出与分享；已保存录音可重新转写，每条最多保留 10 个转写版本并支持切换/删除旧版。
- **热词/术语偏置**：菜单“识别上下文（热词 / 术语）”支持关键词/人名/术语、补充说明、相关文本与偏置强度 0.5–3.0；仅保存在本机，对下一次录音、语言切换重放、文件转写/重新转写生效。
- **可控下载**：应用内显示进度，可暂停/继续/取消、断点续传、按项删除；支持仅 Wi‑Fi 下载、缓存上限（默认 300 MiB，LRU 淘汰语言包，基础组件与在途下载受保护）；下载前检查“文件大小 + 16 MiB”余量；下载期间由前台服务在通知栏显示进度并提供暂停/继续/取消下载（Android 13+ 首次下载会请求通知权限，拒绝后下载仍可继续但不显示通知）。
- **体验与兼容**：自动/手动选择语言、深色模式、实时录音计时与电平、三步首启引导；启动或模型下载失败时给出原生失败页（重试 / 网络设置 / 离线说明）；可选“后台继续录音”（前台服务 + 通知），默认切后台停止录音以释放麦克风；WebView 音频不可用时自动回退原生 `AudioRecord`（面向鸿蒙/卓易通等环境）；内置诊断日志、版本更新信息、功能清单与开源许可查看。

## 下载与安装

### 当前版本：1.6.0（versionCode 13）

| 项目 | 内容 |
|---|---|
| 安装包 | [dist/TinyASR-Android-1.6.0.apk](dist/TinyASR-Android-1.6.0.apk)（874,926 字节 / 0.83 MiB） |
| SHA-256 | `9644ca768d197018b752d382f4e6b77c8becf4589b735f692dd48ecef3105480` |
| 包名 / 签名 | `com.tinyasr.mobile`；v2+v3 签名；证书 SHA-256 `b2f7280033e7a71af466f9129d1d3188e5d1d2434ffaf0508fcaec12994f65c7`（与 1.1.x 相同，可直接覆盖升级并保留缓存、设置、已保存录音、时间轴、转写版本与识别上下文） |
| 系统要求 | Android 8.0+（minSdk 26，targetSdk 35）；系统 WebView 需支持 WebAssembly SIMD 与 `DecompressionStream`（Chromium/WebView 91+，建议 110+） |

**安装步骤**

1. 下载 [APK](dist/TinyASR-Android-1.6.0.apk)，在系统提示中允许安装未知来源应用；或 `adb install -r dist/TinyASR-Android-1.6.0.apk`。
2. 首次打开保持联网：应用会自动下载并校验基础组件，状态变为“准备就绪”。
3. 按三步引导了解模型下载、麦克风权限和隐私；首次录音时允许麦克风权限。默认可自动检测语种，也可手动选择语言。
4. 首次使用某种语言时将下载对应语言包；下载完成后即可离线使用。

> 本版本新增（1.6.0）：通知栏下载进度与暂停/继续/取消、应用内下载暂停/继续、下载前剩余空间检查、首启失败页与三步引导。完整历史见 [CHANGELOG.md](CHANGELOG.md)。

## 快速上手

- **录音**：点击“● 开始录音”→ 说话 → “■ 停止”。结果逐句显示时间；点击时间或文字可从该处回放。
- **文件**：点击“选择音频/视频…”导入；或在相册/文件管理器中把文件“分享”给 TinyASR，应用会自动导入并转写。
- **使用结果**：底部“复制转写”复制全文；“编辑 / 粘贴”可粘贴或修改文本。
- **保存声音**：菜单 → 录音文件 → 保存本次录音；或在“录制与后台设置 → 录音文件设置”开启录音结束后自动保存。录音库中可播放、重命名、分享、导出、删除，或对已保存 WAV 重新转写。
- **字幕**：底部“时间轴”可复制带时间轴文本、导出当前片段 SRT/VTT、导出全部片段字幕 ZIP、导出合并 SRT，或分享字幕文本/文件。
- **热词**：菜单 → 识别上下文（热词 / 术语）；保存后对下一次识别生效，菜单会显示“已设置”。
- **下载管理**：底部“模型缓存”或菜单 → 下载与缓存；可暂停/继续/取消、按项删除、设置仅 Wi‑Fi 与缓存上限。下载期间切到后台，系统通知栏会显示进度。
- **诊断**：菜单 → 诊断日志，可查看、复制、保存到“下载/TinyASR/”或清空；求助时请附上日志，其中不含转写正文或音频。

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
- **录音与导出**：默认不保存录音；只有点击“保存本次录音”或开启自动保存后，才以 WAV 写入应用私有目录并生成 `.json` 元数据。字幕/日志在您主动点击导出时写入公共“下载/TinyASR/”；录音导出在 Android 10+ 通过 MediaStore 写入“音乐/TinyASR/”，不新增存储权限。
- **诊断日志**：仅在本机生成，包含设备/系统属性、WebView 版本、权限、下载与错误等诊断信息，不包含转写正文或音频；仅在您点击复制/保存/分享时离开设备。
- **配置**：`allowBackup=false`、`usesCleartextTraffic=false`；WebView 启用 CSP、限制外部请求、关闭文件 URL 跨域/定位/表单保存，JS 桥仅保留必要方法并校验受信页面；复制文本在 Android 13+ 标记为敏感剪贴板内容。
- **彻底清除**：菜单中“清空已保存”可清除识别上下文，“模型缓存”可清除模型，“诊断日志 → 清空”可清除日志；卸载应用会删除全部应用私有数据（已导出到公共目录或已分享出去的文件除外）。

完整说明见 [PRIVACY.md](PRIVACY.md)；第三方组件与数据许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 兼容性与已知限制

- **验证范围**：v1.6.0 在 Android 15（API 35）ATD 模拟器（WebView 124）与主机 Chrome E2E 中验证；自动化门禁通过（110 项 JVM 断言、页面补丁契约、APK 静态校验、中英文 E2E）。**尚未在实体真机上完成验证**，47 项真机清单（真实麦克风、音频路由、后台录音/通知、Android 8–9、鸿蒙/卓易通等）见 [DEVICE-VALIDATION.md](DEVICE-VALIDATION.md)。
- **WebView 要求**：系统 WebView 需支持 WebAssembly SIMD 与 `DecompressionStream`（Chromium 91+，建议 110+）；过旧时页面启动失败，可更新 Android System WebView。
- **离线与模型**：首次使用及新语种需联网下载对应模型；38 个语言包合计约 1.26 GiB，全部下载可离线使用所有语言。模型仅从 `hf-mirror.com` 与 `huggingface.co` 的固定 revision 下载；所在网络均不可达时需自行添加可达镜像并重新发布。
- **下载与通知的边界**：通知栏的暂停/继续/取消动作作用于**全部活动下载**，不能单独操作某一个任务；暂停期间保持上游连接，如网络中断/超时，继续可能失败并需重新发起（保留 `.part` 尽可能续传）；应用被强停/进程被杀会中断下载；Android 15 `dataSync` 前台服务有累计时长限制；通知权限被拒或系统设置关闭通知后不再显示通知。真实磁盘不足、后台/锁屏下载与拒绝通知权限的完整体验尚待真机确认。
- **首启失败页**：“重试”会重新加载页面，当前页面尚未保存的转写结果会丢失；该页用于首次准备或模型下载失败阶段。
- **识别上下文**：仅验证保存/读取、三条引擎路径调用和清空；热词/术语偏置对实际识别准确率的增益尚未量化，需用专名样本人工对比；修改仅对下一次录音/重放/文件转写生效。
- **已知问题（待修复）**：有真实设备截图显示，长中文录音在自动语种切换/重放后出现 WASM `RuntimeError: unreachable`（编码器 `pool::zeros` 容量溢出）；本地未能复现、v1.6.0 尚未修复，页面在 Worker 报错后的停止录音/重启恢复也待改进。遇到时请导出诊断日志并说明设备型号、系统、WebView 版本与录音时长。
- 其他细节（可复现构建边界、模拟器无音频限制、导出回退、合并字幕偏移、版本与字符上限、第三方分享接收等）见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)（“已知限制与验证边界”一节）。

## 构建与测试

**环境要求**：JDK 17+、Android SDK `platforms;android-35` + `build-tools;35.0.0`、Python 3、Node.js（可选，用于脚本语法检查）、Windows PowerShell 5.1；主机 E2E 需要 Chrome/Playwright 与官方模型目录，Windows 上可自动合成 TTS 测试音频。本项目无 Gradle 构建，直接使用 `aapt2`、`javac`、`d8`、`zipalign`、`apksigner`。

```powershell
# 需签名的构建：密钥与口令只通过环境变量或参数提供，切勿写入仓库
$env:TINYASR_KS_PATH = '<密钥库路径>'
$env:TINYASR_KS_PASS = '<密钥库口令>'
$env:TINYASR_KEY_ALIAS = '<密钥别名，默认 tinyasr>'

# 一条命令跑完整发布门禁：页面补丁契约 → JVM 110 项 + 模型清单 → Chrome E2E → 构建 → 二次构建比对 → APK 校验
powershell -NoProfile -ExecutionPolicy Bypass -File tools\ci.ps1 -CheckRepro

# 或分步执行
python tools\test_web_patch.py
powershell -NoProfile -ExecutionPolicy Bypass -File tools\run-java-tests.ps1
python tools\e2e_web_test.py
powershell -NoProfile -ExecutionPolicy Bypass -File build-apk.ps1
python tools\check_apk.py --apk dist\TinyASR-Android-1.6.0.apk --root . --version-name 1.6.0 --version-code 13
```

- 产物为 `dist/TinyASR-Android-1.6.0.apk`；`-CheckRepro` 在同机同工具链同签名密钥下验证两次构建 5 个阶段与最终 APK 字节一致。
- `prepare_web_assets.py` 默认从本仓库同级的 `tinyasr/web` 读取上游页面（也可用 `--src/--out` 指定）；`ci.ps1` 默认从同级 `tinyasr/models` 取模型（`-ModelsDir` 可覆盖；无模型时 `-SkipE2e`）。页面补丁规则与契约测试需与上游版本同步维护，详见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。
- 签名密钥已移出仓库；请把密钥与口令保存在密码管理器或 CI Secret 中。构建脚本会把 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`CHANGES.md`、`PRIVACY.md`、`CHANGELOG.md` 同步进 APK 的 `assets/licenses/`。

## 项目文档

| 文档 | 内容 |
|---|---|
| [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) | 架构与源码结构、Web 补丁、模型下载与校验、下载通知实现、安全实现、发布门禁、完整限制与截图说明 |
| [CHANGELOG.md](CHANGELOG.md) | 全部版本更新日志（应用内“功能与更新 → 版本更新信息”可离线查看） |
| [PRIVACY.md](PRIVACY.md) | 隐私政策（本地处理、权限、数据、日志与删除） |
| [DEVICE-VALIDATION.md](DEVICE-VALIDATION.md) | 真机验证清单（47 项，当前均待实体设备执行） |
| [TEST-REPORT.md](TEST-REPORT.md) | 构建、自动化测试、模拟器验证记录与最终校验和（含历史版本） |
| [OPTIMIZATION-PLAN.md](OPTIMIZATION-PLAN.md) | 代码审计与实施状态台账、后续路线 |
| [CHANGES.md](CHANGES.md) | 对上游 Web 页面的修改说明（GPLv3 §5(a)） |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | 第三方组件、模型与数据许可通知 |
| [LICENSE](LICENSE) | GPL-3.0-or-later 许可文本 |

## 许可与声明

- 本项目及新增代码以 **GPL-3.0-or-later** 发布；上游 TinyASR 引擎、网页演示与模型适用 GPL-3.0-or-later（见 [LICENSE](LICENSE) 与上游仓库）。
- Silero VAD、Whisper-tiny encoder 为 MIT；YODAS v3 为 CC BY 3.0；完整署名与通知见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 本仓库包含生成当前 APK 的完整对应源码与构建脚本；若向他人分发 APK，请同时提供对应源码/源码获取方式以及本许可与通知文档。
- 本应用为**非官方**开源客户端，与 Telegram、dkaraush 及 TinyASR 上游作者无隶属、赞助或背书关系；未使用 Telegram 名称或 Logo。软件按 GPL 条款“按现状”提供，不附带任何担保。
