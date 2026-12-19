package com.christmasdream.launcher

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.util.concurrent.ThreadLocalRandom

data class ChristmasTrack(val uri: String, val title: String)

/**
 * Playlist engine backed by Media3/ExoPlayer. Uses the same decoder stack as
 * Christmas Cinema and supports the formats exposed by the device's decoders.
 */
class ChristmasPlaylistPlayer(
    context: Context,
    private val onChanged: (playing: Boolean, position: Int, duration: Int, title: String) -> Unit
) {
    private val appContext = context.applicationContext
    val tracks = mutableListOf<ChristmasTrack>()
    var currentIndex = 0
        private set
    var shuffle = false
    var repeatAll = true
    var repeatOne = false
    private var volume = 0.8f
    private var player: ExoPlayer? = null
    var isPlaying = false
        private set

    val currentTrack: ChristmasTrack? get() = tracks.getOrNull(currentIndex)
    val position: Int get() = try { player?.currentPosition?.coerceAtLeast(0)?.toInt() ?: 0 } catch (_: Exception) { 0 }
    val duration: Int get() = try {
        val value = player?.duration ?: C.TIME_UNSET
        if (value == C.TIME_UNSET || value < 0) 0 else value.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    } catch (_: Exception) { 0 }

    fun play(index: Int = currentIndex) {
        if (tracks.isEmpty()) return
        currentIndex = index.coerceIn(0, tracks.lastIndex)
        releasePlayer()
        try {
            val attributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()
            val created = ExoPlayer.Builder(appContext).build()
            player = created
            created.setAudioAttributes(attributes, true)
            created.setHandleAudioBecomingNoisy(true)
            created.volume = volume
            created.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    if (player !== created) return
                    isPlaying = playing
                    publish()
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (player !== created) return
                    if (state == Player.STATE_ENDED) {
                        if (repeatOne) play(currentIndex) else next()
                    } else {
                        publish()
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (player !== created) return
                    isPlaying = false
                    publish()
                }
            })
            created.setMediaItem(MediaItem.fromUri(Uri.parse(tracks[currentIndex].uri)))
            created.prepare()
            created.play()
            isPlaying = false
            publish()
        } catch (_: Exception) {
            releasePlayer()
            isPlaying = false
            publish()
        }
    }

    fun toggle() {
        val p = player
        if (p == null) { play(); return }
        try {
            if (p.isPlaying || p.playWhenReady) p.pause() else p.play()
            isPlaying = p.isPlaying
        } catch (_: Exception) { play() }
        publish()
    }

    fun pause() {
        try { player?.pause() } catch (_: Exception) { }
        isPlaying = false
        publish()
    }

    fun next() {
        if (tracks.isEmpty()) return
        val nextIndex = if (shuffle && tracks.size > 1) {
            (currentIndex + ThreadLocalRandom.current().nextInt(1, tracks.size)) % tracks.size
        } else if (currentIndex < tracks.lastIndex) currentIndex + 1
        else if (repeatAll) 0 else currentIndex
        if (nextIndex == currentIndex && !repeatAll && !shuffle) {
            pause()
            seekTo(0)
            return
        }
        play(nextIndex)
    }

    fun previous() {
        if (tracks.isEmpty()) return
        if (position > 3000) { seekTo(0); return }
        play(if (currentIndex > 0) currentIndex - 1 else tracks.lastIndex)
    }

    fun setVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        try { player?.volume = volume } catch (_: Exception) { }
    }

    fun seekTo(value: Int) {
        try { player?.seekTo(value.coerceAtLeast(0).toLong()) } catch (_: Exception) { }
        publish()
    }

    fun remove(index: Int) {
        if (index !in tracks.indices) return
        val wasCurrent = index == currentIndex
        tracks.removeAt(index)
        if (tracks.isEmpty()) {
            releasePlayer()
            currentIndex = 0
            isPlaying = false
        } else if (wasCurrent) {
            currentIndex = index.coerceAtMost(tracks.lastIndex)
            play(currentIndex)
        } else if (index < currentIndex) {
            currentIndex--
        }
        publish()
    }

    fun publish() {
        onChanged(isPlaying, position, duration, currentTrack?.title ?: "Выберите праздничную музыку")
    }

    fun release() {
        releasePlayer()
        isPlaying = false
    }

    private fun releasePlayer() {
        val old = player
        player = null
        isPlaying = false
        try { old?.release() } catch (_: Exception) { }
    }
}
