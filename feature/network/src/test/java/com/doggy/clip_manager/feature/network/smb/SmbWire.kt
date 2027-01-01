package com.doggy.clip_manager.feature.network.smb

import com.hierynomus.security.Cipher
import com.hierynomus.security.bc.BCSecurityProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal const val HEADER_BYTES = 64
internal const val TEST_FILE_TIME = 133_497_216_000_000_000L
internal const val TEST_FILE_MILLIS = 1_705_248_000_000L

private const val SIGNATURE_AT = 48
private const val SIGNATURE_BYTES = 16
private const val FLAG_REPLY = 1
private const val FLAG_SIGNED = 8
private const val CREDITS = 128
private const val SEALED_MARK = 0xFD.toByte()
private const val SEAL_AT = 4
private const val NONCE_AT = 20
private const val NONCE_BYTES = 11
private const val SEALED_HEADER_BYTES = 52
private const val TAG_BITS = 128

internal class SmbRequest(private val bytes: ByteArray) {
    private val fields = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val code: Int get() = short(12)
    val ask: Ask get() = Ask.entries.firstOrNull { it.code == code } ?: Ask.OTHER
    val messageId: Long get() = fields.getLong(24)
    val treeId: Int get() = fields.getInt(36)
    val sessionId: Long get() = fields.getLong(40)

    fun byte(at: Int): Int = bytes[at].toInt() and 0xFF

    fun short(at: Int): Int = fields.getShort(at).toInt() and 0xFFFF

    fun int(at: Int): Int = fields.getInt(at)

    fun long(at: Int): Long = fields.getLong(at)

    fun blob(offsetAt: Int): ByteArray = bytes.copyOfRange(short(offsetAt), short(offsetAt) + short(offsetAt + 2))

    fun text(offsetAt: Int): String = blob(offsetAt).toString(Charsets.UTF_16LE)
}

internal fun body(size: Int, write: ByteBuffer.() -> Unit): ByteArray =
    ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(write).let { it.array().copyOf(it.position()) }

internal fun ByteBuffer.zeros(count: Int): ByteBuffer = put(ByteArray(count))

internal fun replyOf(request: SmbRequest, status: Int, sessionId: Long, body: ByteArray, key: ByteArray?, signing: Signing): ByteArray {
    val signed = key != null && signing != Signing.NONE
    val message = body(HEADER_BYTES + body.size) {
        put(byteArrayOf(0xFE.toByte(), 'S'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte()))
        putShort(64).putShort(0).putInt(status).putShort(request.code.toShort()).putShort(CREDITS.toShort())
        putInt(if (signed) FLAG_REPLY or FLAG_SIGNED else FLAG_REPLY).putInt(0).putLong(request.messageId)
        putInt(0).putInt(if (request.ask == Ask.OPEN_SHARE) 1 else request.treeId).putLong(sessionId)
        zeros(SIGNATURE_BYTES).put(body)
    }
    if (key != null && signed) {
        val signature = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(message)
        if (signing == Signing.WRONG) signature[0] = (signature[0] + 1).toByte()
        signature.copyInto(message, SIGNATURE_AT, 0, SIGNATURE_BYTES)
    }
    return message
}

internal fun openedIfSealed(message: ByteArray, sessionKey: ByteArray): ByteArray {
    if (message[0] != SEALED_MARK) return message
    val label = byteArrayOf(0, 0, 0, 1) + "SMB2AESCCM\u0000\u0000ServerIn \u0000".toByteArray() + byteArrayOf(0, 0, 0, TAG_BITS.toByte())
    val key = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(sessionKey, "HmacSHA256")) }.doFinal(label).copyOf(SIGNATURE_BYTES)
    return BCSecurityProvider().getAEADBlockCipher("AES/CCM/NoPadding").run {
        init(Cipher.CryptMode.DECRYPT, key, GCMParameterSpec(TAG_BITS, message.copyOfRange(NONCE_AT, NONCE_AT + NONCE_BYTES)))
        updateAAD(message, NONCE_AT, SEALED_HEADER_BYTES - NONCE_AT)
        val start = update(message, SEALED_HEADER_BYTES, message.size - SEALED_HEADER_BYTES) ?: ByteArray(0)
        start + doFinal(message, SEAL_AT, SIGNATURE_BYTES)
    }
}
