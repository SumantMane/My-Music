package com.mymusic.app

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var overlay: NeonToastOverlay? = null

    override fun onCreate() {
        super.onCreate()
        overlay = NeonToastOverlay(this)

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem == null || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
                // Inside the app the in-app toast handles it; outside, draw it over other apps.
                if (!AppState.foreground) {
                    overlay?.show(
                        mediaItem.mediaMetadata.title?.toString().orEmpty(),
                        mediaItem.mediaMetadata.artist?.toString()
                            ?.takeIf { it != "Unknown artist" }.orEmpty()
                    )
                }
            }
        })

        session = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        overlay?.removeNow()
        overlay = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
