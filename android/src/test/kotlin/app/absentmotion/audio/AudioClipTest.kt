package app.absentmotion.audio

import app.absentmotion.model.Layer
import app.absentmotion.model.XmlNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioClipTest {
    private fun clip(vararg attrs: Pair<String, String>) =
        AudioClip(Layer(XmlNode("audio", linkedMapOf("id" to "1", "startTime" to "0", "endTime" to "9999", "src" to "a.m4a", *attrs))), "a.m4a")

    @Test fun standaloneMixClipsKeepTheirTimelineOffsetAndTrackGain() {
        val layer = Layer(
            XmlNode(
                "audio",
                mapOf("id" to "2", "startTime" to "250", "endTime" to "1249", "src" to "b.m4a"),
                listOf(XmlNode("gain", mapOf("value" to "0.5"))),
            ),
        )
        val clip = AudioClip(layer, "b.m4a")
        assertEquals(250.0, clip.startMs.toDouble(), 0.0)
        assertEquals(1250.0, clip.endMs.toDouble(), 0.0)
        assertEquals(0.5f, clip.gainAt(500.0), 0.0001f)
    }

    @Test fun trackGainKeyframesSupportFadeInAndFadeOut() {
        val gain = XmlNode(
            "gain",
            mapOf("value" to "0.8"),
            listOf(
                XmlNode("kf", mapOf("t" to "0.000000", "v" to "0.0")),
                XmlNode("kf", mapOf("t" to "0.250000", "v" to "0.8")),
                XmlNode("kf", mapOf("t" to "0.750000", "v" to "0.8")),
                XmlNode("kf", mapOf("t" to "1.000000", "v" to "0.0")),
            ),
        )
        val layer = Layer(
            XmlNode(
                "audio",
                mapOf("id" to "3", "startTime" to "0", "endTime" to "1000", "src" to "fade.m4a"),
                listOf(gain),
            ),
        )
        val clip = AudioClip(layer, "fade.m4a")
        assertEquals(0f, clip.gainAt(0.0), 0.0001f)
        assertEquals(0.8f, clip.gainAt(250.0), 0.0001f)
        assertEquals(0.8f, clip.gainAt(500.0), 0.0001f)
        assertEquals(0f, clip.gainAt(1000.0), 0.0001f)
    }

    @Test fun aLoopWithoutAnEndUsesTheDecoderDurationWhenAvailable() {
        val open = clip("loop" to "true", "inTime" to "100")
        open.resolveDuration(400000)
        assertEquals(400.0, open.outMs, 0.0)
        assertEquals(150.0, open.wrap(450.0), 0.0)
        assertEquals(150.0, open.wrap(1050.0), 0.0)
        val bounded = clip("loop" to "true", "outTime" to "300")
        bounded.resolveDuration(400000)
        assertEquals(300.0, bounded.outMs, 0.0)
    }

    @Test fun aLoopWithoutAnEndPlaysOnInsteadOfRepeatingItsFirstBlock() {
        val open = clip("loop" to "true", "inTime" to "200")
        assertEquals(5000.0, open.wrap(5000.0), 1e-9)
        val span = open.span(0.0, 1024, 1000.0 / 48000, 0)!!
        assertTrue(span.step > 0)
        assertEquals(open.mediaAt(0.0), span.pos, 1e-9)
        val bounded = clip("loop" to "true", "inTime" to "200", "outTime" to "1200")
        assertEquals(200.0, bounded.wrap(5200.0), 1e-9)
        assertEquals(700.0, bounded.wrap(1700.0), 1e-9)
        assertEquals(5000.0, clip("outTime" to "1200").wrap(5000.0), 1e-9)
    }
}
