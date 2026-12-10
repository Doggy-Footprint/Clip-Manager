package com.doggy.clip_manager.feature.editor.engine

import com.doggy.clip_manager.core.model.ImageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

private const val SEC = 1_000_000L

class OverlaySpecTest {

    @Test
    fun textOverlay_addedWithoutAStyle_isABottomCenteredWhiteSubtitleWithoutABackground() {
        val default = TextOverlay(id = "t", range = TimeRange(0, SEC), text = "hello").style

        assertEquals(0.5f, default.positionX)
        assertEquals(1f, default.positionY)
        assertEquals(20f, default.fontSizePt)
        assertEquals(0xffffffff, default.colorArgb)
        assertEquals(null, default.backgroundArgb)
        assertTrue(default.centerAligned)
    }

    @Test
    fun imageOverlay_addedWithoutATransform_isCenteredAtNaturalSizeFullyOpaqueAndUpright() {
        val default = ImageOverlay(id = "i", range = TimeRange(0, SEC), source = ImageSource("content://media/1")).transform

        assertEquals(0.5f, default.positionX)
        assertEquals(0.5f, default.positionY)
        assertEquals(1f, default.scale)
        assertEquals(1f, default.alpha)
        assertEquals(0f, default.rotationDegrees)
    }

    @Test
    fun validateOverlays_mixedValidTextAndImageOverlaysDoNotThrow() {
        EditPlanner.validateOverlays(
            listOf(
                textOverlay(id = "t1", range = TimeRange(0, SEC), text = "hello"),
                imageOverlay(id = "i1", range = TimeRange(SEC, 2 * SEC)),
            ),
        )
    }

    @Test
    fun validateOverlays_positionAndAlphaAtZeroAndOneAreAccepted() {
        EditPlanner.validateOverlays(
            listOf(
                textOverlay(id = "t1", range = TimeRange(0, SEC), style = TextOverlayStyle(positionX = 0f, positionY = 0f)),
                textOverlay(id = "t2", range = TimeRange(SEC, 2 * SEC), style = TextOverlayStyle(positionX = 1f, positionY = 1f)),
                imageOverlay(
                    id = "i1",
                    range = TimeRange(2 * SEC, 3 * SEC),
                    transform = OverlayTransform(positionX = 0f, positionY = 0f, alpha = 0f),
                ),
                imageOverlay(
                    id = "i2",
                    range = TimeRange(3 * SEC, 4 * SEC),
                    transform = OverlayTransform(positionX = 1f, positionY = 1f, alpha = 1f),
                ),
            ),
        )
    }

    @Test
    fun normalizeOutputOverlays_overlayStartingBeforeZeroIsClippedToZero() {
        val result = EditPlanner.normalizeOutputOverlays(
            outputDurationUs = 10 * SEC,
            overlays = listOf(textOverlay(id = "t1", range = TimeRange(-2 * SEC, 3 * SEC))),
        )

        assertEquals(listOf(textOverlay(id = "t1", range = TimeRange(0, 3 * SEC))), result)
    }

    @Test
    fun normalizeOutputOverlays_overlayEndingAfterDurationIsClippedToDuration() {
        val result = EditPlanner.normalizeOutputOverlays(
            outputDurationUs = 10 * SEC,
            overlays = listOf(textOverlay(id = "t1", range = TimeRange(8 * SEC, 15 * SEC))),
        )

        assertEquals(listOf(textOverlay(id = "t1", range = TimeRange(8 * SEC, 10 * SEC))), result)
    }

    @Test
    fun normalizeOutputOverlays_overlayFullyInsideDurationIsUntouched() {
        val overlay = textOverlay(id = "t1", range = TimeRange(2 * SEC, 4 * SEC))

        val result = EditPlanner.normalizeOutputOverlays(outputDurationUs = 10 * SEC, overlays = listOf(overlay))

        assertEquals(listOf(overlay), result)
    }

    @Test
    fun normalizeOutputOverlays_preservesConcreteTypeAndFieldsOfTextOverlay() {
        val style = TextOverlayStyle(positionX = 0.2f, positionY = 0.3f, fontSizePt = 32f)
        val overlay = TextOverlay(id = "t1", range = TimeRange(2 * SEC, 4 * SEC), text = "caption", style = style)

        val result = EditPlanner.normalizeOutputOverlays(outputDurationUs = 10 * SEC, overlays = listOf(overlay))

        assertEquals(listOf(overlay), result)
        assertTrue(result.single() is TextOverlay)
        assertEquals("caption", (result.single() as TextOverlay).text)
        assertEquals(style, (result.single() as TextOverlay).style)
    }

