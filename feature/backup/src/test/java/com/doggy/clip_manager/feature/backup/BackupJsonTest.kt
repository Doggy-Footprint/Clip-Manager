package com.doggy.clip_manager.feature.backup

import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.model.ViewerBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupJsonTest {
    private val settings = SavedSettings(ThemeMode.DARK, ViewerBackground.WARM_SEPIA, listOf("/voices", "/음성"))

    private fun written(
        metadata: String = FILLED_METADATA,
        parts: Map<String, String> = mapOf("browser" to "{\"sort\":\"NAME\"}"),
        missingParts: List<String> = listOf("gallery"),
    ): String = ByteArrayOutputStream()
        .also { BackupJson.write(Backup(1_700_000_000_123, metadata, settings, parts, missingParts), it) }
        .toString(Charsets.UTF_8.name())

    private fun read(text: String) = BackupJson.read(text.byteInputStream())

    private fun readable(text: String) = read(text) as ReadBackup.Readable

    @Test
    fun everyContent_isReadBackExactlyAsItWasWritten() {
        val odd = "quote \" backslash \\ line\nbreak\ttab \u0000 null \u2028 separator 한글 \uD83D\uDE00 </script>"

        val backup = readable(written(parts = mapOf("browser" to odd, "빈 것" to ""))).backup

        assertEquals(1_700_000_000_123, backup.createdAtMillis)
        assertEquals(FILLED_METADATA, backup.metadata)
        assertEquals(settings, backup.settings)
        assertEquals(mapOf("browser" to odd, "빈 것" to ""), backup.parts)
        assertEquals(listOf("gallery"), backup.missingParts)
    }

    @Test
    fun aLargePart_isReadBackWhole() {
        val large = "{\"title\":\"한글 \\\"제목\\\"\"},".repeat(200_000)

        assertTrue("the content came back changed", readable(written(parts = mapOf("gallery" to large))).backup.parts["gallery"] == large)
    }

    @Test
    fun counts_tellHowManyOfEachInformationTheBackupHolds() {
        val expected = mapOf(
            Holding.TAGS to 2,
            Holding.ACTORS to 1,
            Holding.FAVORITES to 1,
            Holding.FAVORITE_FOLDERS to 1,
            Holding.VOTES to 1,
            Holding.ALIASES to 1,
            Holding.BOOKMARKS to 3,
            Holding.RECENTS to 1,
        )

        assertEquals(expected, readable(written()).counts)
    }

    @Test
    fun aFileCutAtAnyLength_isNeverReadAsABackup() {
        val whole = written(metadata = "{\"tags\":[{\"name\":\"바다\"}]}").toByteArray()
        val header = "{\"format\":\"clip-manager-backup\"".length

        val results = (0 until whole.size).associateWith { BackupJson.read(whole.copyOf(it).inputStream()) }

        assertEquals(emptyList<Int>(), results.filterValues { it !is ReadBackup.Refused }.keys.toList())
        assertEquals(setOf(ReadBackup.Refused(Refusal.DAMAGED)), results.filterKeys { it >= header }.values.toSet())
        assertEquals(ReadBackup.Refused(Refusal.DAMAGED), results[0])
        assertTrue(BackupJson.read(whole.inputStream()) is ReadBackup.Readable)
    }

    @Test
    fun aBrokenContent_isRefusedAsDamaged() {
        val valid = written()
        val broken = mapOf(
            "text after the end" to "$valid{}",
            "metadata cut inside its own text" to written(metadata = FILLED_METADATA.dropLast(20)),
            "metadata that is not an object" to written(metadata = "[]"),
            "a relative voice folder" to valid.replace("/voices", "voices"),
            "settings that are not an object" to valid.replace("\"settings\":\"", "\"settings\":\"x"),
            "no version" to valid.replace("\"version\":1,", ""),
            "version zero" to valid.replace("\"version\":1,", "\"version\":0,"),
            "version in words" to valid.replace("\"version\":1,", "\"version\":\"one\","),
            "no creation time" to valid.replace("createdAt", "created"),
            "no metadata" to valid.replace("\"metadata\"", "\"meta\""),
            "no settings" to valid.replace("\"settings\"", "\"set\""),
            "no parts" to valid.replace("\"parts\"", "\"part\""),
            "a part that is not text" to valid.replace("\"browser\":\"", "\"browser\":{},\"b\":\""),
        )

        assertEquals(broken.mapValues { ReadBackup.Refused(Refusal.DAMAGED) }, broken.mapValues { read(it.value) })
    }

    @Test
    fun aFileFromElsewhere_isRefusedAsForeign() {
        val foreign = listOf(
            "plain text",
            "\u0000\u0000\u0000\u0018ftypmp42",
            "[1, 2]",
            "{}",
            "{\"format\": 5}",
            "{\"format\": null}",
            "{\"format\": \"another-app\", \"version\": 1}",
            "{\"name\": \"clip-manager-backup\"}",
            FILLED_METADATA,
        )

        assertEquals(foreign.associateWith { ReadBackup.Refused(Refusal.FOREIGN) }, foreign.associateWith(::read))
    }

    @Test
    fun aLaterVersion_isRefusedAsNewerEvenWhenItsShapeChanged() {
        val later = "{\"format\":\"clip-manager-backup\",\"version\":2,\"createdAt\":{\"at\":1},\"parts\":[1]}"

        assertEquals(ReadBackup.Refused(Refusal.NEWER), read(later))
    }

    @Test
    fun aSettingThisVersionDoesNotKnow_isLeftOut() {
        val text = written().replace("WARM_SEPIA", "NEON").replace("themeMode", "themeModeOfTomorrow")

        assertEquals(settings.copy(themeMode = null, viewerBackground = null), readable(text).backup.settings)
    }
}
