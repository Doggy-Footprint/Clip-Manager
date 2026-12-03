package com.doggy.clip_manager.feature.documentviewer.text

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Test

class TextEncodingTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun decodeText(bytes: ByteArray): String {
        val encoding = TextEncoding.detect(bytes)
        return String(bytes, encoding.bomLength, bytes.size - encoding.bomLength, encoding.charset)
    }

    @Test
    fun utf8WithoutBom_isUtf8() {
        val text = "hello 한글 ✓".toByteArray(Charsets.UTF_8)
        assertEquals(TextEncoding.UTF_8, TextEncoding.detect(text))
        assertEquals("hello 한글 ✓", decodeText(text))
    }

    @Test
    fun utf8Bom_isUtf8AndTheBomIsNotShown() {
        val text = bytes(0xEF, 0xBB, 0xBF) + "한글".toByteArray(Charsets.UTF_8)
        assertEquals(TextEncoding.UTF_8_BOM, TextEncoding.detect(text))
        assertEquals("한글", decodeText(text))
    }

    @Test
    fun utf16LittleEndianBom_isUtf16Le() {
        val text = bytes(0xFF, 0xFE) + "한글 a".toByteArray(Charsets.UTF_16LE)
        assertEquals(TextEncoding.UTF_16LE, TextEncoding.detect(text))
        assertEquals("한글 a", decodeText(text))
    }

    @Test
    fun utf16BigEndianBom_isUtf16Be() {
        val text = bytes(0xFE, 0xFF) + "한글 a".toByteArray(Charsets.UTF_16BE)
        assertEquals(TextEncoding.UTF_16BE, TextEncoding.detect(text))
        assertEquals("한글 a", decodeText(text))
    }

    @Test
    fun eucKrBytes_fallBackToKorean() {
        val text = "한글 log".toByteArray(Charset.forName("EUC-KR"))
        assertEquals(TextEncoding.KOREAN, TextEncoding.detect(text))
        assertEquals("한글 log", decodeText(text))
    }

    @Test
    fun cp949OnlySyllables_decode() {
        val text = "똠방각하".toByteArray(Charset.forName("x-windows-949"))
        assertEquals(TextEncoding.KOREAN, TextEncoding.detect(text))
        assertEquals("똠방각하", decodeText(text))
    }

    @Test
    fun invalidUtf8Bytes_fallBackToKoreanWithoutFailing() {
        listOf(bytes(0x80, 0x41), bytes(0xC0, 0x80), bytes(0xED, 0xA0, 0x80), bytes(0xF5, 0x80, 0x80, 0x80), bytes(0x41, 0xFF)).forEach {
            assertEquals(TextEncoding.KOREAN, TextEncoding.detect(it))
            decodeText(it)
        }
    }

    @Test
    fun utf8CutAtTheEndOfAHead_isStillUtf8UnlessTheFileEndsThere() {
        val cut = "a한".toByteArray(Charsets.UTF_8).copyOf(3)
        assertEquals(TextEncoding.UTF_8, TextEncoding.detect(cut, cut.size, endOfFile = false))
        assertEquals(TextEncoding.KOREAN, TextEncoding.detect(cut, cut.size, endOfFile = true))
    }

    @Test
    fun emptyFile_isUtf8() {
        assertEquals(TextEncoding.UTF_8, TextEncoding.detect(ByteArray(0)))
        assertEquals("", decodeText(ByteArray(0)))
    }
}
