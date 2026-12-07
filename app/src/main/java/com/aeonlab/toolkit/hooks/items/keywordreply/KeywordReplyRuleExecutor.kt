package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONObject
import java.util.Properties
import kotlin.random.Random

/** 多内容执行顺序与取消边界；网络准备/微信发送由同一宿主适配器完成。 */
internal class KeywordReplyRuleExecutor(
    private val sendOne: (String, String, () -> Boolean) -> Boolean,
    private val error: (Throwable) -> Unit,
    private val wait: (Long, () -> Boolean) -> Boolean = { duration, valid ->
        val start = System.nanoTime()
        val deadline = duration.coerceIn(0, 600000L) * 1_000_000L
        while (valid() && System.nanoTime() - start < deadline && !Thread.currentThread().isInterrupted) {
            Thread.sleep(minOf(50L, ((deadline - (System.nanoTime() - start)) / 1_000_000L).coerceAtLeast(1L)))
        }
        valid() && !Thread.currentThread().isInterrupted
    },
    private val chooseDelay: (LongRange) -> Long = { if (it.first == it.last) it.first else Random.nextLong(it.first, it.last + 1L) }
) {
    fun execute(rule: JSONObject, config: Properties, input: KeywordReplyPolicy.Input, valid: () -> Boolean): Boolean {
        if (!valid()) return false
        val delay = chooseDelay(KeywordReplyPolicy.delayRange(config))
        if (delay > 0L && !waitSafely(delay, valid)) return false
        val steps = rule.getJSONArray("steps")
        var sent = false
        var attempted = false
        for (index in 0 until steps.length()) {
            val step = steps.getJSONObject(index)
            if (!step.optBoolean("enabled", true)) continue
            if (attempted && !waitSafely(300L, valid)) break
            if (!valid()) break
            attempted = true
            try {
                val type = step.getString("legacyType")
                val content = step.optString("content", "")
                val value = if (type == "text") formatText(content, config, input) else content
                sent = sendOne(type, value, valid) || sent
            } catch (failure: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            } catch (failure: Exception) { error(failure) }
        }
        // 先前已经成功的发送仍返回 true，使调度器正确记账。
        return sent
    }

    private fun waitSafely(duration: Long, valid: () -> Boolean): Boolean = try {
        wait(duration, valid)
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }

    companion object {
        fun formatText(text: String, config: Properties, input: KeywordReplyPolicy.Input): String {
            var output = text
            if (config.getProperty("kr_sign_enable").equals("true", true)) {
                config.getProperty("kr_sign", "").takeIf(String::isNotEmpty)?.let { output += "\n$it" }
            }
            if (input.group && config.getProperty("kr_auto_at").equals("true", true)) {
                require(input.sender.isNotBlank() && !input.sender.contains(']')) { "无效艾特目标" }
                output = "[AtWx=${input.sender}] $output"
            }
            return output
        }
    }
}
