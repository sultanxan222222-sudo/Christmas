package com.christmasdream.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Non-blocking background soundtrack.
 * MediaPlayer preparation is always asynchronous so opening the video/MP3 player
 * or returning to the launcher cannot wait for audio decoding on the UI thread.
 */
class JingleMusicPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var hasAudioFocus = false
    private var playRequested = false
    private var prepared = false
    private var focusRequest: AudioFocusRequest? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        handler.post {
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> {
                    hasAudioFocus = true
                    player?.setVolume(0.20f, 0.20f)
                    if (playRequested && prepared) safeStart()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                    player?.setVolume(0.055f, 0.055f)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    try { player?.pause() } catch (_: Exception) { }
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    playRequested = false
                    try { player?.pause() } catch (_: Exception) { }
                    abandonFocus()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun requestFocus(): Boolean {
        if (hasAudioFocus) return true
        return try {
            val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusListener, handler)
                    .build()
                focusRequest = request
                audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                audioManager.requestAudioFocus(
                    focusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
            hasAudioFocus = granted
            granted
        } catch (_: Exception) { false }
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        if (!hasAudioFocus) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else audioManager.abandonAudioFocus(focusListener)
        } catch (_: Exception) { }
        hasAudioFocus = false
    }

    @Synchronized
    fun start(customUri: String? = null) {
        playRequested = true
        if (!requestFocus()) return
        if (player != null) {
            if (prepared) safeStart()
            return
        }
        try {
            prepared = false
            val created = MediaPlayer()
            player = created
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                created.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
            }
            if (customUri.isNullOrBlank()) {
                appContext.resources.openRawResourceFd(R.raw.jingle_bells).use { afd ->
                    created.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
            } else {
                created.setDataSource(appContext, Uri.parse(customUri))
            }
            created.isLooping = true
            created.setVolume(0.20f, 0.20f)
            created.setOnPreparedListener { media ->
                synchronized(this) {
                    if (player !== media) return@synchronized
                    prepared = true
                    if (playRequested) safeStart()
                }
            }
            created.setOnErrorListener { media, _, _ ->
                synchronized(this) {
                    if (player === media) {
                        playRequested = false
                        releasePlayer()
                        abandonFocus()
                    }
                }
                true
            }
            created.prepareAsync()
        } catch (_: Exception) {
            releasePlayer()
            playRequested = false
            abandonFocus()
        }
    }

    @Synchronized
    fun pause() {
        playRequested = false
        try { player?.let { if (it.isPlaying) it.pause() } } catch (_: Exception) { releasePlayer() }
        abandonFocus()
    }

    @Synchronized
    fun stop() {
        playRequested = false
        release()
    }

    @Synchronized
    fun release() {
        playRequested = false
        releasePlayer()
        abandonFocus()
    }

    private fun safeStart() {
        try {
            if (playRequested && prepared && hasAudioFocus) {
                player?.let { if (!it.isPlaying) it.start() }
            }
        } catch (_: Exception) {
            releasePlayer()
            abandonFocus()
        }
    }

    private fun releasePlayer() {
        val old = player
        player = null
        prepared = false
        try {
            old?.setOnPreparedListener(null)
            old?.setOnErrorListener(null)
            old?.release()
        } catch (_: Exception) { }
    }
}
