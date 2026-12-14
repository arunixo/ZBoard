package app.zenithboard.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiSkinTonesTest {

    @Test
    fun gesturesTakeATone() {
        assertTrue(EmojiSkinTones.applies(0x1F44D))
        assertTrue(EmojiSkinTones.applies(0x1F64F))
    }

    @Test
    fun facesDoNot() {
        assertFalse(EmojiSkinTones.applies(0x1F600))
        assertFalse(EmojiSkinTones.applies(0x2764))
    }

    @Test
    fun theDefaultToneReturnsTheEmojiUnchanged() {
        val thumbsUp = String(Character.toChars(0x1F44D))
        assertEquals(thumbsUp, EmojiSkinTones.apply(thumbsUp, SkinTone.DEFAULT))
    }

    @Test
    fun theDarkToneAppendsTheFitzpatrickModifier() {
        val thumbsUp = String(Character.toChars(0x1F44D))
        val toned = EmojiSkinTones.apply(thumbsUp, SkinTone.DARK)
        assertEquals(thumbsUp + String(Character.toChars(0x1F3FF)), toned)
        assertTrue(toned.codePointCount(0, toned.length) == 2)
    }

    @Test
    fun aToneIsNeverAppendedToANonTonableEmoji() {
        val face = String(Character.toChars(0x1F600))
        assertEquals(face, EmojiSkinTones.apply(face, SkinTone.MEDIUM))
    }
}
