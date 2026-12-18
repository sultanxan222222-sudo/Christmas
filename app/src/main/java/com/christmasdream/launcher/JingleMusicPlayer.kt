package com.christmasdream.launcher

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer

/** Background soundtrack using Media3 for broad Android audio-format support. */
class JingleMusicPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var player: ExoPlayer? = null
    private var requestedUri: String? = null
    private var playRequested = false
    private var fallbackAttempted = false

    @Synchronized
    fun start(customUri: String? = null) {
        playRequested = true
        val target = customUri?.takeIf { it.isNotBlank() }
            ?: "android.resource://${appContext.packageName}/${R.raw.jingle_bells}"

        val current = player
        if (current != null && requestedUri == target) {
            if (current.playbackState == Player.STATE_IDLE) current.prepare()
            current.play()
            return
        }

        releasePlayer()
        requestedUri = target
        fallbackAttempted = false
        createPlayer(target, isFallback = false)
    }

    private fun createPlayer(uri: String, isFallback: Boolean) {
        try {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()
            val created = ExoPlayer.Builder(appContext).build()
            player = created
            created.setAudioAttributes(audioAttributes, true)
            created.setHandleAudioBecomingNoisy(true)
            created.repeatMode = Player.REPEAT_MODE_ONE
            created.volume = 0.20f
            created.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    synchronized(this@JingleMusicPlayer) {
                        if (player !== created) return
                        if (!isFallback && !fallbackAttempted && playRequested) {
                            fallbackAttempted = true
                            releasePlayer()
                            val fallback = "android.resource://${appContext.packageName}/${R.raw.jingle_bells}"
                            requestedUri = fallback
                            createPlayer(fallback, isFallback = true)
                        } else {
                            releasePlayer()
                        }
                    }
                }
            })
            created.setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
            created.prepare()
            created.playWhenReady = playRequested
        } catch (_: Exception) {
            releasePlayer()
        }
    }

    @Synchronized
    fun pause() {
        playRequested = false
        try { player?.pause() } catch (_: Exception) { releasePlayer() }
    }

    @Synchronized
    fun stop() {
        playRequested = false
        releasePlayer()
    }

    @Synchronized
    fun release() {
        playRequested = false
        releasePlayer()
    }

    private fun releasePlayer() {
        val old = player
        player = null
        try { old?.release() } catch (_: Exception) { }
    }
}
