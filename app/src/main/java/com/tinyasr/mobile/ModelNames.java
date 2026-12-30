// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 TinyASR Android contributors
package com.tinyasr.mobile;

/**
 * v1.8.1: user-facing display names for the allowed model/component files. The Chinese source
 * literals are translated through UiText so the download manager, cache list and download
 * notification follow the selected UI language. Unknown files fall back to their raw name.
 */
final class ModelNames {
    private ModelNames() { }

    static String label(String file) {
        if (file == null) return "";
        switch (file) {
            case "am.tzf.gz": return UiText.t("阿姆哈拉语");
            case "ar.tzf.gz": return UiText.t("阿拉伯语（标准语 + 11 种方言）");
            case "be.tzf.gz": return UiText.t("白俄罗斯语");
            case "bg-sr-hr-bs-sl-mk.tzf.gz": return UiText.t("保加利亚语 / 塞尔维亚语 / 克罗地亚语 / 波斯尼亚语 / 斯洛文尼亚语 / 马其顿语");
            case "bn.tzf.gz": return UiText.t("孟加拉语");
            case "el.tzf.gz": return UiText.t("希腊语");
            case "en-es-it-pt.tzf.gz": return UiText.t("西班牙语 / 意大利语 / 葡萄牙语");
            case "en-fa.tzf.gz": return UiText.t("英语 / 波斯语");
            case "en-km.tzf.gz": return UiText.t("高棉语（含英语）");
            case "en-ru-uk.tzf.gz": return UiText.t("英语 / 俄语 / 乌克兰语");
            case "fa.tzf.gz": return UiText.t("波斯语");
            case "fr-de.tzf.gz": return UiText.t("法语 / 德语");
            case "gu-bn-pa-si-or-as.tzf.gz": return UiText.t("古吉拉特语 / 孟加拉语 / 旁遮普语 / 僧伽罗语 / 奥里亚语 / 阿萨姆语");
            case "he.tzf.gz": return UiText.t("希伯来语");
            case "hi-mr-ur.tzf.gz": return UiText.t("印地语 / 马拉地语 / 乌尔都语");
            case "hu-fi-et.tzf.gz": return UiText.t("匈牙利语 / 芬兰语 / 爱沙尼亚语");
            case "id-ms.tzf.gz": return UiText.t("印度尼西亚语 / 马来语");
            case "ja.tzf.gz": return UiText.t("日语（标准 / 平假名 / 片假名）");
            case "ka-hy.tzf.gz": return UiText.t("格鲁吉亚语 / 亚美尼亚语");
            case "kk-ky.tzf.gz": return UiText.t("哈萨克语 / 吉尔吉斯语");
            case "ko.tzf.gz": return UiText.t("韩语");
            case "ku.tzf.gz": return UiText.t("库尔德语（库尔曼吉 / 索拉尼）");
            case "lt-lv.tzf.gz": return UiText.t("立陶宛语 / 拉脱维亚语");
            case "mn.tzf.gz": return UiText.t("蒙古语");
            case "my.tzf.gz": return UiText.t("缅甸语");
            case "nl-sv-no-da-is-af.tzf.gz": return UiText.t("荷兰语 / 瑞典语 / 挪威语 / 丹麦语 / 冰岛语 / 南非荷兰语");
            case "pl-cs-sk.tzf.gz": return UiText.t("波兰语 / 捷克语 / 斯洛伐克语");
            case "ro-sq.tzf.gz": return UiText.t("罗马尼亚语 / 阿尔巴尼亚语");
            case "silero_vad.onnx.gz": return UiText.t("Silero VAD（语音活动检测）");
            case "ta-te-kn-ml.tzf.gz": return UiText.t("泰米尔语 / 泰卢固语 / 卡纳达语 / 马拉雅拉姆语");
            case "tg.tzf.gz": return UiText.t("塔吉克语");
            case "th-lo.tzf.gz": return UiText.t("泰语 / 老挝语");
            case "tinylid.bin.gz": return UiText.t("语种检测器（tinylid）");
            case "tinypar.tpar.gz": return UiText.t("标点模型（tinypar）");
            case "tk.tzf.gz": return UiText.t("土库曼语");
            case "tr-az.tzf.gz": return UiText.t("土耳其语 / 阿塞拜疆语");
            case "tt-ba.tzf.gz": return UiText.t("鞑靼语 / 巴什基尔语");
            case "uz.tzf.gz": return UiText.t("乌兹别克语");
            case "vi.tzf.gz": return UiText.t("越南语");
            case "yue.tzf.gz": return UiText.t("粤语");
            case "zh.tzf.gz": return UiText.t("中文（简体 / 繁体）");
            default: return file;
        }
    }
}
