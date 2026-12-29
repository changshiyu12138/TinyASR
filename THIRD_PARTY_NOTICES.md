# 第三方组件与许可通知（THIRD-PARTY NOTICES）

本应用（TinyASR 语音转写 Android 版）是 **非官方** 的 GPL-3.0-or-later 衍生作品，基于 dkaraush/tinyasr。以下列出分发内容涉及的第三方组件、数据与许可；完整许可证文本亦随应用提供。

## 1. TinyASR 引擎、模型与 Web 演示页

- 项目：tinyasr（https://github.com/dkaraush/tinyasr），本次基于提交 `39021c5`（main，2026-12-23 前）
- 模型：TelegramMessenger/TinyASR（https://huggingface.co/TelegramMessenger/TinyASR），固定 revision `fd84d0d9d53869464859e521b7e783ddae89f056`
- 许可：**GNU General Public License v3.0 or later（GPL-3.0-or-later）**；库代码与 `models/` 模型文件均适用
- 版权：归上游 tinyasr 作者及贡献者所有
- 本应用打包了上游未修改的 `tinyasr.wasm`、`tinyasr-relaxed.wasm`（由上游 `web/` 目录提供），并基于上游 `web/index.html` 生成了修改版页面（详见 `CHANGES.md`）
- 上游完整许可文本见 `tinyasr-LICENSE.txt`；上游 README 见 `tinyasr-README.md`

## 2. Silero VAD

- 组件：语音活动检测（VAD）模型 `silero_vad.onnx`（在应用内通过 WebAssembly 引擎加载）
- 项目：https://github.com/snakers4/silero-vad
- 许可：**MIT License**
- 版权：Copyright (c) Silero Team

## 3. OpenAI Whisper（Whisper-tiny encoder）

- 用途：上游 `tinylid` 语种识别模型基于 4-bit 量化的 Whisper-tiny encoder（据上游 README 及源码说明）
- 项目：https://github.com/openai/whisper
- 许可：**MIT License**
- 版权：Copyright (c) 2022 OpenAI

### MIT License（适用于 Silero VAD 与 OpenAI Whisper）

```
MIT License

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## 4. YODAS v3 训练数据（署名）

- 数据集：YODAS v3（https://huggingface.co/datasets/espnet/yodas3），由 ESPnet 维护
- 许可：**Creative Commons Attribution 3.0（CC BY 3.0）** — https://creativecommons.org/licenses/by/3.0/
- 说明：据上游 README，TinyASR 模型主要使用 YODAS v3（以 Creative Commons 许可发布的 YouTube 音频语料）训练；上游提示逐来源署名信息见数据集卡片。本应用未对训练数据做修改，仅分发上游模型，并按上游要求保留署名。
- 版权/署名：ESPnet / YODAS v3 贡献者

## 5. 其他上游署名

- 乌兹别克语（Uzbek）模型：与 kotib.ai（https://kotib.ai/）合作训练；数据集采集与基准测试由 kotib.ai 参与贡献（据上游 README）。
- 其他语言模型与数据来源的归属以上游 README 和 Hugging Face 模型卡为准。

## 6. 系统组件与未打包内容

- 应用依赖设备系统提供的 Android System WebView / Chromium 运行 WebAssembly 页面；该组件不随本 APK 分发，受其自身开源许可（BSD 等）约束。
- 本应用未集成任何第三方广告、统计、分析或登录 SDK。
- 应用图标与原生壳代码为本项目原创（以 GPL-3.0-or-later 发布）。
- 早期测试目录中的 TTS 音频样例已从仓库移除；E2E 测试如需合成语音，由运行环境在本地临时生成，不随应用或源码分发。

## 7. 如何获取对应源码与更多许可信息

- 上游 tinyasr：https://github.com/dkaraush/tinyasr（提交 `39021c5`，含引擎、Web 演示页、构建脚本与模型导出说明）
- 上游模型：https://huggingface.co/TelegramMessenger/TinyASR（revision `fd84d0d9d53869464859e521b7e783ddae89f056`）
- 本应用源码与构建脚本位于项目目录（`app/src/main`、`tools/`、`build-apk.ps1`），并在与 APK 一并分发时提供。任何再分发本 APK 的行为也应遵守上述 GPL-3.0-or-later、MIT 与 CC BY 3.0 的条款。
