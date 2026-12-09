package com.aeonlab.toolkit.ui.miuix

import androidx.compose.runtime.Composable
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel

/** 识图、表情与女声：都依赖机器人链路，未开启机器人时由父页整体隐藏。 */
@Composable
internal fun KeywordReplyVisionSettingsRows(model: KeywordReplySettingsModel, onChanged: () -> Unit) {
    SwitchRow(model.rawBool("rai_vision_enabled"), "识图", "保存近期图片，后续提问时结合图片回答") {
        model.setRawBool("rai_vision_enabled", it); onChanged()
    }
    if (model.rawBool("rai_vision_enabled")) {
        InsetDivider()
        InputRow("识图 API Key", "视觉模型密钥", model.rawString("rai_vision_api_key")) {
            model.setRaw("rai_vision_api_key", it); onChanged()
        }
        InsetDivider()
        InputRow("识图接口地址", "留空使用智谱默认地址", model.rawString("rai_vision_api_url")) {
            model.setRaw("rai_vision_api_url", it); onChanged()
        }
        InsetDivider()
        InputRow("识图模型", "留空使用 glm-4v-flash", model.rawString("rai_vision_model")) {
            model.setRaw("rai_vision_model", it); onChanged()
        }
        InsetDivider()
        InputRow("识图提示词", "留空使用默认描述提示", model.rawString("rai_vision_prompt")) {
            model.setRaw("rai_vision_prompt", it); onChanged()
        }
        InsetDivider()
        InputRow("识图触发词", "逗号分隔，命中才识别", model.rawString("rai_vision_keyword")) {
            model.setRaw("rai_vision_keyword", it); onChanged()
        }
    }
}

@Composable
internal fun KeywordReplyEmojiSettingsRows(model: KeywordReplySettingsModel, onChanged: () -> Unit) {
    InsetDivider()
    SwitchRow(model.rawBool("rai_enable_emoji_plugin"), "表情插件", "回答前按情绪概率补发表情") {
        model.setRawBool("rai_enable_emoji_plugin", it); onChanged()
    }
    if (model.rawBool("rai_enable_emoji_plugin")) {
        InsetDivider()
        InputRow("表情触发概率", "0 至 100", model.rawString("rai_emoji_probability", "30")) {
            model.setRaw("rai_emoji_probability", it); onChanged()
        }
        InsetDivider()
        SwitchRow(model.rawBool("rai_emoji_wx_native"), "优先发送微信表情", "关闭时只发送表情图片") {
            model.setRawBool("rai_emoji_wx_native", it); onChanged()
        }
    }
}

@Composable
internal fun KeywordReplyGirlSettingsRows(model: KeywordReplySettingsModel, onChanged: () -> Unit) {
    InsetDivider()
    SwitchRow(model.rawBool("rai_enable_girlfc_plugin"), "女声翻唱点歌", "语音点歌时按触发词改用女声翻唱") {
        model.setRawBool("rai_enable_girlfc_plugin", it); onChanged()
    }
    if (model.rawBool("rai_enable_girlfc_plugin")) {
        InsetDivider()
        InputRow("女声触发词", "逗号分隔，例如 女声,女生,女版,翻唱", model.rawString("rai_girlfc_trigger")) {
            model.setRaw("rai_girlfc_trigger", it); onChanged()
        }
        InsetDivider()
        SwitchRow(model.rawBool("rai_girlfc_default"), "默认使用女声", "未命中触发词也优先女声翻唱") {
            model.setRawBool("rai_girlfc_default", it); onChanged()
        }
    }
}