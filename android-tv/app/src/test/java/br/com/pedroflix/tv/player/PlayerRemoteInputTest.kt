package br.com.pedroflix.tv.player

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerRemoteInputTest {
    @Test fun `up and down reopen hidden hud`() {
        assertEquals(
            PlayerRemoteCommand.SHOW_HUD,
            planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.ACTION_DOWN, controlsVisible = false)
        )
        assertEquals(
            PlayerRemoteCommand.SHOW_HUD,
            planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN, controlsVisible = false)
        )
    }

    @Test fun `left right and confirm keep hidden-controller shortcuts`() {
        assertEquals(
            PlayerRemoteCommand.SEEK_BACK,
            planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_DOWN, controlsVisible = false)
        )
        assertEquals(
            PlayerRemoteCommand.SEEK_FORWARD,
            planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, controlsVisible = false)
        )
        assertEquals(
            PlayerRemoteCommand.TOGGLE_PLAY_PAUSE,
            planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, controlsVisible = false)
        )
    }

    @Test fun `visible controller receives navigation keys for timeline and buttons`() {
        assertNull(planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.ACTION_DOWN, controlsVisible = true))
        assertNull(planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_DOWN, controlsVisible = true))
        assertNull(planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, controlsVisible = true))
    }

    @Test fun `media keys work regardless of hud visibility`() {
        assertEquals(PlayerRemoteCommand.PLAY, planPlayerRemoteCommand(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.ACTION_DOWN, true))
        assertEquals(PlayerRemoteCommand.PAUSE, planPlayerRemoteCommand(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.ACTION_DOWN, false))
        assertEquals(PlayerRemoteCommand.SEEK_BACK, planPlayerRemoteCommand(KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.ACTION_DOWN, true))
        assertEquals(PlayerRemoteCommand.SEEK_FORWARD, planPlayerRemoteCommand(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.ACTION_DOWN, true))
    }

    @Test fun `key up and unrelated keys are not planned`() {
        assertNull(planPlayerRemoteCommand(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_UP, controlsVisible = false))
        assertNull(planPlayerRemoteCommand(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN, controlsVisible = false))
    }
}