    @Test
    fun normalizeOutputOverlays_preservesConcreteTypeAndFieldsOfImageOverlay() {
        val transform = OverlayTransform(positionX = 0.2f, positionY = 0.8f, scale = 1.5f, alpha = 0.5f, rotationDegrees = 90f)
        val source = ImageSource("content://media/1")
        val overlay = ImageOverlay(id = "i1", range = TimeRange(2 * SEC, 4 * SEC), source = source, transform = transform)

        val result = EditPlanner.normalizeOutputOverlays(outputDurationUs = 10 * SEC, overlays = listOf(overlay))

        assertEquals(listOf(overlay), result)
        assertTrue(result.single() is ImageOverlay)
        assertEquals(source, (result.single() as ImageOverlay).source)
        assertEquals(transform, (result.single() as ImageOverlay).transform)
    }

    @Test
    fun normalizeOutputOverlays_rangeEndingExactlyAtDurationIsKept() {
        val result = EditPlanner.normalizeOutputOverlays(
            outputDurationUs = 10 * SEC,
            overlays = listOf(textOverlay(id = "t1", range = TimeRange(5 * SEC, 10 * SEC))),
        )

        assertEquals(listOf(textOverlay(id = "t1", range = TimeRange(5 * SEC, 10 * SEC))), result)
    }

    @Test
    fun normalizeOutputOverlays_rangeStartingExactlyAtDurationIsDropped() {
        val result = EditPlanner.normalizeOutputOverlays(
            outputDurationUs = 10 * SEC,
            overlays = listOf(textOverlay(id = "t1", range = TimeRange(10 * SEC, 12 * SEC))),
        )

        assertEquals(emptyList<OverlaySpec>(), result)
    }

    @Test
    fun normalizeOutputOverlays_rangeEntirelyAfterDurationIsDropped() {
        val result = EditPlanner.normalizeOutputOverlays(
            outputDurationUs = 10 * SEC,
            overlays = listOf(textOverlay(id = "t1", range = TimeRange(11 * SEC, 13 * SEC))),
        )

        assertEquals(emptyList<OverlaySpec>(), result)
    }

    @Test
    fun overlayEditSession_addAppendsOverlayToState() {
        val session = OverlayEditSession()
        val overlay = textOverlay(id = "t1", range = TimeRange(0, SEC))

        session.add(overlay)

        assertEquals(listOf(overlay), session.overlays.value)
    }

    @Test
    fun overlayEditSession_addingDuplicateIdThrowsAndLeavesListUnchanged() {
        val session = OverlayEditSession()
        val original = textOverlay(id = "t1", range = TimeRange(0, SEC))
        session.add(original)

        assertThrows(InvalidEffectException::class.java) {
            session.add(textOverlay(id = "t1", range = TimeRange(SEC, 2 * SEC)))
        }

        assertEquals(listOf(original), session.overlays.value)
    }

    @Test
    fun overlayEditSession_updateReplacesMatchingOverlay() {
        val session = OverlayEditSession()
        session.add(textOverlay(id = "t1", range = TimeRange(0, SEC), text = "hello"))
        val updated = textOverlay(id = "t1", range = TimeRange(0, SEC), text = "goodbye")

        session.update(updated)

        assertEquals(listOf(updated), session.overlays.value)
    }

    @Test
    fun overlayEditSession_updatingUnknownIdThrowsInvalidEffect() {
        val session = OverlayEditSession()

        assertThrows(InvalidEffectException::class.java) {
            session.update(textOverlay(id = "missing", range = TimeRange(0, SEC)))
        }

        assertEquals(emptyList<OverlaySpec>(), session.overlays.value)
    }

    @Test
    fun overlayEditSession_updatingWithInvalidValueThrowsAndLeavesListUnchanged() {
        val session = OverlayEditSession()
        val original = textOverlay(id = "t1", range = TimeRange(0, SEC), text = "hello")
        session.add(original)

        assertThrows(InvalidEffectException::class.java) {
            session.update(textOverlay(id = "t1", range = TimeRange(0, SEC), style = TextOverlayStyle(fontSizePt = 0f)))
        }

        assertEquals(listOf(original), session.overlays.value)
    }

    @Test
    fun overlayEditSession_removeOfKnownIdDropsIt() {
        val session = OverlayEditSession()
        session.add(textOverlay(id = "t1", range = TimeRange(0, SEC)))

        session.remove("t1")

        assertEquals(emptyList<OverlaySpec>(), session.overlays.value)
    }

    @Test
    fun overlayEditSession_removeOfUnknownIdIsNoOp() {
        val session = OverlayEditSession()
        val original = textOverlay(id = "t1", range = TimeRange(0, SEC))
        session.add(original)

        session.remove("missing")

        assertEquals(listOf(original), session.overlays.value)
    }

