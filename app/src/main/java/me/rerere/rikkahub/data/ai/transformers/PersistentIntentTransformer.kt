package me.rerere.rikkahub.data.ai.transformers

import android.util.Log
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.intent.PersistentIntentEngine

private const val TAG = "PersistentIntentTransformer"

/**
 * 把挂念系统当前可见的核心/后台挂念追加到 SYSTEM 消息末尾。
 *
 * 只改本次推理用的消息副本，不写回会话；sessionId 默认取 assistantId，
 * 与 intent_tool 创建私人挂念时使用的 sessionId 保持一致。
 * 总开关关闭时完全不读取、不注入。
 */
class PersistentIntentTransformer(
    private val intentEngine: PersistentIntentEngine,
    private val sessionIdProvider: (TransformerContext) -> String = { it.assistant.id.toString() },
    private val now: () -> Long = { System.currentTimeMillis() },
) : InputMessageTransformer {

    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        if (!ctx.settings.intentEnabled) return messages

        val systemIndex = messages.indexOfFirst { it.role == MessageRole.SYSTEM }
        if (systemIndex < 0) return messages

        val lastUserText = messages.lastOrNull { it.role == MessageRole.USER }
            ?.parts
            ?.filterIsInstance<UIMessagePart.Text>()
            ?.joinToString("\n") { it.text }
            .orEmpty()

        val injection = try {
            intentEngine.buildPromptContext(
                sessionId = sessionIdProvider(ctx),
                latestUserMessage = lastUserText,
                at = now(),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Build persistent intent context failed: ${e.message}")
            return messages
        }
        if (injection.isBlank()) return messages

        Log.d(TAG, "Injecting <persistent_intents> into SYSTEM (${injection.length} chars)")
        val system = messages[systemIndex]
        return messages.toMutableList().also { updated ->
            updated[systemIndex] = system.copy(
                parts = system.parts + UIMessagePart.Text("\n\n$injection")
            )
        }
    }
}
