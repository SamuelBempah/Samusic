package com.samusic.app.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionAuthorizationTest {

    @Test
    fun `own app and system media controllers are allowed`() {
        assertTrue(isControllerAllowed("com.samusic.app", "com.samusic.app", false, false, false))
        assertTrue(isControllerAllowed("com.android.systemui", "com.samusic.app", false, false, false))
        assertTrue(isControllerAllowed("com.google.android.projection.gearhead", "com.samusic.app", false, false, false))
    }

    @Test
    fun `automotive and trusted controllers keep working`() {
        assertTrue(isControllerAllowed("vendor.car", "com.samusic.app", false, true, false))
        assertTrue(isControllerAllowed("vendor.companion", "com.samusic.app", false, false, true))
        assertTrue(isControllerAllowed("vendor.trusted", "com.samusic.app", true, false, false))
    }

    @Test
    fun `an unknown third-party app is rejected`() {
        assertFalse(isControllerAllowed("com.example.malware", "com.samusic.app", false, false, false))
    }
}
