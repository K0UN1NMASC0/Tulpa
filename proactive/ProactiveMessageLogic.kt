package me.rerere.rikkahub.data.service

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 主动消息的纯逻辑：构建请求消息 + 判定是否跳过。
 *
 * 主动消息不写单独的「主动消息提示词」，也不伪造 role:user 的临时消息：
 * 只用助手原本的 systemPrompt + 真实聊天记录，末尾追加一条只陈述事实的沉默上下文
 * （现在几点、距上一条消息过了多久、对方还没有回复），让模型按自己的人格自然接话。
 */
data class ProactiveHistoryItem(val role: String, val text: String)

data class ProactiveRequestMessage(val role: String, val content: String)

object ProactiveMessageLogic {

    /** 生成前的跳过判定结果。 */
    sealed class ProactiveGuard {
        data class Skip(val reason: String) : ProactiveGuard()
        object Proceed : ProactiveGuard()
    }

    /**
     * 生成前的纯守卫，决定本次主动巡检是否应该跳过：
     * - lastMessageIsUser：会话最后一条是用户消息（尚未被回复）→ 跳过，等普通回复先完成。
     * - 最后一条是助手自己的回复（用户还没回）→ 放行，让助手按人格自然追问。
     */
    fun shouldSkipBeforeGenerate(lastMessageIsUser: Boolean): ProactiveGuard {
        if (lastMessageIsUser) return ProactiveGuard.Skip("waiting_assistant")
        return ProactiveGuard.Proceed
    }

    /** 判定模型回复是否为「跳过」。跳过是内部控制信号，不应成为聊天内容。 */
    fun isPass(reply: String?): Boolean {
        if (reply.isNullOrBlank()) return true
        // 先剥掉可能夹带的 reasoning/think 标签，只对正文做判定。
        val stripped = reply
            .replace(Regex("""<\s*(?:think|thinking)\b[^>]*>[\s\S]*?<\s*/\s*(?:think|thinking)\s*>""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (stripped.isBlank()) return true
        // 显式的 [PASS] 控制令牌：无论出现在哪里都算跳过。
        if (stripped.contains("[PASS]", ignoreCase = true)) return true
        // 去掉包裹符号后整段就只剩 PASS，也算跳过。
        val bare = stripped.trim('[', ']', '(', ')', '（', '）', '「', '」', '【', '】', ' ', '\t', '\r', '\n', '。', '.', '！', '!', '，', ',', '；', ';')
        return bare.equals("PASS", ignoreCase = true)
    }

    /**
     * 末尾追加的「沉默上下文」：只陈述事实——现在几点、距上一条消息过去了多久、
     * 对方还没有回复。不写任何规则、不提「主动消息」、不要求输出 [PASS]。
     */
    fun buildSilenceContext(now: Long, idleMinutes: Int): String {
        val currentTimeStr = SimpleDateFormat("yyyy年MM月dd日 HH:mm EEEE", Locale.CHINESE).format(Date(now))
        val elapsed = if (idleMinutes <= 0) "不到 1 分钟" else "$idleMinutes 分钟"
        return "<time_reminder>现在时间：$currentTimeStr。距离上一条消息已经过去 $elapsed，对方还没有回复。</time_reminder>"
    }

    /**
     * 构建请求 messages：
     *   [system(systemPrompt), ...历史(user/assistant), system(silenceContext)]
     * 历史里 role 非 user/assistant 的会被丢弃；空白文本会被丢弃。
     * 返回列表里绝不存在 role:user 的临时触发消息。
     */
    fun buildMessages(
        systemPrompt: String,
        history: List<ProactiveHistoryItem>,
        silenceContext: String,
    ): List<ProactiveRequestMessage> {
        val messages = mutableListOf<ProactiveRequestMessage>()
        messages += ProactiveRequestMessage("system", systemPrompt)
        for (item in history) {
            if (item.role != "user" && item.role != "assistant") continue
            val text = item.text.trim()
            if (text.isBlank()) continue
            messages += ProactiveRequestMessage(item.role, text)
        }
        if (silenceContext.isNotBlank()) {
            messages += ProactiveRequestMessage("system", silenceContext)
        }
        return messages
    }
}
