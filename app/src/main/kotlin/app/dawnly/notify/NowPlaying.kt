package app.dawnly.notify

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler

/**
 * What a player on the phone is playing. The phone only tells an app with notification access, so
 * there is nothing to show without it.
 */
class NowPlaying(
    private val context: Context,
) {
    data class Track(
        val title: String,
        val artist: String,
        val playing: Boolean,
        val player: PendingIntent?,
        val art: Bitmap?,
    )

    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val listening = ComponentName(context, DawnlyListener::class.java)
    private var watched: MediaController? = null
    private var onChange: () -> Unit = {}

    private val callback =
        object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) = onChange()

            override fun onMetadataChanged(metadata: MediaMetadata?) = onChange()
        }

    private val changed =
        MediaSessionManager.OnActiveSessionsChangedListener {
            follow(it?.firstOrNull())
            onChange()
        }

    /** The session in front: the one the volume keys would reach. */
    private fun current(): MediaController? =
        try {
            sessions.getActiveSessions(listening).firstOrNull()
        } catch (_: SecurityException) {
            null
        }

    fun track(): Track? {
        val player = current() ?: return null
        val words = player.metadata?.description ?: return null
        return Track(
            words.title?.toString() ?: return null,
            words.subtitle?.toString().orEmpty(),
            player.playbackState?.state == PlaybackState.STATE_PLAYING,
            player.sessionActivity,
            (words.iconBitmap ?: player.metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART))?.let {
                // A widget's pictures travel between processes, so a small one is sent.
                Bitmap.createScaledBitmap(it, ART_PX, ART_PX, true)
            },
        )
    }

    fun playOrPause() {
        val player = current() ?: return
        if (player.playbackState?.state == PlaybackState.STATE_PLAYING) {
            player.transportControls.pause()
        } else {
            player.transportControls.play()
        }
    }

    fun watch(
        handler: Handler,
        change: () -> Unit,
    ) {
        onChange = change
        try {
            sessions.addOnActiveSessionsChangedListener(changed, listening, handler)
        } catch (_: SecurityException) {
            return
        }
        follow(current())
    }

    fun stop() {
        sessions.removeOnActiveSessionsChangedListener(changed)
        follow(null)
    }

    private fun follow(player: MediaController?) {
        watched?.unregisterCallback(callback)
        watched = player
        player?.registerCallback(callback)
    }

    private companion object {
        const val ART_PX = 128
    }
}
