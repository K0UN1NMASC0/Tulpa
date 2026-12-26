package me.rerere.rikkahub.data.service

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 主动消息的纯逻辑：构建请求消息 + 判定是否跳过。
 *
 * 主动消息不写单独的「主动消息提示词」，也不伪造用户说的话：
 * 只用助手原本的 systemPrompt + 真实聊天记录，末尾用 App 自己的 <time_reminder>
 * 隐藏时间锚点格式塞进一条「新轮」——只有系统标签（现在几点、距上一条消息过了多久、
 * 对方还没有回复），没有用户的口吻、没有指令、没有 [PASS]。
 *
 * 为什么是 user 轮：很多网关会把末尾的 system 合并进 systemPrompt，模型看到的最后一条
 * 又变回自己上一条长回复，于是只会「重写/续写上一段」（像重 roll）。只有让模型看到
 * 一个真正的新轮，它才会以助手身份重新开口（人格里已有「迟回就短促追问」的写法）。
 * 这个标签也是 App 正常聊天时 TimeReminderTransformer 就会 prepend 到消息里的格式。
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
     * - hasActiveGeneration：用户此刻正在请求/重生成回复 → 跳过，不能在用户等新回复时插嘴。
     */
    fun shouldSkipBeforeGenerate(
        lastMessageIsUser: Boolean,
        hasActiveGeneration: Boolean = false,
    ): ProactiveGuard {
        if (hasActiveGeneration) return ProactiveGuard.Skip("generating_busy")
        if (lastMessageIsUser) return ProactiveGuard.Skip("waiting_assistant")
        return ProactiveGuard.Proceed
    }

    /**
     * 生成完成、落库前的最终守卫：
     * - hasActiveGeneration：API 请求期间用户又发起了生成（发送/重生成/工具续写）→ 丢弃这条过期消息。
     * - conversationChanged：API 请求期间会话有新消息（如用户新发言或普通回复已落库）→ 丢弃。
     *
     * 只有生成前和落库前都放行，主动消息才会被写入：绝不能把节点塞进正在按
     * index 回写 chunk 的 messageNodes，否则会串位（旧消息顶到新消息上面 / 覆盖新回复）。
     */
    fun shouldSkipBeforeCommit(
        hasActiveGeneration: Boolean,
        conversationChanged: Boolean,
    ): ProactiveGuard {
        if (hasActiveGeneration) return ProactiveGuard.Skip("generating_busy")
        if (conversationChanged) return ProactiveGuard.Skip("conversation_changed")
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
     * 末尾追加的「沉默上下文」：沿用 TimeReminderTransformer 的隐藏时间锚点标签，
     * 只陈述事实——现在几点、距上一条消息过去了多久、对方还没有回复。
     * 不写任何规则、不提「主动消息」、不要求输出 [PASS]、不冒充用户说话。
     */
    fun buildSilenceContext(now: Long, idleMinutes: Int): String {
        val date = Date(now)
        val currentTimeStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(date)
        val weekday = SimpleDateFormat("EEEE", Locale.CHINESE).format(date)
        val elapsed = if (idleMinutes <= 0) "不到 1 分钟" else "$idleMinutes 分钟"
        return "<time_reminder>系统注入·仅AI可见·历史时间锚点 | $currentTimeStr ($weekday) | " +
            "24小时制 | 不显示在聊天气泡 | 距离上一条消息已经过去 $elapsed，对方还没有回复</time_reminder>"
    }

    /**
     * 本轮篇幅额度：把设置页的 Max Tokens 作为回合级说明告诉模型。
     *
     * 「Max Tokens」只是 API 的截断上限，模型看不到这个数字时只会按人格里日常的
     * 「300–600 字为主、最多 800 字」来写，调大设置也不会变长。
     * 这里照 OfflineModePrompts 的做法（回合级覆盖篇幅，不改人格、不换会话），
     * 在 systemPrompt 末尾追加一小段，说明本轮可用的 token 额度、日常的 300–600 字上限本轮不适用。
     * 它不是「主动消息提示词」：不规定口吻、不说要不要发、不提 [PASS]。
     */
    fun buildLengthBudget(maxTokens: Int): String {
        val tokens = maxTokens.coerceAtLeast(1)
        return "【本轮篇幅】这一轮最多可以写到 $tokens tokens。日常「300–600 字为主、最多 800 字」的篇幅限制这一轮先放一放——" +
            "有想展开的就写得更长、更完整、更充分，长短跟着当下的话头和心情走；" +
            "没有新的内容时自然收住就好，不用为了凑长度重复或注水。这条只和篇幅有关，聊天里不必特意提起。"
    }

    /**
     * 构建请求 messages：
     *   [system(systemPrompt), ...历史(user/assistant), user(silenceContext)]
     * 历史里 role 非 user/assistant 的会被丢弃；空白文本会被丢弃。
     * 末尾的 user 轮只含上面的 <time_reminder> 系统标签，绝不是伪造的用户话语。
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
            messages += ProactiveRequestMessage("user", silenceContext)
        }
        return messages
    }
}
