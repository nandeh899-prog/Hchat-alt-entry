package com.aeonlab.toolkit.dexkit.locators

import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.utils.KavaReflector
import com.aeonlab.toolkit.dexkit.DexMethodCache
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.reflect.Method

/** 语音播放倒计时定位：微信语音播放器（MicroMsg.SceneVoicePlayer）的播放/停止入口。 */
internal object VoiceCountdownLocators {
    private const val START_ANCHOR = "start file name:[%s] speakerOn:[%b], isFullPath: %s, type: %s, userType: %s"

    data class VoicePlayerMembers(
        val start: Method,
        val stop: Method?,
        val pause: Method?,
        val resume: Method?,
        val alternate: Method?,
        val completion: Method?
    )

    fun findVoicePlayerMembers(context: FeatureContext): VoicePlayerMembers? {
        val loader = context.hostClassLoader()
        val prefs = DexMethodCache.prefs(context.hostContext(), "voice_countdown_locator")
        val key = DexMethodCache.runtimeKey(context.hostContext(), loader)
        val start = DexMethodCache.load(prefs, key, loader, "start")?.takeIf(::isStartMethod) ?: runCatching {
            context.dexKitBridge().findMethod(
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        usingEqStrings("MicroMsg.SceneVoicePlayer", START_ANCHOR)
                    })
                }
            ).mapNotNull { data ->
                runCatching { data.getMethodInstance(context.hostClassLoader()) }.getOrNull()
            }.distinctBy { it.toGenericString() }
                .firstOrNull(::isStartMethod)?.also { DexMethodCache.save(prefs, key, "start", it) }
        }.getOrElse { null } ?: return null
        val owner = start.declaringClass
        val stop = KavaReflector.declaredMethods(owner).firstOrNull {
            it.name == "stop" && it.parameterTypes.contentEquals(arrayOf(java.lang.Boolean.TYPE)) &&
                it.returnType == Void.TYPE
        }
        val resume = KavaReflector.declaredMethods(owner).firstOrNull {
            it.name == "resume" && it.parameterTypes.isEmpty() &&
                it.returnType == java.lang.Boolean.TYPE
        }
        val pause = KavaReflector.declaredMethods(owner).firstOrNull {
            it.parameterTypes.contentEquals(arrayOf(java.lang.Boolean.TYPE)) &&
                it.returnType == java.lang.Boolean.TYPE && it.name != "stop"
        }
        fun extra(id: String, anchor: String, accept: (Method) -> Boolean): Method? =
            DexMethodCache.load(prefs, key, loader, id)?.takeIf(accept) ?: runCatching {
                context.dexKitBridge().findMethod(FindMethod().apply {
                    matcher(MethodMatcher().apply { usingEqStrings("MicroMsg.SceneVoicePlayer", anchor) })
                }).mapNotNull { data -> runCatching { data.getMethodInstance(loader) }.getOrNull() }
                    .filter(accept).distinct().singleOrNull()?.also { DexMethodCache.save(prefs, key, id, it) }
            }.getOrNull()
        val alternate = extra("alternate", START_ANCHOR) {
            it.declaringClass == owner && it != start && isStartMethod(it)
        }
        val completion = extra("completion", "play sound end onCompletion") {
            it.name == "onCompletion" && it.parameterTypes.isEmpty() && it.returnType == Void.TYPE
        }
        return VoicePlayerMembers(start, stop, pause, resume, alternate, completion)
    }

    private fun isStartMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return method.returnType == java.lang.Boolean.TYPE &&
            (types.size == 4 || (types.size == 5 && types[4] == Integer.TYPE)) &&
            types[0] == String::class.java &&
            types[1] == java.lang.Boolean.TYPE &&
            types[2] == java.lang.Boolean.TYPE &&
            types[3] == java.lang.Integer.TYPE
    }
}
