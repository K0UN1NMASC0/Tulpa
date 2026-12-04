package me.rerere.rikkahub.data.ai.prompts

internal val DEFAULT_COMPRESS_PROMPT = """
    You are a conversation compression assistant. Compress the following conversation into a concise summary.

    Requirements:
    1. Preserve key facts, decisions, and important context that would be needed to continue the conversation
    2. Keep the summary in the same language as the original conversation
    3. Target approximately {target_tokens} tokens
    4. Output the summary directly without any explanations or meta-commentary
    5. Format the summary as context information that can be used to continue the conversation
    6. Use {locale} language
    7. Start the output with a clear indicator that this is a summary (e.g., "[Summary of previous conversation]" or equivalent in the target language)
    8. Organize the summary strictly in chronological order. Use a clear date header (e.g., "2026/11/28（周六）") for each calendar day
    9. CRITICAL: each calendar date MUST appear at most ONCE. Never output duplicate date headers. Merge all events from the same day under one header
    10. Each message is prefixed with a [YYYY-MM-DD HH:MM] timestamp — use these to determine the correct date for each event

    {additional_context}

    <conversation>
    {content}
    </conversation>
""".trimIndent()
