package br.com.pedroflix.tv.player

import android.view.KeyEvent

internal enum class PlayerRemoteCommand {
    SHOW_HUD,
    SEEK_BACK,
    SEEK_FORWARD,
    TOGGLE_PLAY_PAUSE,
    PLAY,
    PAUSE
}

internal fun planPlayerRemoteCommand(
    keyCode: Int,
    action: Int,
    controlsVisible: Boolean
): PlayerRemoteCommand? {
    if (action != KeyEvent.ACTION_DOWN) return null
    return when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY -> PlayerRemoteCommand.PLAY
        KeyEvent.KEYCODE_MEDIA_PAUSE -> PlayerRemoteCommand.PAUSE
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK -> PlayerRemoteCommand.TOGGLE_PLAY_PAUSE

        KeyEvent.KEYCODE_MEDIA_REWIND -> PlayerRemoteCommand.SEEK_BACK
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> PlayerRemoteCommand.SEEK_FORWARD
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN -> if (controlsVisible) null else PlayerRemoteCommand.SHOW_HUD

        KeyEvent.KEYCODE_DPAD_LEFT -> if (controlsVisible) null else PlayerRemoteCommand.SEEK_BACK
        KeyEvent.KEYCODE_DPAD_RIGHT -> if (controlsVisible) null else PlayerRemoteCommand.SEEK_FORWARD
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER -> if (controlsVisible) null else PlayerRemoteCommand.TOGGLE_PLAY_PAUSE

        else -> null
    }
}
