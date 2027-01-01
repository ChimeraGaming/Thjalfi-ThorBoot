package com.chimeragaming.thorboot

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BootTest {
    private val stock = BootConfig.STOCK
    private val fast = BootConfig(Scripts.BLANK, true, false)

    @Test
    fun readsDeviceState() {
        val state = DeviceState.parse(
            "boot_id=abc\nmodel=AYN Thor\nfirmware=V1.0.0.377\nsdk=33\nanimation=${Scripts.DIR}/${Scripts.BLANK}\nfix=1\nboot_ms=8930",
        )!!
        assertEquals(fast, state.config)
        assertEquals(8930L, state.bootMillis)
        assertTrue(state.supported)
        assertFalse(state.guardTripped)
    }

    @Test
    fun anotherAnimationPathIsNotOurs() {
        val config = DeviceState.parse("boot_id=a\nanimation=/data/other.zip")!!.config
        assertNull(config.animation)
        assertTrue(config.otherAnimation)
    }

    @Test
    fun deniedRootGivesNoState() = assertNull(DeviceState.parse("Permission denied"))

    @Test
    fun missingBootTimeStaysUnknown() = assertNull(DeviceState.parse("boot_id=a\nboot_ms=")!!.bootMillis)

    @Test
    fun recordsSurviveSaving() {
        val record = BootRecord("abc", fast, 8930)
        assertEquals(record, BootRecord.decode(record.encode()))
        assertNull(BootRecord.decode("broken line"))
    }

    @Test
    fun statsOnlyUseMatchingSetup() {
        val records = listOf(BootRecord("a", stock, 18000), BootRecord("b", fast, 9000), BootRecord("c", stock, 19000))
        assertEquals(BootStats(2, 18500.0, 18000, 19000), BootStats.of(records, stock))
        assertNull(BootStats.of(emptyList(), stock))
    }

    @Test
    fun archiveEntriesAreStored() {
        val out = ByteArrayOutputStream()
        BootAnimationArchive(out).use { it.add("desc.txt", "1920 1080 30\n".toByteArray()) }
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use {
            val entry = it.nextEntry
            assertEquals("desc.txt", entry.name)
            assertEquals(ZipEntry.STORED, entry.method)
        }
    }

    @Test
    fun embeddedFilesHaveNoIndent() {
        assertTrue(Scripts.installFix.lines().contains("ro.hardware.egl=adreno"))
        assertTrue(Scripts.installFix.lines().contains("id=thorboot"))
        assertEquals(8, Scripts.installFix.lines().count { it.endsWith("EOF") || it.endsWith("'EOF'") })
    }

    private fun plan(seconds: Double, ending: Ending, fades: Boolean) = ImagePlan.create(seconds, ending, fades, fades, 1920, 1080)

    private fun length(plan: ImagePlan) = plan.description.parts.withIndex().sumOf { (i, part) ->
        val closing = plan.fadeOutFrames > 0 && i == plan.description.parts.lastIndex
        val frames = if (closing) plan.fadeOutFrames else if (i == 0) plan.fadeInFrames + 1 else 1
        part.count * (frames + part.pause)
    }

    @Test
    fun imageLastsTheChosenTime() {
        for (ending in listOf(Ending.FINISH, Ending.INTERRUPT)) for (fades in listOf(true, false)) for (seconds in listOf(1.0, 3.0, 4.5, 10.0)) {
            assertEquals("$ending $fades $seconds", (seconds * 30).toInt(), length(plan(seconds, ending, fades)))
        }
    }

    @Test
    fun onlyTheSecondPartCanBeEndless() {
        for (ending in Ending.entries) for (fades in listOf(true, false)) {
            plan(3.0, ending, fades).description.parts.forEachIndexed { i, part ->
                assertTrue(part.count > 0 || (ending == Ending.HOLD && i == 1))
            }
        }
    }

    @Test
    fun descriptionSurvivesWriting() {
        val description = plan(3.0, Ending.INTERRUPT, true).description
        assertEquals(description, Description.parse(description.encode()))
        assertNull(Description.parse("not a description"))
        assertNull(Description.parse("1920 1080 30\np x 0 part0"))
    }

    @Test
    fun videoLengthFollowsTrimAndSpeed() {
        assertEquals(90, VideoPlan.create(3.0, 1.0, 30, VideoEnding.FINISH).frames)
        assertEquals(45, VideoPlan.create(3.0, 2.0, 30, VideoEnding.FINISH).frames)
        assertEquals(2, VideoPlan.create(0.01, 1.0, 30, VideoEnding.FINISH).frames)
    }

    @Test
    fun everyVideoLayoutHasFramesForItsParts() {
        for (ending in VideoEnding.entries) {
            val plan = VideoPlan.create(1.0, 1.0, 30, ending)
            val used = (0 until plan.frames).map(plan::folder).toMutableSet()
            if (ending == VideoEnding.HOLD_LAST) used += "part1"
            val parts = plan.description(1920, 1080).parts
            assertEquals(parts.map { it.folder }.toSet(), used)
            parts.forEachIndexed { i, part -> assertTrue(part.count > 0 || i == 1) }
        }
    }

    @Test
    fun fadesStartAndEndDark() {
        val plan = VideoPlan.create(3.0, 1.0, 30, VideoEnding.FINISH)
        assertEquals(0f, plan.brightness(0, fadeIn = true, fadeOut = true))
        assertEquals(1f, plan.brightness(45, fadeIn = true, fadeOut = true))
        assertEquals(0f, plan.brightness(89, fadeIn = true, fadeOut = true))
        assertEquals(1f, plan.brightness(0, fadeIn = false, fadeOut = false))
    }

    @Test
    fun bottomAnimationIsPartOfTheSetup() {
        val both = BootConfig("custom-1.zip", true, false, "custom-2.zip")
        assertEquals(both, BootConfig.fromKey(both.key()))
        assertEquals(fast, BootConfig.fromKey("blank.zip:1:0"))
        assertEquals("custom-2.zip", DeviceState.parse("bottom=custom-2.zip\nboot_id=a")!!.config.bottom)
    }

    @Test
    fun readsWhatAndroidExpectsOfTheBottomScreen() {
        val dump = """
            mUniqueId=local:1
            mCurrentLayerStack=0
            mCurrentOrientation=1
            mCurrentLayerStackRect=Rect(0, 0 - 1920, 1080)
            mCurrentDisplayRect=Rect(0, 0 - 1920, 1080)
            mUniqueId=local:2
            mCurrentLayerStack=4
            mCurrentOrientation=1
            mCurrentLayerStackRect=Rect(0, 0 - 1240, 1080)
            mCurrentDisplayRect=Rect(0, -1 - 1240, 1079)
        """.trimIndent()
        assertEquals(ScreenState(4, 1, listOf(0, 0, 1240, 1080), listOf(0, -1, 1240, 1079)), ScreenState.parse(dump, 2))
        assertNull(ScreenState.parse(dump, 3))
    }

    @Test
    fun importedAnimationsMustSuitTheScreen() {
        fun check(text: String, screen: ThorScreen, vararg frames: Int) = Description.parse(text)!!.problemOn(screen, frames.toList())
        val good = "1920 1080 30\nc 1 0 part0\np 0 0 part1"
        assertNull(check(good, ThorScreen.TOP, 1, 120))
        assertNotNull(check(good, ThorScreen.TOP, 1, 121))
        assertNotNull(check(good, ThorScreen.BOTTOM, 1, 1))
        assertNull(check("1240 1080 30\nc 1 0 part0\np 0 0 part1", ThorScreen.BOTTOM, 1, 900))
        assertNull(check("1920 1080 30\nc 1 0 part0", ThorScreen.TOP, 1800))
        assertNotNull(check("1920 1080 30\nc 1 0 part0", ThorScreen.TOP, 1801))
        assertNotNull(check("1920 1080 30\np 1 2000000000 part0", ThorScreen.TOP, 1))
    }

    @Test
    fun topAnimationWaitsForTheBottomOne() {
        val file = java.io.File.createTempFile("top", ".zip")
        val own = Description(1920, 1080, 10, listOf(Part('c', 1, 0, "part0")))
        BootAnimationArchive(file.outputStream()).use { zip ->
            zip.add("desc.txt", own.encode().toByteArray())
            repeat(20) { zip.add("part0/%02d.png".format(it), byteArrayOf(it.toByte())) }
        }
        fun read() = AnimationReader(file).use { it.description to it.fixedSeconds }
        Lengths.match(file, 5.0)
        assertEquals(5.5, read().second, 0.01)
        assertEquals(Part('c', 1, 34, Lengths.HOLD), read().first.parts.last())
        AnimationReader(file).use { assertEquals(listOf("hold/00000.png"), it.frames.last().map { entry -> entry.name }) }
        // Changing the bottom again starts from the animation's own length.
        Lengths.match(file, 3.0)
        assertEquals(3.5, read().second, 0.01)
        Lengths.match(file, 1.0)
        assertEquals(own, read().first)
        file.delete()
    }

    @Test
    fun savedNamesAreSafeAsFileNames() {
        assertEquals("Untitled", SavedScreens.cleanName(" \n "))
        assertEquals(40, SavedScreens.cleanName("x".repeat(90)).length)
        assertEquals("___a_b.thorboot", SavedScreens.fileName(SavedScreen(java.io.File("x"), "../a/b")))
        assertEquals(PairInfo(1, "a=b"), PairInfo.parse("version=1\nname=a=b\n"))
        assertEquals(0, PairInfo.parse("junk").version)
    }
}