    @Test
    fun overlayEditSession_clearRemovesAllOverlays() {
        val session = OverlayEditSession()
        session.add(textOverlay(id = "t1", range = TimeRange(0, SEC)))
        session.add(imageOverlay(id = "i1", range = TimeRange(SEC, 2 * SEC)))

        session.clear()

        assertEquals(emptyList<OverlaySpec>(), session.overlays.value)
    }

    @Test
    fun editEffects_overlaysMakeIsPresentTrue() {
        val effects = EditEffects(overlays = listOf(textOverlay(id = "t1", range = TimeRange(0, SEC))))

        assertTrue(effects.isPresent)
    }

    @Test
    fun editEffects_noOverlaysOrOtherEffectsMeansIsPresentFalse() {
        assertFalse(EditEffects().isPresent)
    }

    @Test
    fun effectiveCutMode_onlyOverlaysPresentForcesRequestedFastToPrecise() {
        val effects = EditEffects(overlays = listOf(textOverlay(id = "t1", range = TimeRange(0, SEC))))

        assertEquals(CutMode.PRECISE, EditPlanner.effectiveCutMode(CutMode.FAST, effects))
    }

    @Test
    fun normalizeOutputOverlays_processesEveryOverlayInTheListNotJustTheFirst() {
        val untouched = textOverlay(id = "t1", range = TimeRange(1 * SEC, 3 * SEC))
        val straddling = textOverlay(id = "t2", range = TimeRange(8 * SEC, 15 * SEC))
        val pastEnd = textOverlay(id = "t3", range = TimeRange(11 * SEC, 13 * SEC))

        val result = EditPlanner.normalizeOutputOverlays(
            outputDurationUs = 10 * SEC,
            overlays = listOf(untouched, straddling, pastEnd),
        )

        assertEquals(
            listOf(untouched, textOverlay(id = "t2", range = TimeRange(8 * SEC, 10 * SEC))),
            result,
        )
    }

    @Test
    fun normalizeOutputOverlays_blankIdThrowsInvalidEffectBeforeClipping() {
        assertThrows(InvalidEffectException::class.java) {
            EditPlanner.normalizeOutputOverlays(
                outputDurationUs = 10 * SEC,
                overlays = listOf(textOverlay(id = "", range = TimeRange(-2 * SEC, 3 * SEC))),
            )
        }
    }

    @Test
    fun normalizeOutputOverlays_duplicateIdAcrossElementsThrowsInvalidEffectBeforeClipping() {
        assertThrows(InvalidEffectException::class.java) {
            EditPlanner.normalizeOutputOverlays(
                outputDurationUs = 10 * SEC,
                overlays = listOf(
                    textOverlay(id = "t1", range = TimeRange(0, SEC)),
                    textOverlay(id = "t1", range = TimeRange(11 * SEC, 13 * SEC)),
                ),
            )
        }
    }

    @Test
    fun overlayEditSession_updatingOneOverlayLeavesTheOtherUntouchedAndPreservesOrder() {
        val session = OverlayEditSession()
        val first = textOverlay(id = "t1", range = TimeRange(0, SEC), text = "first")
        val second = textOverlay(id = "t2", range = TimeRange(SEC, 2 * SEC), text = "second")
        session.add(first)
        session.add(second)
        val updatedFirst = textOverlay(id = "t1", range = TimeRange(0, SEC), text = "first-updated")

        session.update(updatedFirst)

        assertEquals(listOf(updatedFirst, second), session.overlays.value)
    }

    @Test
    fun overlayEditSession_updatingWithAnIdCopiedFromAnotherOverlayOverwritesThatOverlaysSlot() {
        val session = OverlayEditSession()
        val first = textOverlay(id = "t1", range = TimeRange(0, SEC), text = "first")
        val second = textOverlay(id = "t2", range = TimeRange(SEC, 2 * SEC), text = "second")
        session.add(first)
        session.add(second)

        session.update(second.copy(id = first.id))

        assertEquals(
            listOf(second.copy(id = "t1"), second),
            session.overlays.value,
        )
    }

    @Test
    fun normalizeOutputOverlays_rangeEntirelyBeforeZeroIsDropped() {
        val result = EditPlanner.normalizeOutputOverlays(
            outputDurationUs = 10 * SEC,
            overlays = listOf(textOverlay(id = "t1", range = TimeRange(-3 * SEC, -1 * SEC))),
        )

        assertEquals(emptyList<OverlaySpec>(), result)
    }
}

