package app.zenithboard.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun parsesATaggedVersion() {
        assertEquals(SemVer(2, 0, 0), SemVer.parse("v2.0.0"))
    }

    @Test
    fun parsesAnUntaggedVersion() {
        assertEquals(SemVer(2, 0, 0), SemVer.parse("2.0.0"))
    }

    @Test
    fun aTwoPartVersionDefaultsThePatch() {
        assertEquals(SemVer(2, 1, 0), SemVer.parse("2.1"))
    }

    @Test
    fun aBuildSuffixIsIgnored() {
        assertEquals(SemVer(2, 0, 0), SemVer.parse("v2.0.0-rc1"))
    }

    @Test
    fun versionsCompareNumerically() {
        assertTrue(SemVer(2, 0, 0) > SemVer(1, 9, 9))
        assertTrue(SemVer(2, 0, 0) < SemVer(2, 0, 1))
        assertTrue(SemVer(2, 10, 0) > SemVer(2, 9, 99))
    }

    @Test
    fun aTagWithoutNumbersReturnsNull() {
        assertNull(SemVer.parse("latest"))
        assertNull(SemVer.parse(null))
    }
}
