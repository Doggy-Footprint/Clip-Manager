package com.doggy.clip_manager.feature.network.smb

import com.hierynomus.ntlm.functions.NtlmFunctions.hmac_md5
import com.hierynomus.ntlm.functions.NtlmFunctions.rc4k
import com.hierynomus.ntlm.functions.NtlmFunctions.unicode
import com.hierynomus.ntlm.functions.NtlmV2Functions
import com.hierynomus.protocol.commons.buffer.Buffer
import com.hierynomus.protocol.commons.buffer.Endian
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.spnego.NegTokenTarg
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

private const val PROOF_BYTES = 16
private const val NEGOTIATE_FLAGS = 0x60088235

internal class NtlmJudge(private val user: String, private val password: String) {
    private val security = BCSecurityProvider()
    private val challenge = ByteArray(8) { (it + 1).toByte() }

    fun challengeToken(): ByteArray {
        val name = unicode("NAS")
        val message = ByteBuffer.allocate(56 + name.size).order(ByteOrder.LITTLE_ENDIAN)
        message.put("NTLMSSP\u0000".toByteArray()).putInt(2)
        message.putShort(name.size.toShort()).putShort(name.size.toShort()).putInt(56)
        message.putInt(NEGOTIATE_FLAGS).put(challenge).putLong(0L).putLong(0L).putLong(0L).put(name)
        return tokenOf(message.array())
    }

    fun sessionKeyFor(token: ByteArray): ByteArray? {
        val message = NegTokenTarg().read(token).responseToken
        val fields = ByteBuffer.wrap(message).order(ByteOrder.LITTLE_ENDIAN)
        fun field(at: Int): ByteArray = fields.getInt(at + 4).let { start -> message.copyOfRange(start, start + fields.getShort(at).toInt()) }
        val answer = field(20)
        if (answer.size < PROOF_BYTES || !unicode(field(36)).equals(user, ignoreCase = true)) return null
        val key = NtlmV2Functions(Random(), security).NTOWFv2(password, unicode(field(36)), unicode(field(28)))
        val proof = hmac_md5(security, key, challenge, answer.copyOfRange(PROOF_BYTES, answer.size))
        if (!proof.contentEquals(answer.copyOf(PROOF_BYTES))) return null
        return rc4k(security, hmac_md5(security, key, proof), field(52))
    }

    private fun tokenOf(message: ByteArray): ByteArray {
        val buffer = Buffer.PlainBuffer(Endian.LE)
        NegTokenTarg().apply { responseToken = message }.write(buffer)
        return buffer.compactData
    }
}
