package com.doggy.clip_manager.feature.network.smb

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

private const val OK = 0
private const val MORE_PROCESSING = 0xC0000016.toInt()
private const val LOGON_FAILURE = 0xC000006D.toInt()
private const val BAD_NETWORK_NAME = 0xC00000CC.toInt()
private const val NAME_NOT_FOUND = 0xC0000034.toInt()
private const val NOT_A_DIRECTORY = 0xC0000103.toInt()
private const val IS_A_DIRECTORY = 0xC00000BA.toInt()
private const val NO_MORE_FILES = 0x80000006.toInt()
private const val END_OF_FILE = 0xC0000011.toInt()
private const val STOPPED_ON_SYMLINK = 0x8000002D.toInt()
private const val NOT_SUPPORTED = 0xC00000BB.toInt()
private const val SESSION = 77L
private const val MAX_TRANSFER = 1024 * 1024
private const val FOLDER = 0x10
private const val PLAIN_FILE = 0x80
private const val SIGNING_OFFERED = 1
private const val SIGNING_REQUIRED = 3
private const val LARGE_READS = 0x4
private const val ENCRYPTION = 0x40
private const val ENCRYPTED_SESSION = 4
private const val OPTION_FOLDER = 0x1
private const val OPTION_FILE = 0x40

private class Answer(val status: Int, val body: ByteArray)

private class Handle(val path: String, val names: List<String>) {
    var next = 0
}

internal class SmbConversation(private val server: SmbTestServer) {
    private val judge = NtlmJudge(server.user, server.password)
    private val handles = HashMap<Long, Handle>()
    private var nextHandle = 1L
    private var key: ByteArray? = null

    private val insistsOnSigning = server.signing == Signing.HONEST && !server.guestsWelcome
    private val speaksSmb3 = server.announcesEncryptionButAnswersInTheClear

    fun answer(message: ByteArray): ByteArray? {
        val request = SmbRequest(key?.let { openedIfSealed(message, it) } ?: message)
        server.asked += request.ask
        if (server.silent || request.ask == server.silentOn) {
            server.fellSilent()
            return null
        }
        if (request.ask == server.garbageOn) return replyOf(request, OK, SESSION, byteArrayOf(9, 0, -1, -1), key, server.signing)
        val answer = when (request.ask) {
            Ask.NEGOTIATE -> Answer(OK, negotiated())
            Ask.SIGN_IN -> signIn(request)
            Ask.OPEN_SHARE -> if (request.text(68).endsWith("\\${server.share}")) Answer(OK, shareOpened()) else error(BAD_NETWORK_NAME)
            Ask.OPEN -> open(request)
            Ask.LIST -> list(request)
            Ask.FACTS -> facts(request)
            Ask.READ -> read(request)
            Ask.CLOSE -> Answer(OK, body(60) { putShort(60).zeros(58) }).also { handles.remove(request.long(72)) }
            Ask.SIGN_OUT, Ask.LEAVE_SHARE -> Answer(OK, body(4) { putShort(4).putShort(0) })
            Ask.OTHER -> error(NOT_SUPPORTED)
        }
        return replyOf(request, answer.status, if (request.ask == Ask.NEGOTIATE) 0L else SESSION, answer.body, key, server.signing)
    }

    private fun negotiated() = body(64) {
        putShort(65).putShort((if (insistsOnSigning) SIGNING_REQUIRED else SIGNING_OFFERED).toShort())
        putShort(if (speaksSmb3) 0x0300 else 0x0210).putShort(0).zeros(16).putInt(if (speaksSmb3) LARGE_READS or ENCRYPTION else LARGE_READS)
        putInt(MAX_TRANSFER).putInt(MAX_TRANSFER).putInt(MAX_TRANSFER).putLong(TEST_FILE_TIME).putLong(0).putShort(128).putShort(0).putInt(0)
    }

    private fun signIn(request: SmbRequest): Answer {
        val token = request.blob(HEADER_BYTES + 12)
        if (token.toString(Charsets.ISO_8859_1).contains("NTLMSSP\u0000\u0001")) return Answer(MORE_PROCESSING, signInReply(0, judge.challengeToken()))
        key = judge.sessionKeyFor(token)
        if (key == null && !server.guestsWelcome) return error(LOGON_FAILURE)
        return Answer(OK, signInReply(if (key == null) 1 else if (speaksSmb3) ENCRYPTED_SESSION else server.sessionFlags, ByteArray(0)))
    }

    private fun signInReply(flags: Int, token: ByteArray) = body(8 + token.size) {
        putShort(9).putShort(flags.toShort()).putShort(72).putShort(token.size.toShort()).put(token)
    }

    private fun shareOpened() = body(16) { putShort(16).put(1).put(0).putInt(0).putInt(0).putInt(0x1F01FF) }

