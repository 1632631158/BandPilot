package io.bandpilot.app.core

/**
 * MediaTek 频段掩码工具：
 *  - AT+EPBSE 的字段为 GSM、UMTS、LTE×8 个十进制 32-bit word；
 *  - AT+EPBSEH 的字段为 GSM、UMTS、LTE（前 3 个 word）、NR（若干 word），每个 word 为 8 位十六进制；
 *  - 每个 word 的 bit0 对应频段 1，bit31 对应频段 32，依此类推。
 */
object MtkMasks {
    const val GSM_WORD = 0
    const val UMTS_WORD = 1
    const val LTE_FIRST_WORD = 2
    const val LTE_WORD_COUNT = 8
    const val TOTAL_WORD_COUNT = LTE_FIRST_WORD + LTE_WORD_COUNT

    /** 将频段集合打包成 32-bit word 数组；存在超出 wordCount 范围的频段时返回 null。 */
    fun toWords(bands: Collection<Int>, wordCount: Int): LongArray? {
        if (wordCount <= 0) return null
        val out = LongArray(wordCount)
        for (band in bands) {
            if (band <= 0) return null
            val index = (band - 1) / 32
            if (index >= wordCount) return null
            out[index] = out[index] or (1L shl ((band - 1) % 32))
        }
        return out
    }

    /** 将 word 数组还原为频段集合（从 1 开始编号）。 */
    fun fromWords(words: LongArray): Set<Int> {
        val out = LinkedHashSet<Int>()
        for (index in words.indices) {
            val word = words[index]
            for (bit in 0 until 32) {
                if ((word and (1L shl bit)) != 0L) out += index * 32 + bit + 1
            }
        }
        return out
    }
}

/**
 * MediaTek EngineerMode 同款 AT 命令族（AT+EPBSE / AT+EPBSEH）的解析与封装。
 * 依据公开的 MediaTek AT 返回格式实现，纯函数便于 JVM 单测；真正写入前仍由 AtBackend 先 probe 并回读。
 */
object MtkAt {
    data class Epbse(
        val words: LongArray,
        val fieldCount: Int,
        /** 来自 +EPBSEH 的回读（固件不响应 +EPBSE 时使用）。 */
        val fromHex: Boolean = false,
    ) {
        val hasExtendedLte: Boolean get() = fieldCount > 5
    }

    /** 解析 `+EPBSE: gsm,umts,lte1,...,lte8`；字段不足 4 个或含非十进制数字时返回 null。 */
    fun parseEpbse(resp: String): Epbse? {
        val line = resp.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("+EPBSE:") } ?: return null
        val fields = line.removePrefix("+EPBSE:").split(',').map { it.trim() }
        if (fields.size < 4) return null
        val words = LongArray(MtkMasks.TOTAL_WORD_COUNT)
        for (i in fields.indices) {
            val value = fields[i].toLongOrNull() ?: return null
            if (value < 0L) return null
            if (i < words.size) words[i] = value
        }
        return Epbse(words, fields.size)
    }

    /**
     * 解析 `+EPBSEH: "gsm","umts","lte","nr"`；每个字段是若干个 8 位十六进制 word 的拼接。
     * 末尾不足 8 位的 word 右侧补零（与 MediaTek 返回约定一致）。
     */
    fun parseEpbseh(resp: String): List<LongArray>? {
        val line = resp.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("+EPBSEH:") } ?: return null
        val fields = line.removePrefix("+EPBSEH:").split(',').map { it.trim().trim('"') }
        if (fields.size < 4) return null
        val out = ArrayList<LongArray>(fields.size)
        for (field in fields) {
            if (field.any { !(it in '0'..'9' || it.lowercaseChar() in 'a'..'f') }) return null
            if (field.isEmpty()) {
                out += LongArray(0)
                continue
            }
            val chunks = field.chunked(8).map { it.padEnd(8, '0') }
            val words = LongArray(chunks.size) { i ->
                runCatching { java.lang.Long.parseUnsignedLong(chunks[i], 16) }.getOrNull() ?: return null
            }
            out += words
        }
        return out
    }

    /** 固件只回应 +EPBSEH 时，从它的 GSM/UMTS/LTE 字段还原 +EPBSE 语义。 */
    fun epbseFromHex(hex: List<LongArray>): Epbse? {
        if (hex.size <= 2) return null
        val lte = hex[2]
        if (lte.isEmpty()) return null
        val words = LongArray(MtkMasks.TOTAL_WORD_COUNT)
        words[MtkMasks.GSM_WORD] = hex.getOrNull(0)?.firstOrNull() ?: 0L
        words[MtkMasks.UMTS_WORD] = hex.getOrNull(1)?.firstOrNull() ?: 0L
        lte.copyInto(words, destinationOffset = MtkMasks.LTE_FIRST_WORD, endIndex = minOf(lte.size, MtkMasks.LTE_WORD_COUNT))
        return Epbse(words, fieldCount = 2 + lte.size, fromHex = true)
    }

    fun lteWords(words: LongArray): LongArray {
        val out = LongArray(MtkMasks.LTE_WORD_COUNT)
        for (i in 0 until MtkMasks.LTE_WORD_COUNT) {
            if (MtkMasks.LTE_FIRST_WORD + i < words.size) out[i] = words[MtkMasks.LTE_FIRST_WORD + i]
        }
        return out
    }

    fun nrWords(hex: List<LongArray>?): LongArray? = hex?.getOrNull(3)?.takeIf { it.isNotEmpty() }

    private fun hex32(word: Long): String = "%08x".format(word and 0xFFFFFFFFL)

    /** 生成 `AT+EPBSE=` 命令；短格式只带 GSM/UMTS 和 LTE 的前 2 个 word。 */
    fun epbseCommand(words: LongArray, extendedLte: Boolean): String {
        val count = if (extendedLte) MtkMasks.TOTAL_WORD_COUNT else 4
        return "AT+EPBSE=" + (0 until count).joinToString(",") {
            (words.getOrNull(it) ?: 0L).let { word -> word and 0xFFFFFFFFL }.toString()
        }
    }

    /** 生成 `AT+EPBSEH="gsm","umts","lte","nr"`；LTE 取前 3 个 word（覆盖当前所有 LTE 频段）。 */
    fun epbsehCommand(words: LongArray, nrWords: LongArray): String {
        val lte = (MtkMasks.LTE_FIRST_WORD until MtkMasks.LTE_FIRST_WORD + 3).joinToString("") {
            hex32(words.getOrNull(it) ?: 0L)
        }
        val nr = nrWords.joinToString("") { hex32(it) }
        return "AT+EPBSEH=\"${hex32(words.getOrNull(MtkMasks.GSM_WORD) ?: 0L)}\"," +
            "\"${hex32(words.getOrNull(MtkMasks.UMTS_WORD) ?: 0L)}\",\"$lte\",\"$nr\""
    }
}
