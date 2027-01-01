package com.doggy.clip_manager.feature.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val FORMAT: Byte = 1
private const val NONCE_BYTES = 12
private const val TAG_BITS = 128
private const val HEADER_BYTES = 1 + NONCE_BYTES

internal interface SecretKeys {
    fun existing(): SecretKey?

    fun create(): SecretKey
}

internal class SecretBox(private val keys: SecretKeys) {
    fun renewKey() {
        keys.create()
    }

    fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keys.existing() ?: keys.create())
        check(cipher.iv.size == NONCE_BYTES) { "unexpected nonce of ${cipher.iv.size} bytes" }
        return byteArrayOf(FORMAT) + cipher.iv + cipher.doFinal(plain)
    }

    fun open(sealed: ByteArray): ByteArray {
        if (sealed.size < HEADER_BYTES || sealed[0] != FORMAT) throw GeneralSecurityException("unknown format")
        val key = keys.existing() ?: throw UnrecoverableKeyException("the key is gone")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 1, NONCE_BYTES))
        return cipher.doFinal(sealed, HEADER_BYTES, sealed.size - HEADER_BYTES)
    }
}

internal class DeviceKeys(private val alias: String) : SecretKeys {
    override fun existing(): SecretKey? = KeyStore.getInstance(STORE).apply { load(null) }.getKey(alias, null) as? SecretKey

    override fun create(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val KEY_BITS = 256
    }
}
