package com.christmasdream.launcher

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.ui.PlayerView

/**
 * Single bounded Media3 player for an optional full-screen launcher video background.
 * The playlist is only reset when its contents change; returning to the launcher resumes
 * the current item instead of restarting the playlist from the beginning.
 */
class VideoBackgroundController(
    context: Context,
    private val playerView: PlayerView
) {
    private val appContext = context.applicationContext
    private var player: ExoPlayer? = null
    private var activeUrls: List<String> = emptyList()

    fun play(urls: List<String>) {
        val valid = urls.map(String::trim).filter { value ->
            (value.startsWith("https://") || value.startsWith("http://")) &&
                (value.endsWith(".mp4", true) || value.contains(".m3u8", true) ||
                 value.contains(".mpd", true) || value.contains("mime=video", true))
        }.distinct().take(MAX_PLAYLIST_ITEMS)

        if (valid.isEmpty()) {
            stop()
            return
        }

        val exo = player ?: createPlayer()
        playerView.visibility = View.VISIBLE
        if (valid != activeUrls) {
            activeUrls = valid
            exo.setMediaItems(valid.map { MediaItem.fromUri(Uri.parse(it)) })
            exo.prepare()
        }
        exo.playWhenReady = true
    }

    private fun createPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_500, 8_000, 500, 1_000)
            .build()
        return ExoPlayer.Builder(appContext)
            .setLoadControl(loadControl)
            .build()
            .also {
                player = it
                playerView.player = it
                it.repeatMode = Player.REPEAT_MODE_ALL
                it.volume = 0f
                it.playWhenReady = false
            }
    }

    fun resume() {
        player?.playWhenReady = true
    }

    fun pause() {
        player?.playWhenReady = false
    }

    fun stop() {
        player?.stop()
        activeUrls = emptyList()
        playerView.visibility = View.GONE
    }

    fun release() {
        playerView.player = null
        player?.release()
        player = null
        activeUrls = emptyList()
        playerView.visibility = View.GONE
    }

    companion object {
        private const val MAX_PLAYLIST_ITEMS = 12
    }
}
