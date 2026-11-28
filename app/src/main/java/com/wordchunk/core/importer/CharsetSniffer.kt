package com.wordchunk.core.importer

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 编码嗅探。
 *
 * 中文用户从 Excel 另存的 CSV 常常是 GBK，直接按 UTF-8 读会变成一堆乱码（U+FFFD）。
 * 做法是先严格解码 UTF-8，失败再严格解码 GBK；两者都失败才退化为 UTF-8 宽松解码。
 */
object CharsetSniffer {

    data class Decoded(val text: String, val charset: String)

    fun decode(bytes: ByteArray): Decoded {
        val body = stripBom(bytes)

        decodeStrict(body, Charsets.UTF_8)?.let { return Decoded(it, "UTF-8") }

        val gbk = runCatching { Charset.forName("GBK") }.getOrNull()
        if (gbk != null) {
            decodeStrict(body, gbk)?.let { return Decoded(it, "GBK") }
        }

        return Decoded(String(body, Charsets.UTF_8), "UTF-8(lossy)")
    }

    private fun decodeStrict(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }

    /** 去掉 UTF-8 BOM，否则第一列的表头会带上不可见字符，导致表头识别失败。 */
    fun stripBom(bytes: ByteArray): ByteArray {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return bytes.copyOfRange(3, bytes.size)
        }
        return bytes
    }
}
