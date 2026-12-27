package yoglow.yogaassistant.integration.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun `parses core hands-free session commands`() {
        assertEquals(VoiceCommand.Pause, VoiceCommandParser.parse(listOf("please pause session")))
        assertEquals(VoiceCommand.Resume, VoiceCommandParser.parse(listOf("resume now")))
        assertEquals(VoiceCommand.NextPose, VoiceCommandParser.parse(listOf("next pose")))
        assertEquals(VoiceCommand.NextPose, VoiceCommandParser.parse(listOf("skip")))
        assertEquals(VoiceCommand.StopSession, VoiceCommandParser.parse(listOf("end session")))
        assertEquals(VoiceCommand.MuteVoice, VoiceCommandParser.parse(listOf("mute")))
        assertEquals(VoiceCommand.UnmuteVoice, VoiceCommandParser.parse(listOf("unmute voice")))
        assertEquals(VoiceCommand.GiveTip, VoiceCommandParser.parse(listOf("give me a tip")))
        assertEquals(VoiceCommand.ReadStatus, VoiceCommandParser.parse(listOf("what is my breathing status")))
    }

    @Test
    fun `unrecognized speech returns null safely`() {
        assertNull(VoiceCommandParser.parse(listOf("hello there", "")))
    }
}