    private fun open(request: SmbRequest): Answer {
        val path = request.text(HEADER_BYTES + 44)
        val options = request.int(HEADER_BYTES + 40)
        val names = server.folders[path]
        val file = server.files[path]
        return when {
            server.linkEverywhere && path.isNotEmpty() -> Answer(STOPPED_ON_SYMLINK, linkTo(path))
            names != null && options and OPTION_FILE != 0 -> error(IS_A_DIRECTORY)
            file != null && options and OPTION_FOLDER != 0 -> error(NOT_A_DIRECTORY)
            names == null && file == null -> error(NAME_NOT_FOUND)
            else -> {
                val id = nextHandle++
                handles[id] = Handle(path, listOf(".", "..") + names.orEmpty())
                Answer(OK, body(88) {
                    putShort(89).put(0).put(0).putInt(1).times().putLong(0).putLong(file?.claimedSize ?: 0L)
                    putInt(if (file == null) FOLDER else PLAIN_FILE).putInt(0).putLong(id).putLong(id).putInt(0).putInt(0)
                })
            }
        }
    }

    private fun list(request: SmbRequest): Answer {
        val handle = handles.getValue(request.long(HEADER_BYTES + 8))
        val room = minOf(request.int(HEADER_BYTES + 28), server.listingBytes)
        val entries = ArrayList<ByteArray>()
        var used = 0
        while (true) {
            val name = handle.names.getOrNull(handle.next) ?: if (server.endlessFolder) "file${handle.next}.jpg" else break
            val entry = entryOf(handle.path, name)
            if (used + entry.size > room) break
            entries += entry
            used += entry.size
            handle.next++
        }
        if (entries.isEmpty()) return error(NO_MORE_FILES)
        ByteBuffer.wrap(entries.last()).putInt(0, 0)
        server.pauseBeforeListing()
        return dataAnswer(ByteArrayOutputStream(used).also { listing -> entries.forEach(listing::write) }.toByteArray())
    }

    private fun entryOf(folder: String, name: String): ByteArray {
        val encoded = name.toByteArray(Charsets.UTF_16LE)
        val path = if (folder.isEmpty()) name else "$folder\\$name"
        val padded = (104 + encoded.size + 7) / 8 * 8
        val isFolder = name == "." || name == ".." || path in server.folders
        return body(padded) {
            putInt(padded).putInt(0).times().putLong(server.files[path]?.claimedSize ?: 0L).putLong(0)
            putInt(if (isFolder) FOLDER else PLAIN_FILE).putInt(encoded.size).putInt(0).put(0).put(0).zeros(24).putShort(0).putLong(0)
            put(encoded).zeros(padded - 104 - encoded.size)
        }
    }

    private fun facts(request: SmbRequest): Answer {
        val path = handles.getValue(request.long(HEADER_BYTES + 24)).path
        val file = server.files[path]
        return dataAnswer(body(100) {
            times().putInt(if (file == null) FOLDER else PLAIN_FILE).putInt(0)
            putLong(0).putLong(file?.claimedSize ?: 0L).putInt(1).put(0).put(if (file == null) 1 else 0).putShort(0)
            zeros(32).putInt(0)
        })
    }

    private fun read(request: SmbRequest): Answer {
        val bytes = server.files.getValue(handles.getValue(request.long(HEADER_BYTES + 16)).path).bytes
        val from = request.long(HEADER_BYTES + 8)
        if (from >= bytes.size) return error(END_OF_FILE)
        val data = bytes.copyOfRange(from.toInt(), minOf(from + request.int(HEADER_BYTES + 4), bytes.size.toLong()).toInt())
        return Answer(OK, body(16 + data.size) { putShort(17).put(80).put(0).putInt(data.size).putInt(0).putInt(0).put(data) })
    }

    private fun dataAnswer(data: ByteArray) = Answer(OK, body(8 + data.size) { putShort(9).putShort(72).putInt(data.size).put(data) })

    private fun error(status: Int) = Answer(status, body(9) { putShort(9).put(0).put(0).putInt(0).put(0) })

    private fun linkTo(path: String): ByteArray {
        val target = path.toByteArray(Charsets.UTF_16LE)
        return body(8 + 28 + target.size) {
            putShort(9).put(0).put(0).putInt(28 + target.size)
            putInt(24 + target.size).putInt(0x4C4D5953).putInt(0xA000000C.toInt()).putShort(0).putShort(0)
            putShort(0).putShort(target.size.toShort()).putShort(0).putShort(0).putInt(1).put(target)
        }
    }

    private fun ByteBuffer.times(): ByteBuffer = putLong(TEST_FILE_TIME).putLong(TEST_FILE_TIME).putLong(TEST_FILE_TIME).putLong(TEST_FILE_TIME)
}
