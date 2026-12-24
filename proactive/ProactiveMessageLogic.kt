package me.rerere.rikkahub.data.service

/**
 * 主动消息的纯逻辑：构建请求消息 + 判定是否跳过（PASS）。
 *
 * 关键点：触发巡检的指令放在 system 角色里，绝不伪造一条 role:user 的临时消息，
 * 避免模型把「请决定是否发消息」当成用户真实提问，从而重答上一条回复或回答元问题。
 */
data class ProactiveHistoryItem(val role: String, val text: String)

data class ProactiveRequestMessage(val role: String, val content: String)

object ProactiveMessageLogic {

    /** 作为最后一条 system 消息追加的触发指令，明确说明这是内部巡检、不是用户发言。 */
    const val TRIGGER_INSTRUCTION = """[系统内部触发 —— 这不是用户发来的消息]
现在是一次后台主动消息巡检。请决定现在是否要主动给用户发一条消息（这是你自己想说的话，不是在回应用户）：
- 想发：直接输出你想主动说的话。不要回应用户上一条消息，不要复述或改写你之前发过的内容，不要提及定时触发。
- 不想发（没话说 / 用户刚说去睡觉且不到5小时 / 用户最后一条消息还没被你回复 / 用户正在忙）：只输出 [PASS]。
特别规则（优先级最高）：
1. 如果历史里最后一条是 user 消息，说明用户刚说的话还没被你回复，此时只能输出 [PASS]。
2. 如果历史里最后一条是你（assistant）的回复，说明用户最近的话已经回过了；现在要发的话，只能是一句与那条已回复内容无关的全新主动消息，绝不允许重新解释、回应或续写用户最近那条消息。
注意：[PASS] 是内部跳过信号，不是要说给用户听的话。只有决定「不发送」时才输出它，并且只输出这一个词，不要带任何解释。"""

    /** 生成前的跳过判定结果。 */
    sealed class ProactiveGuard {
        data class Skip(val reason: String) : ProactiveGuard()
        object Proceed : ProactiveGuard()
    }

    /**
     * 生成前的纯守卫，决定本次主动巡检是否应该跳过：
     * - lastMessageIsUser：会话最后一条是用户消息（尚未被回复）→ 一律跳过。
     * - mode == "IDLE" && sourceSettled：源用户消息之后已存在普通 assistant 回复，
     *   此时 IDLE 的「接续话题」会把历史结尾的「用户→回复」重新解释成待回复，必须跳过；
     *   FREE（自由开新话题）不受影响，功能仍然可用。
     */
    fun shouldSkipBeforeGenerate(
        lastMessageIsUser: Boolean,
        mode: String,
        sourceSettled: Boolean,
    ): ProactiveGuard {
        if (lastMessageIsUser) return ProactiveGuard.Skip("waiting_assistant")
        if (mode == "IDLE" && sourceSettled) return ProactiveGuard.Skip("idle_source_handled")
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
     * 构建请求 messages：
     *   [system(systemPrompt), ...历史(user/assistant), system(TRIGGER_INSTRUCTION)]
     * 历史里 role 非 user/assistant 的会被丢弃；空白文本会被丢弃。
     * 返回列表里绝不存在 role:user 的临时触发消息。
     */
    fun buildMessages(
        systemPrompt: String,
        history: List<ProactiveHistoryItem>,
    ): List<ProactiveRequestMessage> {
        val messages = mutableListOf<ProactiveRequestMessage>()
        messages += ProactiveRequestMessage("system", systemPrompt)
        for (item in history) {
            if (item.role != "user" && item.role != "assistant") continue
            val text = item.text.trim()
            if (text.isBlank()) continue
            messages += ProactiveRequestMessage(item.role, text)
        }
        messages += ProactiveRequestMessage("system", TRIGGER_INSTRUCTION)
        return messages
    }
}
