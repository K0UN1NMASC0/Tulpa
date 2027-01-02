package me.rerere.rikkahub.utils

/**
 * 把一条 AI 回复按模型自己写的自然换行分成多个短气泡（纯逻辑，可单测）。
 *
 * 只把自然换行当边界；围栏代码块、Markdown 表格、列表/引用/标题这类
 * 多行结构保持在同一段里，避免把结构切坏。译文会和原文按行对齐：
 * 行数对得上时每个气泡各自带一行译文，对不上时整条回复保持一个气泡，
 * 避免把一份整段译文重复塞给每个气泡。
 *
 * 没有额外的译文字段时，也认得 KK 自己写的「原文一行 + 紧挨着的译文一行」：
 * 两行装进同一个气泡；隔了空行就不配，旁白和表情包各自保持独立。
 * 几段日文后共用一整块「多行译文」时按行配对，行数对不上就整块留在同一个气泡。
 */
object BubbleSplit {

    /** 旧版分隔符：历史消息里可能还留着，展示时当换行处理。 */
    const val LEGACY_SEPARATOR = "【分】"

    data class Segment(
        val original: String,
        val translation: String? = null,
    )

    /**
     * 找出不该被拆开的区间（闭区间）：围栏代码块、Markdown 表格，
     * 以及连续出现的列表 / 引用 / 标题行。
     */
    private fun findProtectedRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()

        // 围栏代码块 ``` ... ```（流式时还没闭合的话，一直保护到末尾）
        var index = 0
        while (true) {
            val start = text.indexOf("```", index)
            if (start < 0) break
            val closing = text.indexOf("```", start + 3)
            val endInclusive = if (closing < 0) text.length - 1 else closing + 2
            ranges.add(start..endInclusive)
            if (closing < 0) break
            index = endInclusive + 1
        }

        val lines = text.lines()

        // Markdown 表格：连续以 | 开头的行
        var offset = 0
        var tableStart = -1
        var tableEnd = -1
        for (line in lines) {
            if (line.trimStart().startsWith("|")) {
                if (tableStart < 0) tableStart = offset
                tableEnd = offset + line.length - 1
            } else if (tableStart >= 0) {
                ranges.add(tableStart..tableEnd)
                tableStart = -1
            }
            offset += line.length + 1
        }
        if (tableStart >= 0) ranges.add(tableStart..tableEnd)

        // 列表 / 引用 / 标题等结构化行：连续时整块保护
        offset = 0
        var blockStart = -1
        var blockEnd = -1
        for (line in lines) {
            val trimmed = line.trimStart()
            val isStructured = trimmed.startsWith("- ") || trimmed.startsWith("* ") ||
                trimmed.startsWith("+ ") || trimmed.startsWith("> ") ||
                trimmed.startsWith("#") || STRUCTURED_NUMBER.matches(trimmed)
            if (isStructured) {
                if (blockStart < 0) blockStart = offset
                blockEnd = offset + line.length - 1
            } else if (blockStart >= 0 && trimmed.isNotEmpty()) {
                ranges.add(blockStart..blockEnd)
                blockStart = -1
            }
            offset += line.length + 1
        }
        if (blockStart >= 0) ranges.add(blockStart..blockEnd)

