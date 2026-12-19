package com.christmasdream.launcher

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/**
 * Owns the launcher's optional full-screen video background.
 *
 * Uses a single Media3 player and a bounded playlist. The player is paused
 * whenever the launcher is not in the foreground and released with the
 * Activity. Only direct media URLs (MP4, HLS, DASH, etc.) are accepted here;
 * YouTube watch-page URLs are not direct media streams.
 */
class VideoBackgroundController(
    context: Context,
    private val playerView: PlayerView
) {
    private val appContext = context.applicationContext
    private var player: ExoPlayer? = null

    fun play(urls: List<String>) {
        val valid = urls.map(String::trim).filter { value ->
            value.startsWith("https://") || value.startsWith("http://")
        }.distinct().take(MAX_PLAYLIST_ITEMS)

        if (valid.isEmpty()) {
            stop()
            return
        }

        val exo = player ?: ExoPlayer.Builder(appContext).build().also {
            player = it
            playerView.player = it
            it.repeatMode = Player.REPEAT_MODE_ALL
            it.volume = 0f
            it.playWhenReady = false
        }

        exo.setMediaItems(valid.map { MediaItem.fromUri(Uri.parse(it)) })
        exo.prepare()
        exo.playWhenReady = true
        playerView.visibility = View.VISIBLE
    }

    fun resume() {
        player?.playWhenReady = true
    }

    fun pause() {
        player?.playWhenReady = false
    }

    fun stop() {
        player?.stop()
        playerView.visibility = View.GONE
    }

    fun release() {
        playerView.player = null
        player?.release()
        player = null
        playerView.visibility = View.GONE
    }

    companion object {
        private const val MAX_PLAYLIST_ITEMS = 12
    }
}
