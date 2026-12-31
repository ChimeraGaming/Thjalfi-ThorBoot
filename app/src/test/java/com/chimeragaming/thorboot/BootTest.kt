package com.chimeragaming.thorboot

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