        return ranges
    }

    private val STRUCTURED_NUMBER = Regex("^\\d+[.)]\\s.*")

    private data class LineUnit(
        val text: String,
        val blankBefore: Boolean,
        val protectedBlock: Boolean,
    )

    /** 与 splitLines 相同的切法，但保留「前面是否隔了空行」和是否属于保护块，供内联译文配对。 */
    private fun lineUnits(normalized: String): List<LineUnit> {
        val protectedRanges = findProtectedRanges(normalized)
        fun isProtected(position: Int) = protectedRanges.any { position in it }

        val units = mutableListOf<LineUnit>()
        val current = StringBuilder()
        var currentProtected = false
        var blankBefore = false
        fun flush() {
            val line = current.toString().trim('\r').trim()
            if (line.isNotEmpty()) {
                units.add(LineUnit(text = line, blankBefore = blankBefore, protectedBlock = currentProtected))
                blankBefore = false
            } else if (units.isNotEmpty()) {
                blankBefore = true
            }
            current.clear()
            currentProtected = false
        }

        for (position in normalized.indices) {
            val char = normalized[position]
            if (char == '\n' && !isProtected(position)) {
                flush()
            } else {
                if (isProtected(position)) currentProtected = true
                current.append(char)
            }
        }
        flush()
        return units
    }

    /** 按自然换行切成短气泡，代码块/表格/列表内部不切。 */
    fun splitLines(text: String): List<String> {
        if (text.isBlank()) return listOf(text)

        val normalized = text.replace(LEGACY_SEPARATOR, "\n")
        val result = lineUnits(normalized).map { it.text }

        return if (result.size <= 1) listOf(normalized.trim()) else result
    }

    private fun isKana(c: Char): Boolean =
        c in '\u3040'..'\u30ff' || c in '\uff66'..'\uff9d'

    private fun isHan(c: Char): Boolean =
        c in '\u4e00'..'\u9fff' || c in '\u3400'..'\u4dbf'

    private fun scriptCounts(text: String): Pair<Int, Int> {
        var kana = 0
        var han = 0
        for (c in text) {
            if (isKana(c)) kana++ else if (isHan(c)) han++
        }
        return kana to han
    }

    // 不必懂日语：假名占比高的基本是日文原文；中文译文里偶尔夹一句『兄さん』，
    // 那点假名占比很低，仍然是中文行。用占比而不是「有没有假名」来防误配。
    private fun looksLikeJapanese(text: String): Boolean {
        val (kana, han) = scriptCounts(StickerTags.stripAll(text))
        val total = kana + han
        // 短句里一个假名配两个汉字很常见（如「大好き。」），所以门槛不能太高；
        // 中文译文偶尔引用的日文称呼假名占比仍远低于这个比例。
        return kana > 0 && kana * 4 >= total
    }

    private fun looksLikeChinese(text: String): Boolean {
        val (kana, han) = scriptCounts(StickerTags.stripAll(text))
        val total = kana + han
        return han > 0 && kana * 4 < total
    }

    /**
     * 线下模式里的旁白：没有配对译文的独立中文叙述段。
     *
     * 对白要么是日文原文（带译文），要么是带引号的中文译文；不带译文、也不以引号开头的
     * 中文段落才是场景/动作旁白。只用于区分线下样式，不改变已有分条规则。
     */
    fun isNarrationSegment(segment: Segment): Boolean {
        if (!segment.translation.isNullOrBlank()) return false
        val text = StickerTags.stripAll(segment.original).trim()
        if (text.isEmpty()) return false
        if (text.startsWith("「") || text.startsWith("『") || text.startsWith("“") || text.startsWith("\"")) {
            return false
        }
        return looksLikeChinese(text)
    }

    /** 从一段日文的第一行开始，找出连续日文段落的最后一行（日文行之间可以隔空行）。 */
    private fun japaneseRunEnd(units: List<LineUnit>, start: Int): Int {
        var end = start
        while (end + 1 < units.size) {
            val next = units[end + 1]
            if (next.protectedBlock || !looksLikeJapanese(next.text)) break
            end++
        }
        return end
    }

    /**
     * 模型偶尔会把好几段日文的译文合成一块「…」放在整段日文后面。紧邻日文段、
     * 以「开头的连续中文「」块要算作同一份译文，不能只把第一行配给最后一句日文。
     * 返回译文块结束下标；不是紧邻的带「」译文块返回 null（仍走逐行配对）。
     */
    private fun quotedTranslationEnd(units: List<LineUnit>, start: Int, maxLines: Int): Int? {
        val first = units.getOrNull(start) ?: return null
        if (first.blankBefore || first.protectedBlock || !looksLikeChinese(first.text)) return null
        if (!first.text.startsWith("「")) return null

        var end = -1
        var consumed = 0
        var cursor = start
        while (cursor < units.size && consumed < maxLines) {
            val head = units[cursor]
            if (head.protectedBlock || !looksLikeChinese(head.text) || !head.text.startsWith("「")) break
            var closing = cursor
            while (closing < units.size) {
                val line = units[closing]
                if (line.protectedBlock || !looksLikeChinese(line.text)) return end.takeIf { it >= 0 }
                if (line.text.contains("」")) break
                closing++
            }
            if (closing >= units.size) break
            end = closing
            consumed += closing - cursor + 1
            cursor = closing + 1
        }
        return end.takeIf { it >= 0 }
    }

    /**
     * KK 的内联译文格式：日文行后面紧跟中文译文（中间只换行、不空行），
     * 空行之后才是中文旁白或下一段。紧邻的「日文行 + 中文行」合成一条带译文的 Segment；
     * 多段日文后接一整块「多行译文」时按行一一配对，行数对不上就把整组留在同一个气泡里。
     */
    private fun splitInlineTranslations(original: String): List<Segment> {
        if (original.isBlank()) return listOf(Segment(original = original))
        val normalized = original.replace(LEGACY_SEPARATOR, "\n")
        val units = lineUnits(normalized)
        val result = mutableListOf<Segment>()
        var index = 0
        while (index < units.size) {
            val current = units[index]
            if (!current.protectedBlock && looksLikeJapanese(current.text)) {
                val jpEnd = japaneseRunEnd(units, index)
                val jpCount = jpEnd - index + 1
                val translationEnd = quotedTranslationEnd(units, jpEnd + 1, jpCount)
                if (translationEnd != null) {
                    val translations = units.subList(jpEnd + 1, translationEnd + 1)
                    if (translations.size == jpCount) {
                        for (offset in 0 until jpCount) {
                            result.add(
                                Segment(
                                    original = units[index + offset].text,
                                    translation = translations[offset].text,
                                )
                            )
                        }
                    } else {
                        // 行数对不上（比如两段日文共用一行译文）：整组放同一个气泡，不把译文拆散。
                        result.add(
                            Segment(
                                original = units.subList(index, jpEnd + 1).joinToString("\n") { it.text },
                                translation = translations.joinToString("\n") { it.text },
                            )
                        )
                    }
                    index = translationEnd + 1
                    continue
                }
            }
            val next = units.getOrNull(index + 1)
            val paired = next != null &&
                !current.protectedBlock &&
                !next.protectedBlock &&
                !next.blankBefore &&
                looksLikeJapanese(current.text) &&
                looksLikeChinese(next.text)
            if (paired) {
                result.add(Segment(original = current.text, translation = next!!.text))
                index += 2
            } else {
                result.add(Segment(original = current.text))
                index++
            }
        }
        return result.ifEmpty { listOf(Segment(original = normalized.trim())) }
    }

    /**
     * 分成气泡并尽量把译文逐条配对。
     *
     * - 没有外部译文：原文按自然换行分条；紧邻的「日文行 + 中文译文行」合成同一条带译文的 Segment。
     * - 原文与译文的非空行数一致：第 N 条原文配第 N 条译文，同框显示。
     * - 行数对不上（例如手动翻译把整段合成了一行）：不拆，保留原文 + 完整译文。
     */
    fun splitWithTranslation(original: String, translation: String?): List<Segment> {
        val cleanTranslation = translation?.trim()?.takeIf { it.isNotEmpty() }

        if (cleanTranslation == null) {
            return splitInlineTranslations(original)
        }

        val originals = splitLines(original)
        if (originals.size <= 1) {
            return listOf(Segment(original = originals.single(), translation = cleanTranslation))
        }

        val translations = cleanTranslation.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (translations.size != originals.size) {
            return listOf(
                Segment(
                    original = original.trim(),
                    translation = cleanTranslation,
                )
            )
        }

        return originals.mapIndexed { index, line ->
            Segment(original = line, translation = translations[index])
        }
    }

    /** 只对「开关打开之后新生成」的消息分条，历史消息保持原样。 */
    fun isEligible(messageCreatedAtMs: Long, enabledSinceMs: Long): Boolean {
        if (enabledSinceMs <= 0L) return false
        if (messageCreatedAtMs <= 0L) return false
        return messageCreatedAtMs >= enabledSinceMs
    }
}
