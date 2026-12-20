package com.doggy.clip_manager.feature.browser

import java.io.File
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod

internal fun encryptedZipOf(dir: File, name: String, password: String, vararg paths: String): File {
    val target = File(dir, name)
    ZipFile(target, password.toCharArray()).use { zip ->
        paths.forEach { path ->
            val parameters = ZipParameters().apply {
                fileNameInZip = path
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
            }
            zip.addStream(path.byteInputStream(), parameters)
        }
    }
    return target
}
