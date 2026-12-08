package sk.retaz.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.retaz.studio.core.Fairy
import sk.retaz.studio.core.Quantizer
import sk.retaz.studio.core.Upload
import sk.retaz.studio.scenes.Scenes

class ProtocolTest {
    private fun hex(b: ByteArray) = b.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    @Test fun powerOnPacket() {
        assertEquals("AA 02 01 01 AE", hex(Fairy.power(true)))
    }

    @Test fun packetsHaveValidChecksum() {
        listOf(Fairy.power(false), Fairy.color(120, 1000, 500), Fairy.scene(18, 800), Fairy.speed(50), Fairy.countdown(1800, false))
            .forEach { assertTrue(hex(it), Fairy.checksumOk(it)) }
    }

    @Test fun colorPacketLayout() {
        // AA 03 07 01 H(2) S(2) V(2) SUM
        assertEquals("AA 03 07 01 00 78 03 E8 01 F4", hex(Fairy.color(120, 1000, 500)).substringBeforeLast(" "))
    }

    @Test fun ledIndexIsColumnMajor() {
        assertEquals(0, Upload.ledIndex(0, 0, 20))
        assertEquals(21, Upload.ledIndex(1, 1, 20))
    }

    @Test fun quantizerMapsWhiteAndDark() {
        assertEquals(Fairy.COLOR_WHITE, Quantizer.byteOf(0xFFFFFF))
        assertEquals(Fairy.COLOR_OFF, Quantizer.byteOf(0x000000))
        assertEquals(0, Quantizer.byteOf(0xFF0000))
        assertEquals(60, Quantizer.byteOf(0x00FF00))
    }

    @Test fun sceneIdsUnique() {
        val ids = Scenes.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.size > 150)
    }
}