@RunWith(Parameterized::class)
class InvalidOverlayTest(
    private val label: String,
    private val overlays: List<OverlaySpec>,
) {

    @Test
    fun validateOverlays_rejectsTheListWithInvalidEffect() {
        assertThrows(label, InvalidEffectException::class.java) {
            EditPlanner.validateOverlays(overlays)
        }
    }

    companion object {
        private fun case(label: String, vararg overlays: OverlaySpec) = arrayOf<Any>(label, overlays.toList())

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            case("blank id", textOverlay(id = "", range = TimeRange(0, SEC))),
            case("whitespace-only id", textOverlay(id = "   ", range = TimeRange(0, SEC))),
            case("duplicate id", textOverlay(id = "a", range = TimeRange(0, SEC)), textOverlay(id = "a", range = TimeRange(SEC, 2 * SEC))),
            case("zero-length range", textOverlay(range = TimeRange(SEC, SEC))),
            case("range starting after its end", textOverlay(range = TimeRange(2 * SEC, SEC))),
            case("blank text", textOverlay(text = "   ")),
            case("text position x below 0", textOverlay(style = TextOverlayStyle(positionX = -0.01f))),
            case("text position x above 1", textOverlay(style = TextOverlayStyle(positionX = 1.01f))),
            case("text position x NaN", textOverlay(style = TextOverlayStyle(positionX = Float.NaN))),
            case("text position x infinite", textOverlay(style = TextOverlayStyle(positionX = Float.POSITIVE_INFINITY))),
            case("text position y below 0", textOverlay(style = TextOverlayStyle(positionY = -0.01f))),
            case("text position y above 1", textOverlay(style = TextOverlayStyle(positionY = 1.01f))),
            case("text position y NaN", textOverlay(style = TextOverlayStyle(positionY = Float.NaN))),
            case("text position y infinite", textOverlay(style = TextOverlayStyle(positionY = Float.NEGATIVE_INFINITY))),
            case("text font size 0", textOverlay(style = TextOverlayStyle(fontSizePt = 0f))),
            case("text font size NaN", textOverlay(style = TextOverlayStyle(fontSizePt = Float.NaN))),
            case("text font size infinite", textOverlay(style = TextOverlayStyle(fontSizePt = Float.POSITIVE_INFINITY))),
            case("image position x below 0", imageOverlay(transform = OverlayTransform(positionX = -0.01f))),
            case("image position x above 1", imageOverlay(transform = OverlayTransform(positionX = 1.01f))),
            case("image position x NaN", imageOverlay(transform = OverlayTransform(positionX = Float.NaN))),
            case("image position x infinite", imageOverlay(transform = OverlayTransform(positionX = Float.POSITIVE_INFINITY))),
            case("image position y below 0", imageOverlay(transform = OverlayTransform(positionY = -0.01f))),
            case("image position y above 1", imageOverlay(transform = OverlayTransform(positionY = 1.01f))),
            case("image position y NaN", imageOverlay(transform = OverlayTransform(positionY = Float.NaN))),
            case("image position y infinite", imageOverlay(transform = OverlayTransform(positionY = Float.NEGATIVE_INFINITY))),
            case("image scale 0", imageOverlay(transform = OverlayTransform(scale = 0f))),
            case("image scale NaN", imageOverlay(transform = OverlayTransform(scale = Float.NaN))),
            case("image scale infinite", imageOverlay(transform = OverlayTransform(scale = Float.POSITIVE_INFINITY))),
            case("image alpha below 0", imageOverlay(transform = OverlayTransform(alpha = -0.01f))),
            case("image alpha above 1", imageOverlay(transform = OverlayTransform(alpha = 1.01f))),
            case("image alpha NaN", imageOverlay(transform = OverlayTransform(alpha = Float.NaN))),
            case("image alpha infinite", imageOverlay(transform = OverlayTransform(alpha = Float.POSITIVE_INFINITY))),
            case("image rotation NaN", imageOverlay(transform = OverlayTransform(rotationDegrees = Float.NaN))),
            case("image rotation infinite", imageOverlay(transform = OverlayTransform(rotationDegrees = Float.POSITIVE_INFINITY))),
        )
    }
}

private fun textOverlay(
    id: String = "t",
    range: TimeRange = TimeRange(0, SEC),
    text: String = "hello",
    style: TextOverlayStyle = TextOverlayStyle.Default,
): TextOverlay = TextOverlay(id = id, range = range, text = text, style = style)

private fun imageOverlay(
    id: String = "i",
    range: TimeRange = TimeRange(0, SEC),
    source: ImageSource = ImageSource("content://media/1"),
    transform: OverlayTransform = OverlayTransform(),
): ImageOverlay = ImageOverlay(id = id, range = range, source = source, transform = transform)
