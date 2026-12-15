package app.zenithboard.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionPolicyTest {
    @Test
    fun `no cloud key means local only, whatever the switches say`() {
        assertEquals(
            SessionPolicy.ON_DEVICE_ONLY,
            resolveSessionPolicy(localOnlyMode = false, fieldIncognito = false, cloudInIncognito = false, hasCloudKey = false),
        )
        assertEquals(
            SessionPolicy.ON_DEVICE_ONLY,
            resolveSessionPolicy(localOnlyMode = false, fieldIncognito = false, cloudInIncognito = true, hasCloudKey = false),
        )
    }

    @Test
    fun `local-only mode hard-disables the cloud even with a key`() {
        assertEquals(
            SessionPolicy.ON_DEVICE_ONLY,
            resolveSessionPolicy(localOnlyMode = true, fieldIncognito = false, cloudInIncognito = true, hasCloudKey = true),
        )
    }

    @Test
    fun `a private field without the opt-in stays on device`() {
        assertEquals(
            SessionPolicy.ON_DEVICE_ONLY,
            resolveSessionPolicy(localOnlyMode = false, fieldIncognito = true, cloudInIncognito = false, hasCloudKey = true),
        )
    }

    @Test
    fun `the explicit opt-in unlocks cloud fallback for incognito fields`() {
        assertEquals(
            SessionPolicy.LOCAL_FIRST_CLOUD_FALLBACK,
            resolveSessionPolicy(localOnlyMode = false, fieldIncognito = true, cloudInIncognito = true, hasCloudKey = true),
        )
    }

    @Test
    fun `an open field with a key runs local first with cloud as fallback`() {
        assertEquals(
            SessionPolicy.LOCAL_FIRST_CLOUD_FALLBACK,
            resolveSessionPolicy(localOnlyMode = false, fieldIncognito = false, cloudInIncognito = false, hasCloudKey = true),
        )
    }
}
