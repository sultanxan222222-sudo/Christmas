package com.christmasdream.launcher

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.media.AudioTrack
import android.media.AudioFormat
import android.media.AudioManager
import java.util.Calendar
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

class MainActivity : Activity() {
    private val red = Color.rgb(36, 132, 190)
    private val deepRed = Color.rgb(7, 22, 43)
    private val wine = Color.rgb(24, 61, 91)
    private val white = Color.rgb(246, 252, 255)
    private val ivory = Color.rgb(220, 241, 252)
    private val gold = Color.rgb(119, 220, 255)
    private val sections = listOf("Главная", "Галерея", "Фильмы", "ТВ", "Игры", "Приложения", "Музыка", "Карточки", "Настройки")
    private val symbols = mapOf("Главная" to "⌂", "Фильмы" to "🎬", "ТВ" to "📺", "Игры" to "🎮", "Приложения" to "▦", "Галерея" to "▧", "Карточки" to "＋", "Музыка" to "♫", "Настройки" to "⚙")
    private var selected = "Главная"
    private lateinit var content: LinearLayout
    private lateinit var nav: LinearLayout
    private lateinit var snow: SnowView
    private lateinit var wallpaperView: ImageView
    private val wallpaperPrefs by lazy { getSharedPreferences("christmas_dream_settings", MODE_PRIVATE) }
    private val wallpaperRequestCode = 4107
    private val videoWallpaperRequestCode = 4109
    private var wallpaperVideoPlayer: ExoPlayer? = null
    private var wallpaperVideoView: PlayerView? = null
    private var loadedVideoWallpaperUri: String? = null
    private val musicRequestCode = 4108
    private lateinit var rootFrame: FrameLayout
    private val newYearHandler = Handler(Looper.getMainLooper())
    private var newYearOverlay: NewYearCelebrationView? = null
    private var santaTts: TextToSpeech? = null
    private var ttsReady = false
    private val musicPlayer by lazy { JingleMusicPlayer(applicationContext) }
    private var iceClock: IceClockView? = null
    private var tvClockText: TextView? = null
    private var tvDateText: TextView? = null
    private var tvAppShelf: LinearLayout? = null
    private val tvClockTicker = object : Runnable {
        override fun run() {
            val now = Date()
            tvClockText?.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val date = SimpleDateFormat("EEE, d MMM", Locale("ru")).format(now)
            tvDateText?.text = date.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("ru")) else it.toString() }
            if (!isFinishing) newYearHandler.postDelayed(this, 30_000L)
        }
    }
    private var wifiQuickButton: ImageView? = null
    private var wifiReceiverRegistered = false
    private val wifiStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { refreshWifiQuickButton() }
    }
    private var tvDashboard = false
    private var usbReceiverRegistered = false
    private var usbDialogShown = false
    private val usbStorageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_MEDIA_MOUNTED -> {
                    newYearHandler.postDelayed({
                        if (!isFinishing && isUsbStorageMounted()) showUsbMusicDialog()
                    }, 700L)
                }
                Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_EJECT, Intent.ACTION_MEDIA_BAD_REMOVAL -> {
                    usbDialogShown = false
                }
            }
        }
    }
    private val newYearCheck = object : Runnable {
        override fun run() {
            checkNewYearMoment()
            if (!isFinishing) newYearHandler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = deepRed
        window.navigationBarColor = deepRed
        buildUi()
        santaTts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) santaTts?.language = Locale("ru", "RU")
        }
    }

    override fun onResume() {
        super.onResume()
        newYearHandler.removeCallbacks(newYearCheck)
        newYearHandler.post(newYearCheck)
        if (wallpaperPrefs.getBoolean("jingle_music_enabled", true)) musicPlayer.start(wallpaperPrefs.getString("custom_music_uri", null))
        if (tvDashboard) startVideoWallpaperIfConfigured()
        if (tvDashboard) {
            newYearHandler.removeCallbacks(tvClockTicker)
            tvClockTicker.run()
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(wifiStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(wifiStateReceiver, filter)
        }
        wifiReceiverRegistered = true
        val usbFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(usbStorageReceiver, usbFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(usbStorageReceiver, usbFilter)
        }
        usbReceiverRegistered = true
        refreshWifiQuickButton()
    }

    override fun onStop() {
        if (wifiReceiverRegistered) {
            try { unregisterReceiver(wifiStateReceiver) } catch (_: Exception) { }
            wifiReceiverRegistered = false
        }
        if (usbReceiverRegistered) {
            try { unregisterReceiver(usbStorageReceiver) } catch (_: Exception) { }
            usbReceiverRegistered = false
        }
        super.onStop()
    }


    override fun onPause() {
        newYearHandler.removeCallbacks(newYearCheck)
        newYearHandler.removeCallbacks(tvClockTicker)
        musicPlayer.pause()
        wallpaperVideoPlayer?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        newYearHandler.removeCallbacks(newYearCheck)
        santaTts?.stop()
        santaTts?.shutdown()
        santaTts = null
        musicPlayer.release()
        wallpaperVideoView?.player = null
        wallpaperVideoPlayer?.release()
        wallpaperVideoPlayer = null
        wallpaperVideoView = null
        loadedVideoWallpaperUri = null
        super.onDestroy()
    }

    private fun isUsbStorageMounted(): Boolean {
        return try {
            val manager = getSystemService(Context.STORAGE_SERVICE) as android.os.storage.StorageManager
            manager.storageVolumes.any { volume ->
                volume.isRemovable && volume.state == android.os.Environment.MEDIA_MOUNTED
            }
        } catch (_: Exception) { false }
    }

    private fun showUsbMusicDialog() {
        if (usbDialogShown || isFinishing) return
        usbDialogShown = true
        AlertDialog.Builder(this)
            .setTitle("🎄 USB-флешка подключена")
            .setMessage("На флешке может быть ваша праздничная музыка. Открыть рождественский MP3-плеер и выбрать песни?")
            .setPositiveButton("Открыть музыку") { _, _ ->
                startActivity(Intent(this, ChristmasMusicActivity::class.java)
                    .putExtra(ChristmasMusicActivity.EXTRA_OPEN_USB_PICKER, true))
            }
            .setNegativeButton("Позже", null)
            .setOnDismissListener { usbDialogShown = false }
            .show()
    }

    private fun checkNewYearMoment() {
        val now = Calendar.getInstance()
        // Run at 12:00 local TV time on 31 December 2026.
        val isNewYearMoment = now.get(Calendar.YEAR) == 2026 &&
            now.get(Calendar.MONTH) == Calendar.DECEMBER &&
            now.get(Calendar.DAY_OF_MONTH) == 31 &&
            now.get(Calendar.HOUR_OF_DAY) == 12 &&
            now.get(Calendar.MINUTE) == 0
        val key = "new_year_celebration_2026"
        if (isNewYearMoment && wallpaperPrefs.getBoolean("new_year_enabled", true) && !wallpaperPrefs.getBoolean(key, false)) {
            wallpaperPrefs.edit().putBoolean(key, true).apply()
            startNewYearCelebration()
        }
    }

    private fun playIconTick() = playUiChime(glass = false)

    // Short, bright crystal resonance: a light spoon tap against a thin glass rim.
    private fun playGlassClink() = playUiChime(glass = true)

    private fun playUiChime(glass: Boolean) {
        try {
            val sampleRate = 22050
            val durationMs = if (glass) 340 else 78
            val count = sampleRate * durationMs / 1000
            val pcm = ShortArray(count) { index ->
                val t = index.toDouble() / sampleRate
                val sample = if (glass) {
                    val attack = (1.0 - kotlin.math.exp(-t * 420.0))
                    val body =
                        0.78 * kotlin.math.sin(2.0 * Math.PI * 2140.0 * t) * kotlin.math.exp(-t * 10.5) +
                        0.55 * kotlin.math.sin(2.0 * Math.PI * 2790.0 * t) * kotlin.math.exp(-t * 13.0) +
                        0.32 * kotlin.math.sin(2.0 * Math.PI * 3560.0 * t) * kotlin.math.exp(-t * 16.0) +
                        0.16 * kotlin.math.sin(2.0 * Math.PI * 4280.0 * t) * kotlin.math.exp(-t * 19.0)
                    body * attack
                } else {
                    val envelope = kotlin.math.exp(-t * 42.0)
                    (kotlin.math.sin(2.0 * Math.PI * 1180.0 * t) +
                        0.22 * kotlin.math.sin(2.0 * Math.PI * 1770.0 * t)) * envelope
                }
                (sample * (if (glass) 0.28 else 0.12) * Short.MAX_VALUE).toInt().toShort()
            }
            val track = AudioTrack(
                AudioManager.STREAM_MUSIC, sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, pcm.size * 2, AudioTrack.MODE_STATIC
            )
            track.write(pcm, 0, pcm.size)
            track.play()
            newYearHandler.postDelayed({
                try { track.stop() } catch (_: Exception) { }
                track.release()
            }, durationMs.toLong() + 180L)
        } catch (_: Exception) { }
    }

    private fun playIceBell(durationMs: Int) {
        try {
            val sampleRate = 22050
            val count = sampleRate * durationMs / 1000
            val pcm = ShortArray(count) { index ->
                val t = index.toDouble() / sampleRate
                val decay = kotlin.math.exp(-4.2 * t)
                val fundamental = kotlin.math.sin(2.0 * Math.PI * 880.0 * t)
                val overtone = 0.52 * kotlin.math.sin(2.0 * Math.PI * 1320.0 * t)
                val shimmer = 0.24 * kotlin.math.sin(2.0 * Math.PI * 1760.0 * t)
                ((fundamental + overtone + shimmer) / 1.76 * decay * 0.48 * Short.MAX_VALUE).toInt().toShort()
            }
            val track = AudioTrack(
                AudioManager.STREAM_MUSIC, sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, pcm.size * 2, AudioTrack.MODE_STATIC
            )
            track.write(pcm, 0, pcm.size)
            track.play()
            newYearHandler.postDelayed({
                try { track.stop() } catch (_: Exception) { }
                track.release()
            }, durationMs.toLong() + 250L)
        } catch (_: Exception) { }
    }

    private fun startNewYearCelebration() {
        if (newYearOverlay != null) return
        newYearOverlay = NewYearCelebrationView(this)
        rootFrame.addView(newYearOverlay, FrameLayout.LayoutParams(-1, -1))
        newYearOverlay?.bringToFront()
        // Three distinct bell chimes, followed by a cheerful spoken greeting.
        newYearHandler.postDelayed({ playIceBell(520) }, 0L)
        newYearHandler.postDelayed({ playIceBell(520) }, 850L)
        newYearHandler.postDelayed({ playIceBell(760) }, 1700L)
        newYearHandler.postDelayed({
            if (ttsReady) {
                val params = android.os.Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.82f)
                }
                santaTts?.setPitch(0.78f)
                santaTts?.setSpeechRate(0.88f)
                santaTts?.speak("Хо-хо-хо! С Новым годом!", TextToSpeech.QUEUE_FLUSH, params, "christmas_new_year_greeting")
            }
        }, 2600L)
        newYearHandler.postDelayed({
            newYearOverlay?.let { rootFrame.removeView(it) }
            newYearOverlay = null
        }, 20_000L)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, radius: Int = 22, stroke: Int = 0x22FFFFFF): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun gradient(colors: IntArray, radius: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = dp(radius).toFloat() }

    private fun glass(radius: Int = 20, focused: Boolean = false): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (focused)
                intArrayOf(0xF52C83B5.toInt(), 0xF01B527D.toInt(), 0xF5163455.toInt())
            else
                intArrayOf(0xD92C506B.toInt(), 0xD0223D57.toInt(), 0xD5162B42.toInt())
        ).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(if (focused) 3 else 1), if (focused) 0xFF54DFFF.toInt() else 0x668FCDEB)
        }

    private fun label(value: String, size: Float, color: Int = white, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun buildUi() {
        if (isTvDevice()) {
            buildTvUi()
            return
        }
        val frame = FrameLayout(this)
        rootFrame = frame
        wallpaperView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Фоновое изображение лаунчера"
            val defaultResource = if (resources.configuration.screenWidthDp >= 600)
                R.drawable.christmas_background_tv else R.drawable.christmas_background_phone
            val saved = wallpaperPrefs.getString("custom_wallpaper_uri", null)
            if (saved != null) {
                try { setImageURI(android.net.Uri.parse(saved)) }
                catch (_: Exception) { setImageResource(defaultResource) }
            } else setImageResource(defaultResource)
        }
        frame.addView(wallpaperView, FrameLayout.LayoutParams(-1, -1))
        frame.addView(View(this).apply { setBackgroundColor(0x77070D18) }, FrameLayout.LayoutParams(-1, -1))
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(12))
            setBackgroundColor(Color.TRANSPARENT)
        }
        frame.addView(shell, FrameLayout.LayoutParams(-1, -1))

        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        brand.addView(label("✦ CHRISTMAS DREAM ✦", 20f, gold, true))
        brand.addView(label("РОЖДЕСТВО НАЧИНАЕТСЯ ДОМА", 9f, ivory, true))
        header.addView(brand)
        val date = SimpleDateFormat("d MMMM", Locale("ru")).format(Date())
        header.addView(label("❄  $date  ❄", 13f, white, true))
        iceClock = IceClockView(this, wallpaperPrefs.getInt("ice_clock_skin", 0))
        header.addView(iceClock, LinearLayout.LayoutParams(dp(66), dp(66)).apply { leftMargin = dp(8) })
        wifiQuickButton = ImageView(this).apply {
            setImageResource(R.drawable.ic_wifi)
            imageTintList = android.content.res.ColorStateList.valueOf(white)
            scaleType = ImageView.ScaleType.FIT_CENTER
            isFocusable = true
            isClickable = true
            contentDescription = "Управление Wi-Fi: включить или выключить"
            background = shape(0xAA315A50.toInt(), 26, gold)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { toggleWifi() }
        }
        header.addView(wifiQuickButton, LinearLayout.LayoutParams(dp(54), dp(54)).apply { leftMargin = dp(7) })
        val settingsButton = label("⚙", 23f, gold, true).apply {
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            contentDescription = "Открыть системные настройки телевизора"
            background = shape(0xAA59351F.toInt(), 26, gold)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setOnClickListener { openTvSettings() }
        }
        header.addView(settingsButton, LinearLayout.LayoutParams(dp(54), dp(54)).apply { leftMargin = dp(7) })
        shell.addView(header)

        val garland = TextView(this).apply {
            text = "✦  ●  ✧  ●  ✦  ●  ✧  ●  ✦  ●  ✧  ●  ✦"
            textSize = 17f
            setTextColor(gold)
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(5))
        }
        shell.addView(garland)

        nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val navScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(nav)
        }
        shell.addView(navScroll)

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(24))
        }
        val scroller = ScrollView(this).apply { isFillViewport = true; clipToPadding = false; addView(content) }
        shell.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))

        // Foreground snowfall is transparent and non-clickable; remote controls pass through.
        snow = SnowView()
        frame.addView(snow, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        render()
    }

    private fun isTvDevice(): Boolean {
        return resources.configuration.screenWidthDp >= 600 ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    /**
     * TV-only dashboard. The phone layout intentionally remains on its existing code path.
     * All navigation remains ordinary Android views so DPAD focus works on older TCL firmware.
     */
    private fun buildTvUi() {
        tvDashboard = true
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val screenWidth = resources.configuration.screenWidthDp.coerceAtLeast(600)
        val screenHeight = resources.configuration.screenHeightDp.coerceAtLeast(480)
        val scale = screenHeight / 576f
        val frame = FrameLayout(this)
        rootFrame = frame
        wallpaperView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Рождественский зимний фон"
            val saved = wallpaperPrefs.getString("custom_wallpaper_uri", null)
            if (saved != null) {
                try { setImageURI(android.net.Uri.parse(saved)) }
                catch (_: Exception) { setImageResource(R.drawable.christmas_background_tv) }
            } else setImageResource(R.drawable.christmas_background_tv)
        }
        frame.addView(wallpaperView, FrameLayout.LayoutParams(-1, -1))
        wallpaperVideoView = PlayerView(this).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            setKeepContentOnPlayerReset(true)
            setShutterBackgroundColor(Color.TRANSPARENT)
            alpha = 0f
            isFocusable = false
            isClickable = false
            contentDescription = "Зацикленное новогоднее видео на фоне"
        }
        frame.addView(wallpaperVideoView, FrameLayout.LayoutParams(-1, -1))
        frame.addView(View(this).apply { setBackgroundColor(0x33030A18) }, FrameLayout.LayoutParams(-1, -1))

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((screenWidth * 0.013f).toInt(), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.TRANSPARENT)
        }
        frame.addView(shell, FrameLayout.LayoutParams(-1, -1))

        nav = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0x77445A73, 0x66304460, 0x77202F49)
            ).apply {
                cornerRadius = dp((screenHeight * 0.032f).toInt()).toFloat()
                setStroke(dp(1), 0x88D9F1FF.toInt())
            }
            setPadding(dp(5), dp(10), dp(5), dp(9))
            elevation = dp(12).toFloat()
        }
        shell.addView(nav, LinearLayout.LayoutParams((screenWidth * 0.095f).toInt(), (screenHeight * 0.86f).toInt()).apply {
            rightMargin = (screenWidth * 0.013f).toInt()
        })
        // Keep the full-height sidebar inside the TV screen; do not shift it upward.
        nav.translationY = 0f

        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        shell.addView(main, LinearLayout.LayoutParams(0, -1, 1f))

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (screenHeight * 0.455f).toInt(), dp(6), dp(18))
            setBackgroundColor(Color.TRANSPARENT)
        }
        val scroller = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(content)
        }
        main.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))

        val timeHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        tvClockText = label("20:45", 28f * scale, white, true).apply {
            setShadowLayer(dp((screenHeight * 0.014f).toInt()).toFloat(), 0f, 0f, 0xFF45BFFF.toInt())
        }
        tvDateText = label("Сб, 6 дек.", 13f * scale, 0xFFE8F4FF.toInt(), false).apply {
            setPadding((screenWidth * 0.008f).toInt(), 0, 0, 0)
        }
        timeHeader.addView(tvClockText)
        timeHeader.addView(View(this).apply { setBackgroundColor(0x88D8E9F8.toInt()) },
            LinearLayout.LayoutParams(dp(1), (screenHeight * 0.05f).toInt()).apply {
                leftMargin = (screenWidth * 0.008f).toInt()
                rightMargin = (screenWidth * 0.008f).toInt()
            })
        timeHeader.addView(tvDateText)
        frame.addView(timeHeader, FrameLayout.LayoutParams(-2, (screenHeight * 0.06f).toInt(), Gravity.TOP or Gravity.START).apply {
            leftMargin = (screenWidth * 0.042f).toInt()
            topMargin = (screenHeight * 0.035f).toInt()
        })

        val quickActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun utilityIcon(iconRes: Int, description: String, action: () -> Unit): ImageView =
            ImageView(this).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(white)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(9), dp(9), dp(9), dp(9))
                isFocusable = true
                isClickable = true
                contentDescription = description
                background = null
                setOnClickListener { action() }
                setOnFocusChangeListener { v, focused ->
                    v.background = if (focused) tvUtilityBackground(true) else null
                    v.animate().scaleX(if (focused) 1.08f else 1f)
                        .scaleY(if (focused) 1.08f else 1f).setDuration(130L).start()
                }
            }
        val utilitySize = (screenHeight * 0.052f).toInt()
        val utilityGap = (screenWidth * 0.012f).toInt()
        fun utilityTile(iconRes: Int, description: String, caption: String, action: () -> Unit): LinearLayout {
            val icon = utilityIcon(iconRes, description, action)
            if (iconRes == R.drawable.ic_wifi) wifiQuickButton = icon
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(icon, LinearLayout.LayoutParams(utilitySize, utilitySize))
                addView(label(caption, 8.5f, 0xFFF2FAFF.toInt(), true).apply {
                    gravity = Gravity.CENTER
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                }, LinearLayout.LayoutParams(-1, dp(18)))
            }
        }
        quickActions.addView(utilityTile(R.drawable.ic_wifi, "Управление Wi-Fi", "Wi-Fi", ::toggleWifi),
            LinearLayout.LayoutParams(dp(utilitySize + 12), -2).apply { rightMargin = utilityGap })
        quickActions.addView(utilityTile(R.drawable.ic_settings, "Системные настройки телевизора", "Настройки", ::openTvSettings),
            LinearLayout.LayoutParams(dp(utilitySize + 12), -2).apply { rightMargin = utilityGap })
        quickActions.addView(utilityTile(R.drawable.ic_power, "Вернуться к штатному экрану TCL", "Выход", ::returnToStock),
            LinearLayout.LayoutParams(dp(utilitySize + 12), -2))
        frame.addView(quickActions, FrameLayout.LayoutParams(-2, (screenHeight * 0.105f).toInt(), Gravity.TOP or Gravity.END).apply {
            rightMargin = (screenWidth * 0.025f).toInt()
            topMargin = (screenHeight * 0.015f).toInt()
        })

        snow = SnowView()
        frame.addView(snow, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        refreshWifiQuickButton()
        applyTvClockSkin()
        renderTv()
    }

    private fun applyTvClockSkin() {
        val skin = wallpaperPrefs.getInt("ice_clock_skin", 0)
        val colors = intArrayOf(
            0xFFFFFFFF.toInt(),
            0xFFE5F4FF.toInt(),
            0xFFFFE0A6.toInt(),
            0xFFB8F4FF.toInt()
        )
        val glow = intArrayOf(
            0xFF42CFFF.toInt(),
            0xFFB7E8FF.toInt(),
            0xFFFFB94D.toInt(),
            0xFF65E8FF.toInt()
        )
        tvClockText?.setTextColor(colors[skin.coerceIn(0, colors.lastIndex)])
        tvClockText?.setShadowLayer(dp(9).toFloat(), 0f, 0f, glow[skin.coerceIn(0, glow.lastIndex)])
        tvDateText?.setTextColor(colors[skin.coerceIn(0, colors.lastIndex)])
    }

    private fun tvUtilityBackground(focused: Boolean): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (focused) intArrayOf(0xEE1A719C.toInt(), 0xEE123D65.toInt())
            else intArrayOf(0xAA203B56.toInt(), 0x9920334B.toInt())
        ).apply {
            cornerRadius = dp(16).toFloat()
            setStroke(dp(if (focused) 2 else 1), if (focused) 0xFF62DFFF.toInt() else 0x668ED7F5)
        }

    private fun tvCardBackground(focused: Boolean): android.graphics.drawable.Drawable {
        val glass = resources.getDrawable(R.drawable.tile_ice_bg, theme)
        if (!focused) return glass
        val glow = resources.getDrawable(R.drawable.tile_focus_border, theme)
        return android.graphics.drawable.LayerDrawable(arrayOf(glass, glow))
    }

    private fun renderTv() {
        nav.removeAllViews()
        val menu = listOf(
            Triple("Главная", "⌂", "Главная"),
            Triple("ТВ", "▣", "Телевидение"),
            Triple("Фильмы", "▤", "Фильмы"),
            Triple("Игры", "♟", "Игры"),
            Triple("Музыка", "♫", "Музыка"),
            Triple("Все приложения", "▦", "Все установленные приложения"),
            Triple("Настройки", "⚙", "Настройки")
        )
        menu.forEach { (target, glyph, description) ->
            val active = selected == target
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                background = tvSidebarBackground(active)
                contentDescription = description
                setPadding(dp(1), dp(1), dp(1), dp(1))
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(tvSidebarIcon(target))
                    // Preserve the complete full-color Blender icon in the sidebar.
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    adjustViewBounds = true
                    setPadding(dp(1), dp(1), dp(1), dp(1))
                    contentDescription = description
                }, LinearLayout.LayoutParams(dp(42), dp(42)))
                addView(label(target, 8.5f, if (active) 0xFF9CEBFF.toInt() else 0xFFF3F8FF.toInt(), true).apply {
                    gravity = Gravity.CENTER
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                    maxLines = 2
                    minLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(-1, dp(20)))
            }
            item.setOnClickListener {
                playGlassClink()
                if (target == "Музыка") startActivity(Intent(this, ChristmasMusicActivity::class.java))
                else { selected = target; renderTv() }
            }
            item.setOnFocusChangeListener { v, focused ->
                if (focused) playIconTick()
                v.background = tvSidebarBackground(active || focused)
                v.animate().scaleX(if (focused) 1.09f else 1f).scaleY(if (focused) 1.09f else 1f)
                    .setDuration(130L).start()
            }
            item.id = View.generateViewId()
            nav.addView(item, LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(2)
                bottomMargin = dp(2)
            })
        }
        val more = label("⋮", 25f, 0xFFF3F8FF.toInt(), true).apply {
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            contentDescription = "Дополнительные настройки"
            background = tvSidebarBackground(false)
            setOnClickListener { playGlassClink(); showTvQuickSettings() }
            setOnFocusChangeListener { v, focused ->
                if (focused) playIconTick()
                v.background = tvSidebarBackground(focused)
            }
        }
        nav.addView(more, LinearLayout.LayoutParams(-1, (resources.configuration.screenHeightDp.coerceAtLeast(480) * 0.055f).toInt()).apply { topMargin = dp(5) })

        content.removeAllViews()
        if (selected != "Главная") {
            tvAppShelf?.let { rootFrame.removeView(it) }
            tvAppShelf = null
        }
        when (selected) {
            "Главная" -> tvHome()
            "Настройки" -> settings()
            "Карточки" -> cardsManager()
            "Галерея" -> gallerySection()
            else -> appSection(selected)
        }
    }


    private fun tvSidebarIcon(target: String): Int = when (target) {
        "Главная" -> R.drawable.sidebar_home
        "ТВ" -> R.drawable.sidebar_tv
        "Фильмы" -> R.drawable.sidebar_movies
        "Сериалы" -> R.drawable.sidebar_movies
        "Игры" -> R.drawable.sidebar_games
        "Музыка" -> R.drawable.sidebar_music
        "Все приложения" -> R.drawable.sidebar_apps
        "Настройки" -> R.drawable.sidebar_settings
        else -> R.drawable.sidebar_apps
    }

    private fun tvCategoryIcon(target: String): Int = when (target) {
        "ТВ" -> R.drawable.category_tv
        "Фильмы" -> R.drawable.category_movies
        "Сериалы" -> R.drawable.sidebar_movies
        "Игры" -> R.drawable.category_games
        "Музыка" -> R.drawable.category_music
        "Фото" -> R.drawable.ic_photo
        else -> R.drawable.category_apps
    }

    private fun tvSidebarBackground(active: Boolean): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (active) intArrayOf(0xDD1C6D91.toInt(), 0xCC143B61.toInt())
            else intArrayOf(0x552E4D68, 0x3320334A)
        ).apply {
            cornerRadius = dp(14).toFloat()
            setStroke(dp(if (active) 2 else 1), if (active) 0xFF69DFFF.toInt() else 0x227FC6E7)
        }

    private fun showTvQuickSettings() {
        val musicEnabled = wallpaperPrefs.getBoolean("jingle_music_enabled", true)
        val options = arrayOf(
            "Сменить фоновое изображение",
            "Выбрать новогоднее видео для фона",
            "Отключить видеофон",
            "Фоновая музыка: " + if (musicEnabled) "ВКЛ" else "ВЫКЛ",
            "Выбрать дизайн ледяных часов",
            "Управление карточками"
        )
        AlertDialog.Builder(this)
            .setTitle("Дополнительное меню")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> chooseWallpaper()
                    1 -> chooseVideoWallpaper()
                    2 -> clearVideoWallpaper()
                    3 -> toggleMusic()
                    4 -> chooseClockSkin()
                    5 -> { selected = "Карточки"; renderTv() }
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun tvHome() {
        content.removeAllViews()
        tvAppShelf?.let { rootFrame.removeView(it) }
        tvAppShelf = null
        val screenWidth = resources.configuration.screenWidthDp.coerceAtLeast(600)
        val screenHeight = resources.configuration.screenHeightDp.coerceAtLeast(480)
        val scale = screenHeight / 576f
        val cardHeight = dp(124)
        val cardWidth = dp(145)
        val rail = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val categories = listOf(
            Triple("ТВ", "▣", "Телевидение"),
            Triple("Фильмы", "◉", "Кино"),
            Triple("Сериалы", "▶", "Сериалы"),
            Triple("Игры", "♟", "Игры"),
            Triple("Музыка", "♫", "Музыка"),
            Triple("Фото", "▧", "Фото"),
            Triple("Приложения", "▦", "Приложения")
        )
        categories.forEach { (name, glyph, description) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = tvCardBackground(false)
                setPadding(dp(9), dp(9), dp(9), dp(8))
                isFocusable = true
                isClickable = true
                elevation = dp(7).toFloat()
                contentDescription = description
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(tvCategoryIcon(name))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = android.content.res.ColorStateList.valueOf(0xFFF7FBFF.toInt())
                    contentDescription = description
                }, LinearLayout.LayoutParams(dp(62), 0, 1f))
                addView(label(name, 16f * scale, white, true).apply {
                    gravity = Gravity.CENTER
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(-1, (screenHeight * 0.043f).toInt()))
            }
            card.setOnClickListener {
                playGlassClink()
                selected = when (name) {
                    "Фото" -> "Галерея"
                    "Сериалы" -> "Фильмы"
                    else -> name
                }
                if (name == "Музыка") startActivity(Intent(this, ChristmasMusicActivity::class.java))
                else renderTv()
            }
            card.setOnFocusChangeListener { v, focused ->
                if (focused) playIconTick()
                v.background = tvCardBackground(focused)
                v.animate().scaleX(if (focused) 1.055f else 1f).scaleY(if (focused) 1.055f else 1f)
                    .translationZ(if (focused) dp(10).toFloat() else 0f)
                    .setDuration(150L).start()
            }
            if (row.childCount == 0 && nav.childCount > 0) card.nextFocusLeftId = nav.getChildAt(0).id
            row.addView(card, LinearLayout.LayoutParams(cardWidth, cardHeight).apply {
                rightMargin = dp(10)
                bottomMargin = dp(7)
            })
        }
        rail.addView(row)
        content.addView(rail, LinearLayout.LayoutParams(-1, cardHeight + dp(12)))

        val allApps = installedApps()
        val popularTokens = listOf("youtube", "netflix", "prime", "disney", "megogo", "spotify", "apple tv")
        val popular = allApps.filter { app ->
            val n = app.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            popularTokens.any { n.contains(it) }
        }
        val pinned = pinnedApps()
        val appList = (pinned + popular + allApps).distinctBy { it.activityInfo.packageName }.take(7)
        val shelf = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setBackgroundColor(Color.TRANSPARENT)
        }
        shelf.addView(label("Популярные приложения", 15f * scale, white, true).apply {
            setPadding(dp(2), 0, 0, (screenHeight * 0.012f).toInt())
        }, LinearLayout.LayoutParams(-1, (screenHeight * 0.03f).toInt()))
        if (appList.isEmpty()) {
            shelf.addView(label("Установленные приложения появятся здесь автоматически.", 12f * scale, white))
        } else {
            val appRail = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                overScrollMode = View.OVER_SCROLL_NEVER
            }
            val appRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            appList.forEach { info ->
                val appName = info.loadLabel(packageManager).toString()
                val appCard = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = tvCardBackground(false)
                    setPadding(dp(9), dp(7), dp(7), dp(7))
                    isFocusable = true
                    isClickable = true
                    elevation = dp(4).toFloat()
                    contentDescription = "Открыть " + appName + ". Удерживайте, чтобы управлять карточкой."
                    val icon = try { info.loadIcon(packageManager) } catch (_: Exception) { null }
                    val iconSize = (screenHeight * 0.055f).toInt()
                    addView(ImageView(this@MainActivity).apply {
                        if (icon != null) setImageDrawable(icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription = appName
                    }, LinearLayout.LayoutParams(iconSize, iconSize).apply { rightMargin = dp(7) })
                    addView(label(appName, 10.5f * scale, white, true).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        maxLines = 2
                        minLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                }
                appCard.setOnClickListener { playGlassClink(); launch(info.activityInfo.packageName) }
                appCard.setOnLongClickListener { showAppCardMenu(info, false); true }
                appCard.setOnFocusChangeListener { v, focused ->
                    if (focused) playIconTick()
                    v.background = tvCardBackground(focused)
                    v.animate().scaleX(if (focused) 1.045f else 1f).scaleY(if (focused) 1.045f else 1f)
                        .setDuration(130L).start()
                }
                if (appRow.childCount == 0 && nav.childCount > 0) appCard.nextFocusLeftId = nav.getChildAt(0).id
                appRow.addView(appCard, LinearLayout.LayoutParams(dp(126), dp(68)).apply {
                    rightMargin = dp(10)
                    bottomMargin = dp(5)
                })
            }
            appRail.addView(appRow)
            shelf.addView(appRail, LinearLayout.LayoutParams(-1, (screenHeight * 0.105f).toInt()))
        }
        tvAppShelf = shelf
        rootFrame.addView(shelf, FrameLayout.LayoutParams(-1, (screenHeight * 0.165f).toInt(), Gravity.BOTTOM).apply {
            leftMargin = (screenWidth * 0.0325f).toInt()
            rightMargin = (screenWidth * 0.012f).toInt()
            bottomMargin = (screenHeight * 0.05f).toInt()
        })
        snow.bringToFront()

        val pinnedSections = wallpaperPrefs.getStringSet("home_card_sections", emptySet()) ?: emptySet()
        if (pinnedSections.isNotEmpty()) {
            heading("МОИ РАЗДЕЛЫ")
            pinnedSections.sorted().forEach { section ->
                actionCard("✦  " + section, action = {
                    if (section == "Музыка") startActivity(Intent(this, ChristmasMusicActivity::class.java))
                    else { selected = section; renderTv() }
                }, longAction = { removeHomeSection(section) })
            }
        }
        row.post {
            if (row.childCount > 0) row.getChildAt(0).requestFocus()
        }
    }

    private fun render() {
        if (tvDashboard) {
            renderTv()
            return
        }
        nav.removeAllViews()
        sections.forEach { section ->
            val active = selected == section
            val chip = label("${symbols[section]}  $section", 13f, if (active) red else white, true)
            chip.background = shape(if (active) white else 0x44FFFFFF, 18, if (active) gold else 0x66FFFFFF)
            chip.setPadding(dp(13), dp(10), dp(13), dp(10))
            chip.isFocusable = true
            chip.isClickable = true
            chip.setOnClickListener { if (section == "Музыка") startActivity(Intent(this, ChristmasMusicActivity::class.java)) else { selected = section; render() } }
            chip.setOnFocusChangeListener { v, focused ->
                if (focused) v.background = shape(white, 18, gold)
                else v.background = shape(if (active) white else 0x44FFFFFF, 18, if (active) gold else 0x66FFFFFF)
                chip.setTextColor(if (active || focused) red else white)
            }
            nav.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(7) })
        }
        content.removeAllViews()
        when (selected) {
            "Главная" -> home()
            "Настройки" -> settings()
            "Карточки" -> cardsManager()
            "Галерея" -> gallerySection()
            else -> appSection(selected)
        }
    }

    private fun heading(value: String) {
        content.addView(label(value, 17f, gold, true).apply { setPadding(dp(2), dp(10), 0, dp(9)) })
    }

    private fun home() {
        val wide = resources.configuration.screenWidthDp >= 600
        val hero = FrameLayout(this).apply {
            background = shape(0xA51B1520.toInt(), 26, 0x99FFFFFF.toInt())
            clipToOutline = true
            elevation = dp(8).toFloat()
        }
        val tree = ImageView(this).apply {
            setImageResource(R.drawable.christmas_tree_feature)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Пышная рождественская ёлка с красными и золотыми украшениями"
        }
        hero.addView(tree, FrameLayout.LayoutParams(if (wide) dp(300) else dp(178), -1, Gravity.END or Gravity.CENTER_VERTICAL))
        val copy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(8), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xF00B101B.toInt(), 0xB80B101B.toInt(), 0x000B101B)
            )
        }
        copy.addView(label("ЗИМА, КОТОРАЯ\nОЖИВАЕТ ДОМА", if (wide) 25f else 19f, white, true))
        copy.addView(label("Пусть каждый вечер будет\nнаполнен теплом и чудом.", 12f, Color.rgb(255, 224, 185), true).apply {
            setPadding(0, dp(7), 0, dp(10))
        })
        copy.addView(label("✦  ДОБРО ПОЖАЛОВАТЬ  ✦", 9f, deepRed, true).apply {
            background = shape(gold, 14)
            setPadding(dp(12), dp(7), dp(12), dp(7))
        })
        hero.addView(copy, FrameLayout.LayoutParams(if (wide) dp(310) else dp(220), -1, Gravity.START or Gravity.CENTER_VERTICAL))
        content.addView(hero, LinearLayout.LayoutParams(-1, if (wide) dp(270) else dp(236)).apply { bottomMargin = dp(8) })

        heading("ВАШЕ ПРАЗДНИЧНОЕ ПРОСТРАНСТВО")
        content.addView(label("Выберите, чем наполнить этот зимний вечер", 11f, ivory).apply {
            setPadding(dp(2), 0, 0, dp(9))
        })
        val items = listOf(
            Triple("Фильмы", "▣", "Большой экран и любимые истории"),
            Triple("ТВ", "▤", "Ваши приложения для просмотра"),
            Triple("Игры", "♟", "Время для весёлых побед"),
            Triple("Приложения", "▦", "Вся ваша коллекция"),
            Triple("Галерея", "▧", "Фотографии и изображения"),
            Triple("Карточки", "＋", "Настроить главный экран"),
            Triple("Музыка", "♫", "Ваш праздничный MP3-плеер"),
            Triple("Настройки", "⚙", "Оформление и управление")
        )
        val columns = if (wide) 4 else 2
        items.chunked(columns).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEachIndexed { index, item ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = glass(20)
                    setPadding(dp(14), dp(12), dp(10), dp(12))
                    isFocusable = true
                    isClickable = true
                    elevation = dp(4).toFloat()
                }
                card.addView(label(item.second, 27f, gold, true))
                card.addView(label(item.first.uppercase(Locale.getDefault()), 10f, gold, true).apply { setPadding(0, dp(3), 0, dp(3)) })
                card.addView(label(item.third, 10f, Color.rgb(238, 218, 203)).apply { maxLines = 2 })
                card.setOnClickListener { if (item.first == "Музыка") startActivity(Intent(this, ChristmasMusicActivity::class.java)) else { selected = item.first; render() } }
                card.setOnFocusChangeListener { v, focused ->
                    v.background = glass(20, focused)
                    v.scaleX = if (focused) 1.035f else 1f
                    v.scaleY = if (focused) 1.035f else 1f
                }
                row.addView(card, LinearLayout.LayoutParams(0, dp(if (wide) 126 else 116), 1f).apply {
                    rightMargin = dp(6); leftMargin = dp(3); bottomMargin = dp(8)
                })
            }
            if (group.size < columns) row.addView(View(this), LinearLayout.LayoutParams(0, dp(116), (columns - group.size).toFloat()))
            content.addView(row)
        }
        heading("МОИ КАРТОЧКИ")
        content.addView(label("Здесь отображаются только выбранные тобой приложения и разделы. Остальные приложения остаются в общем меню.", 11f, ivory))
        actionCard("⚙  Управление карточками") { selected = "Карточки"; render() }
        val pinned = pinnedApps()
        if (pinned.isEmpty()) {
            content.addView(label("Пока нет выбранных приложений. Открой «Управление карточками», чтобы добавить нужные.", 12f, ivory))
        } else {
            appGrid(pinned, homeCardsOnly = true)
        }
        val pinnedSections = wallpaperPrefs.getStringSet("home_card_sections", emptySet()) ?: emptySet()
        pinnedSections.forEach { section ->
            actionCard(
                "✦  $section",
                action = { if (section == "Музыка") startActivity(Intent(this, ChristmasMusicActivity::class.java)) else { selected = section; render() } },
                longAction = { removeHomeSection(section) }
            )
        }
    }

    private fun cardsManager() {
        heading("УПРАВЛЕНИЕ КАРТОЧКАМИ")
        content.addView(label("Здесь можно добавлять и убирать карточки приложений и разделов. Удаление карточки не удаляет само приложение.", 12f, ivory))
        actionCard("＋  ДОБАВИТЬ карточку приложения") { manageHomeCards(true) }
        actionCard("−  УБРАТЬ карточку приложения") { manageHomeCards(false) }
        actionCard("＋  ДОБАВИТЬ карточку раздела") { manageHomeSections(true) }
        actionCard("−  УБРАТЬ карточку раздела") { manageHomeSections(false) }
        heading("УЖЕ ДОБАВЛЕНО")
        val pins = pinnedApps()
        if (pins.isEmpty()) content.addView(label("Карточки приложений пока не добавлены.", 12f, ivory))
        else appGrid(pins, homeCardsOnly = true)
        val pinnedSections = wallpaperPrefs.getStringSet("home_card_sections", emptySet()) ?: emptySet()
        if (pinnedSections.isEmpty()) content.addView(label("Карточки разделов пока не добавлены.", 12f, ivory))
        else pinnedSections.sorted().forEach { section ->
            actionCard(
                "✦  $section",
                action = { if (section == "Музыка") startActivity(Intent(this, ChristmasMusicActivity::class.java)) else { selected = section; render() } },
                longAction = { removeHomeSection(section) }
            )
        }
    }

    private fun gallerySection() {
        heading("ВАША ГАЛЕРЕЯ")
        content.addView(label("Откройте фотографии и изображения из памяти телевизора или с подключённого USB-накопителя.", 12f, ivory))
        val galleryApps = installedApps().filter { info ->
            val n = (info.loadLabel(packageManager).toString() + " " + info.activityInfo.packageName).lowercase(Locale.getDefault())
            listOf("gallery", "photos", "photo", "галере", "фото", "image").any { n.contains(it) }
        }
        if (galleryApps.isNotEmpty()) {
            heading("УСТАНОВЛЕННЫЕ ПРИЛОЖЕНИЯ")
            appGrid(galleryApps)
        }
        actionCard("▧  ОТКРЫТЬ ФОТОГАЛЕРЕЮ") { openGalleryPicker() }
        actionCard("▧  Выбрать изображение из памяти или USB") { openGalleryPicker() }
        content.addView(label("Если отдельное приложение «Галерея» не установлено или скрыто производителем телевизора, Android откроет системный выбор изображений. Это позволит просматривать доступные фотографии.", 11f, ivory))
    }

    private fun openGalleryPicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try {
            startActivity(Intent.createChooser(intent, "Открыть галерею"))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_PICK).apply { type = "image/*" })
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, "На телевизоре нет доступного приложения для просмотра изображений", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun orderedPinnedPackages(pins: Set<String>): MutableList<String> {
        val saved = wallpaperPrefs.getString("home_card_order", "").orEmpty()
            .split("|").filter { it.isNotBlank() && it in pins }
        val ordered = saved.distinct().toMutableList()
        val missing = pins.filter { it !in ordered }.sortedBy { pkg ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString().lowercase(Locale.getDefault()) }.getOrDefault(pkg)
        }
        ordered.addAll(missing)
        return ordered
    }

    private fun pinnedApps(): List<android.content.pm.ResolveInfo> {
        val pins = wallpaperPrefs.getStringSet("home_card_packages", emptySet()) ?: emptySet()
        val byPackage = installedApps().associateBy { it.activityInfo.packageName }
        return orderedPinnedPackages(pins).mapNotNull { byPackage[it] }
    }

    private fun saveHomePins(pins: Set<String>, order: List<String> = orderedPinnedPackages(pins)) {
        wallpaperPrefs.edit()
            .putStringSet("home_card_packages", pins)
            .putString("home_card_order", order.filter { it in pins }.distinct().joinToString("|"))
            .apply()
    }

    private fun moveHomeCard(pkg: String, direction: Int) {
        val pins = wallpaperPrefs.getStringSet("home_card_packages", emptySet()) ?: emptySet()
        val order = orderedPinnedPackages(pins)
        val index = order.indexOf(pkg)
        val target = index + direction
        if (index < 0 || target !in order.indices) return
        val item = order[index]
        order[index] = order[target]
        order[target] = item
        saveHomePins(pins, order)
        render()
    }

    private fun manageHomeCards(add: Boolean) {
        val apps = installedApps()
        if (apps.isEmpty()) return
        val current = (wallpaperPrefs.getStringSet("home_card_packages", emptySet()) ?: emptySet()).toMutableSet()
        val search = android.widget.EditText(this).apply {
            hint = "Поиск приложения"
            setSingleLine(true)
            textSize = 15f
            setTextColor(ivory)
            setHintTextColor(0xFFBFAE9D.toInt())
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = shape(0xFF342632.toInt(), 14, 0x66D9B66F)
        }
        val adapter = android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, mutableListOf())
        val list = android.widget.ListView(this).apply {
            this.adapter = adapter
            divider = android.graphics.drawable.ColorDrawable(0x557A5A43)
            dividerHeight = dp(1)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        var visibleApps = emptyList<android.content.pm.ResolveInfo>()
        fun refreshList() {
            val query = search.text?.toString()?.trim()?.lowercase(Locale.getDefault()).orEmpty()
            visibleApps = apps.filter { info ->
                val pkg = info.activityInfo.packageName
                val allowed = if (add) pkg !in current else pkg in current
                allowed && (query.isEmpty() ||
                    info.loadLabel(packageManager).toString().lowercase(Locale.getDefault()).contains(query) ||
                    pkg.lowercase(Locale.getDefault()).contains(query))
            }
            adapter.clear()
            adapter.addAll(visibleApps.map { info ->
                val name = info.loadLabel(packageManager).toString()
                if (add) "＋   $name" else "−   $name"
            })
            adapter.notifyDataSetChanged()
        }
        list.setOnItemClickListener { _, _, position, _ ->
            val info = visibleApps.getOrNull(position) ?: return@setOnItemClickListener
            val pkg = info.activityInfo.packageName
            val order = orderedPinnedPackages(current)
            if (add) {
                current.add(pkg)
                order.add(pkg)
            } else {
                current.remove(pkg)
                order.remove(pkg)
            }
            saveHomePins(current, order)
            refreshList()
            android.widget.Toast.makeText(this,
                if (add) "Карточка добавлена на главный экран" else "Карточка убрана. Приложение осталось установленным.",
                android.widget.Toast.LENGTH_SHORT).show()
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = refreshList()
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        refreshList()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(search, LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(8) })
            addView(list, LinearLayout.LayoutParams(-1, dp(330)))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (add) "Добавить карточки на главный экран" else "Убрать карточки с главного экрана")
            .setView(panel)
            .setNegativeButton("Готово", null)
            .create()
        dialog.show()
    }

    private fun removeHomeSection(section: String) {
        AlertDialog.Builder(this)
            .setTitle("Убрать карточку раздела?")
            .setMessage("Раздел «$section» исчезнет только с главного экрана. Сам раздел и его содержимое останутся доступны в меню.")
            .setPositiveButton("Убрать с главного экрана") { _, _ ->
                val current = (wallpaperPrefs.getStringSet("home_card_sections", emptySet()) ?: emptySet()).toMutableSet()
                current.remove(section)
                wallpaperPrefs.edit().putStringSet("home_card_sections", current).apply()
                render()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun manageHomeSections(add: Boolean) {
        val available = sections.filter { it != "Главная" }
        val current = (wallpaperPrefs.getStringSet("home_card_sections", emptySet()) ?: emptySet()).toMutableSet()
        val candidates = if (add) available.filter { it !in current } else available.filter { it in current }
        if (candidates.isEmpty()) {
            android.widget.Toast.makeText(this, if (add) "Все разделы уже добавлены" else "Добавленных разделов нет", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(if (add) "Добавить карточку раздела" else "Убрать карточку раздела")
            .setItems(candidates.toTypedArray()) { _, which ->
                val section = candidates[which]
                if (add) current.add(section) else current.remove(section)
                wallpaperPrefs.edit().putStringSet("home_card_sections", current).apply()
                render()
            }.setNegativeButton("Отмена", null).show()
    }

    private fun refreshWifiQuickButton() {
        val manager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val enabled = try { manager?.isWifiEnabled == true } catch (_: Exception) { false }
        wifiQuickButton?.imageTintList = android.content.res.ColorStateList.valueOf(
            if (enabled) 0xFFFFFFFF.toInt() else 0xFF9BAFC2.toInt()
        )
        wifiQuickButton?.contentDescription = if (enabled) "Wi-Fi включён. Нажмите, чтобы выключить" else "Wi-Fi выключен. Нажмите, чтобы включить"
    }

    @Suppress("DEPRECATION")
    private fun toggleWifi() {
        val manager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && manager != null) {
                manager.isWifiEnabled = !manager.isWifiEnabled
                refreshWifiQuickButton()
            } else {
                val panel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
                startActivity(Intent(panel))
            }
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (_: Exception) { }
        }
    }

    private fun openTvSettings() {
        try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (_: Exception) { }
        }
    }

    private fun chooseClockSkin() {
        val names = arrayOf("Красный лёд — красный циферблат и голубые стрелки", "Снежный кристалл — белый лёд и серебро", "Ледяной механизм — красное стекло и синие шестерёнки", "Волшебные часы — морозное сияние")
        AlertDialog.Builder(this).setTitle("Дизайн часов").setSingleChoiceItems(names, wallpaperPrefs.getInt("ice_clock_skin", 0)) { dialog, which ->
            wallpaperPrefs.edit().putInt("ice_clock_skin", which).apply()
            iceClock?.skin = which
            iceClock?.invalidate()
            applyTvClockSkin()
            dialog.dismiss()
        }.setNegativeButton("Отмена", null).show()
    }

    private fun toggleMusic() {
        val enabled = !wallpaperPrefs.getBoolean("jingle_music_enabled", true)
        wallpaperPrefs.edit().putBoolean("jingle_music_enabled", enabled).apply()
        if (enabled && !isFinishing) musicPlayer.start(wallpaperPrefs.getString("custom_music_uri", null)) else musicPlayer.stop()
        render()
    }

    private fun toggleNewYear() {
        val enabled = !wallpaperPrefs.getBoolean("new_year_enabled", true)
        wallpaperPrefs.edit().putBoolean("new_year_enabled", enabled).apply()
        render()
    }

    private fun appSection(section: String) {
        val subtitle = when (section) {
            "Фильмы" -> "ОТКРОЙТЕ ПРИЛОЖЕНИЕ ДЛЯ ПРОСМОТРА ФИЛЬМОВ"
            "Сериалы" -> "ПРИЛОЖЕНИЯ ДЛЯ СЕРИАЛОВ И СЕЗОНОВ"
            "ТВ" -> "ПРИЛОЖЕНИЯ ДЛЯ ТЕЛЕВИДЕНИЯ"
            "Игры" -> "ВАШИ ИГРЫ"
            else -> "ВСЕ УСТАНОВЛЕННЫЕ ПРИЛОЖЕНИЯ"
        }
        heading(subtitle)
        if (section == "Фильмы") {
            actionCard("🎬   Открыть Christmas Cinema — выбрать фильм") {
                startActivity(Intent(this, ChristmasCinemaActivity::class.java))
            }
            content.addView(label("Поддерживаются видео с USB-флешки и из памяти устройства. Выбирай несколько файлов, чтобы создать очередь просмотра.", 12f, ivory).apply {
                setPadding(dp(4), dp(6), dp(4), dp(10))
            })
        }
        val apps = installedApps().filter { app ->
            val name = app.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            when (section) {
                "Фильмы" -> listOf("youtube", "netflix", "кино", "ivi", "окко", "кинопоиск", "премьер", "видео", "медиа").any { name.contains(it) }
                "Сериалы" -> listOf("сериал", "series", "season", "netflix", "ivi", "окко", "кинопоиск", "премьер").any { name.contains(it) }
                "ТВ" -> listOf("tv", "телев", "iptv", "эфир", "канал").any { name.contains(it) }
                "Игры" -> try { packageManager.getApplicationInfo(app.activityInfo.packageName, 0).category == android.content.pm.ApplicationInfo.CATEGORY_GAME } catch (_: Exception) { false }
                else -> true
            }
        }
        if (apps.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = shape(ivory, 22, 0xFFFFDCA7.toInt())
                setPadding(dp(18), dp(24), dp(18), dp(24))
            }
            empty.addView(label("🎄", 34f, red, true).apply { gravity = Gravity.CENTER })
            empty.addView(label("Пока здесь пусто", 19f, red, true).apply { gravity = Gravity.CENTER })
            empty.addView(label("Подходящие установленные приложения появятся в этом разделе автоматически.", 13f, wine).apply { gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER })
            content.addView(empty)
            return
        }
        appGrid(apps.take(60))
    }

    private fun appGrid(apps: List<android.content.pm.ResolveInfo>, homeCardsOnly: Boolean = false) {
        if (apps.isEmpty()) {
            content.addView(label("Пока нет установленных приложений.", 13f, ivory))
            return
        }
        val columns = when {
            resources.configuration.screenWidthDp >= 900 -> 6
            resources.configuration.screenWidthDp >= 600 -> 5
            resources.configuration.screenWidthDp >= 400 -> 3
            else -> 2
        }
        apps.chunked(columns).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { info ->
                val appName = info.loadLabel(packageManager).toString()
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = glass(19)
                    setPadding(dp(7), dp(10), dp(7), dp(8))
                    isFocusable = true
                    isFocusableInTouchMode = false
                    isClickable = true
                    elevation = dp(3).toFloat()
                    contentDescription = "Открыть приложение $appName. Удерживайте, чтобы управлять карточкой на главном экране."
                }
                val iconFrame = FrameLayout(this).apply {
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(0xB85B3442.toInt(), 0xA52B2634.toInt())
                    ).apply {
                        cornerRadius = dp(15).toFloat()
                        setStroke(dp(1), 0x77E7C88D)
                    }
                }
                val icon = try { info.loadIcon(packageManager) } catch (_: Exception) { null }
                iconFrame.addView(ImageView(this).apply {
                    if (icon != null) setImageDrawable(icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = appName
                }, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER))
                card.addView(iconFrame, LinearLayout.LayoutParams(dp(54), dp(54)).apply {
                    bottomMargin = dp(7)
                })
                card.addView(label(appName, 11f, ivory, true).apply {
                    gravity = Gravity.CENTER
                    maxLines = 2
                    minLines = 2
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(-1, -2))
                card.setOnClickListener { launch(info.activityInfo.packageName) }
                var remoteLongPressHandled = false
                card.setOnKeyListener { _, keyCode, event ->
                    val selectKey = keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                        keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                    if (!selectKey) return@setOnKeyListener false
                    when (event.action) {
                        android.view.KeyEvent.ACTION_DOWN -> {
                            if (event.repeatCount > 0 && event.eventTime - event.downTime >= 450L && !remoteLongPressHandled) {
                                remoteLongPressHandled = true
                                showAppCardMenu(info, homeCardsOnly)
                                true
                            } else remoteLongPressHandled
                        }
                        android.view.KeyEvent.ACTION_UP -> {
                            val consumed = remoteLongPressHandled
                            remoteLongPressHandled = false
                            consumed
                        }
                        else -> remoteLongPressHandled
                    }
                }
                card.setOnLongClickListener {
                    showAppCardMenu(info, homeCardsOnly)
                    true
                }
                card.setOnFocusChangeListener { v, focused ->
                    v.background = glass(19, focused)
                    v.animate().scaleX(if (focused) 1.045f else 1f)
                        .scaleY(if (focused) 1.045f else 1f)
                        .translationZ(if (focused) dp(5).toFloat() else 0f)
                        .setDuration(140L).start()
                }
                row.addView(card, LinearLayout.LayoutParams(0, dp(112), 1f).apply {
                    rightMargin = dp(5)
                    leftMargin = dp(2)
                    bottomMargin = dp(8)
                })
            }
            if (group.size < columns) row.addView(View(this), LinearLayout.LayoutParams(0, dp(112), (columns - group.size).toFloat()))
            content.addView(row)
        }
    }

    private fun showAppCardMenu(info: android.content.pm.ResolveInfo, homeCardsOnly: Boolean) {
        val pkg = info.activityInfo.packageName
        val appName = info.loadLabel(packageManager).toString()
        val current = (wallpaperPrefs.getStringSet("home_card_packages", emptySet()) ?: emptySet()).toMutableSet()
        val isPinned = pkg in current
        val order = orderedPinnedPackages(current)
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        if (isPinned || homeCardsOnly) {
            actions.add("Убрать карточку с главного экрана" to {
                current.remove(pkg)
                saveHomePins(current, order.filter { it != pkg })
                render()
                android.widget.Toast.makeText(this, "Карточка убрана. Приложение осталось установленным.", android.widget.Toast.LENGTH_SHORT).show()
            })
            val index = order.indexOf(pkg)
            if (index > 0) actions.add("Переместить влево" to { moveHomeCard(pkg, -1) })
            if (index >= 0 && index < order.lastIndex) actions.add("Переместить вправо" to { moveHomeCard(pkg, 1) })
        } else {
            actions.add("Добавить карточку на главный экран" to {
                val updated = orderedPinnedPackages(current)
                current.add(pkg)
                updated.add(pkg)
                saveHomePins(current, updated)
                render()
                android.widget.Toast.makeText(this, "Карточка добавлена на главный экран.", android.widget.Toast.LENGTH_SHORT).show()
            })
        }
        actions.add("Открыть приложение" to { launch(pkg) })
        AlertDialog.Builder(this)
            .setTitle(appName)
            .setItems(actions.map { it.first }.toTypedArray()) { _, which -> actions.getOrNull(which)?.second?.invoke() }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun installedApps(): List<android.content.pm.ResolveInfo> {
        val phone = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val tv = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        return (packageManager.queryIntentActivities(phone, PackageManager.MATCH_ALL) +
            packageManager.queryIntentActivities(tv, PackageManager.MATCH_ALL))
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()) }
    }

    private fun launch(pkg: String) {
        try {
            // Android TV apps often expose a Leanback entry point instead of a phone launcher activity.
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
                packageManager.getLeanbackLaunchIntentForPackage(pkg)
                    ?: packageManager.getLaunchIntentForPackage(pkg)
            else packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            } else {
                android.widget.Toast.makeText(this, "У приложения нет доступного экрана запуска", android.widget.Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            android.widget.Toast.makeText(this, "Не удалось открыть приложение", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun settings() {
        heading("НАСТРОЙКИ ПРАЗДНИЧНОГО ЭКРАНА")
        if (packageName.endsWith(".tv")) actionCard("⬇   Проверить обновления") { TvAppUpdater.check(this) }
        val info = label("❄  Рождественская красно-белая тема\n\n✦  Снежные эффекты на фоне\n\n🎮  Управление пультом: стрелки, OK и Back\n\n📱  Сенсорное управление поддерживается\n\n🛡  Системные приложения и прошивка не изменяются", 15f, wine)
        info.background = shape(0xDDF8F3EA.toInt(), 22, 0xAAFFFFFF.toInt())
        info.setPadding(dp(18), dp(18), dp(18), dp(18))
        content.addView(info)
        actionCard("♫   Открыть рождественский MP3-плеер") { startActivity(Intent(this, ChristmasMusicActivity::class.java)) }
        actionCard("♫   Выбрать свою фоновую музыку") { chooseMusic() }
        actionCard("↺   Вернуть встроенную музыку") { resetMusic() }
        val selectedTrack = wallpaperPrefs.getString("custom_music_uri", null)
        content.addView(label(if (selectedTrack == null) "Сейчас: встроенная праздничная мелодия" else "Сейчас: выбран ваш аудиофайл", 11f, ivory).apply { setPadding(dp(4), dp(3), 0, dp(5)) })
        actionCard("🎆   Новогодний сюрприз: " + if (wallpaperPrefs.getBoolean("new_year_enabled", true)) "ВКЛ" else "ВЫКЛ") { toggleNewYear() }
        actionCard("↻   Обновить список приложений") { render() }
        actionCard("⌂   Вернуться к штатному экрану TCL") { returnToStock() }
    }

    private fun setDefaultWallpaper() {
        wallpaperView.setImageResource(
            if (resources.configuration.screenWidthDp >= 600)
                R.drawable.christmas_background_tv else R.drawable.christmas_background_phone
        )
    }


    private fun chooseVideoWallpaper() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try { startActivityForResult(picker, videoWallpaperRequestCode) }
        catch (_: Exception) {
            android.widget.Toast.makeText(this, "Не удалось открыть выбор видео", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun startVideoWallpaperIfConfigured() {
        if (!tvDashboard || isFinishing || isDestroyed) return
        val saved = wallpaperPrefs.getString("custom_video_wallpaper_uri", null)
        val view = wallpaperVideoView ?: return
        if (saved.isNullOrBlank()) {
            wallpaperVideoPlayer?.pause()
            view.alpha = 0f
            return
        }
        try {
            val player = wallpaperVideoPlayer ?: ExoPlayer.Builder(this).build().also {
                wallpaperVideoPlayer = it
                view.player = it
                it.volume = 0f
                it.repeatMode = Player.REPEAT_MODE_ONE
            }
            if (loadedVideoWallpaperUri != saved) {
                loadedVideoWallpaperUri = saved
                player.setMediaItem(MediaItem.fromUri(android.net.Uri.parse(saved)))
                player.prepare()
            }
            view.alpha = 1f
            player.playWhenReady = true
            player.play()
        } catch (_: Exception) {
            view.alpha = 0f
            wallpaperPrefs.edit().remove("custom_video_wallpaper_uri").apply()
            android.widget.Toast.makeText(this, "Видео не удалось открыть. Возвращён статичный фон.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun clearVideoWallpaper() {
        wallpaperPrefs.edit().remove("custom_video_wallpaper_uri").apply()
        wallpaperVideoPlayer?.pause()
        wallpaperVideoView?.alpha = 0f
        loadedVideoWallpaperUri = null
        android.widget.Toast.makeText(this, "Видео фон отключён. Статичное изображение сохранено.", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun chooseWallpaper() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try { startActivityForResult(picker, wallpaperRequestCode) }
        catch (_: Exception) {
            android.widget.Toast.makeText(this, "Не удалось открыть выбор изображения", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun chooseMusic() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try { startActivityForResult(picker, musicRequestCode) }
        catch (_: Exception) {
            android.widget.Toast.makeText(this, "Не удалось открыть выбор аудиофайла", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun resetMusic() {
        wallpaperPrefs.edit().remove("custom_music_uri").apply()
        musicPlayer.stop()
        if (wallpaperPrefs.getBoolean("jingle_music_enabled", true)) musicPlayer.start()
        render()
        android.widget.Toast.makeText(this, "Встроенная праздничная музыка восстановлена", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun resetWallpaper() {
        wallpaperPrefs.edit().remove("custom_wallpaper_uri").apply()
        setDefaultWallpaper()
        android.widget.Toast.makeText(this, "Праздничный фон восстановлен", android.widget.Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Deprecated in Android API; kept for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == videoWallpaperRequestCode) {
            try {
                val permission = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                contentResolver.takePersistableUriPermission(uri, permission)
                wallpaperPrefs.edit().putString("custom_video_wallpaper_uri", uri.toString()).apply()
                loadedVideoWallpaperUri = null
                startVideoWallpaperIfConfigured()
                android.widget.Toast.makeText(this, "Новогоднее видео установлено на фон", android.widget.Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, "Не удалось сохранить доступ к видео. Выберите файл из памяти телевизора или USB.", android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        if (requestCode == musicRequestCode) {
            try {
                val permission = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                contentResolver.takePersistableUriPermission(uri, permission)
                wallpaperPrefs.edit().putString("custom_music_uri", uri.toString()).apply()
                musicPlayer.stop()
                if (wallpaperPrefs.getBoolean("jingle_music_enabled", true)) musicPlayer.start(uri.toString())
                render()
                android.widget.Toast.makeText(this, "Ваша музыка установлена", android.widget.Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, "Не удалось сохранить доступ к этому аудиофайлу. Выберите файл из памяти устройства.", android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        if (requestCode != wallpaperRequestCode) return
        try {
            val permission = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, permission)
            wallpaperPrefs.edit().putString("custom_wallpaper_uri", uri.toString()).apply()
            wallpaperView.setImageURI(uri)
            android.widget.Toast.makeText(this, "Ваш фон установлен", android.widget.Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            try {
                wallpaperView.setImageURI(uri)
                wallpaperPrefs.edit().putString("custom_wallpaper_uri", uri.toString()).apply()
                android.widget.Toast.makeText(this, "Фон установлен", android.widget.Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, "Не удалось загрузить это изображение", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun actionCard(value: String, longAction: (() -> Unit)? = null, action: () -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = premiumActionBackground(false)
            setPadding(dp(17), dp(14), dp(17), dp(14))
            isFocusable = true
            isClickable = true
            isFocusableInTouchMode = false
            elevation = dp(3).toFloat()
            contentDescription = value
        }
        val accent = View(this).apply {
            background = shape(0xFFE7BD72.toInt(), 3, 0)
        }
        card.addView(accent, LinearLayout.LayoutParams(dp(3), dp(34)).apply { rightMargin = dp(14) })
        card.addView(label(value, 14f, 0xFFFFEBD0.toInt(), true), LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(label("›", 27f, 0xFFE8C47F.toInt(), true))
        card.setOnClickListener { action() }
        if (longAction != null) {
            card.contentDescription = "$value. Удерживайте, чтобы убрать карточку с главного экрана."
            card.setOnLongClickListener {
                val sectionName = value.removePrefix("✦  ")
                AlertDialog.Builder(this)
                    .setTitle("Карточка раздела")
                    .setMessage("Убрать «$sectionName» с главного экрана? Сам раздел останется доступен в меню.")
                    .setPositiveButton("Убрать") { _, _ -> longAction() }
                    .setNegativeButton("Отмена", null)
                    .show()
                true
            }
        }
        card.setOnFocusChangeListener { view, focused ->
            view.background = premiumActionBackground(focused)
            view.animate().scaleX(if (focused) 1.015f else 1f).scaleY(if (focused) 1.015f else 1f)
                .setDuration(130L).start()
        }
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
            bottomMargin = dp(2)
        })
    }

    private fun premiumActionBackground(focused: Boolean): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            if (focused) intArrayOf(0xFFF4DFC0.toInt(), 0xFFE8C68D.toInt())
            else intArrayOf(0xE63B2635.toInt(), 0xE625202D.toInt())
        ).apply {
            cornerRadius = dp(17).toFloat()
            setStroke(dp(if (focused) 2 else 1), if (focused) 0xFFFFF0D4.toInt() else 0x77D9B77D)
        }

    private fun returnToStock() {
        AlertDialog.Builder(this)
            .setTitle("Штатный экран")
            .setMessage("Android откроет системный выбор домашнего экрана. Выберите штатный TCL Launcher. Само приложение TCL не отключается и не изменяется.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Продолжить") { _, _ ->
                try { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
            }.show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && selected != "Главная") {
            selected = "Главная"
            render()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private data class SnowFlake(var x: Float, var y: Float, val radius: Float, val speed: Float, val drift: Float)

    private inner class SnowView : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val flakes = List(115) {
            SnowFlake(Random.nextFloat(), Random.nextFloat(), 1.8f + Random.nextFloat() * 3.2f, 0.0022f + Random.nextFloat() * 0.0040f, (Random.nextFloat() - 0.5f) * 0.0008f)
        }
        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 16000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                flakes.forEach { f ->
                    f.y += f.speed
                    f.x += f.drift
                    if (f.y > 1.02f) { f.y = -0.02f; f.x = Random.nextFloat() }
                    if (f.x < 0f) f.x = 1f
                    if (f.x > 1f) f.x = 0f
                }
                invalidate()
            }
        }

        init {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            animator.start()
        }

        override fun onDetachedFromWindow() {
            animator.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            paint.color = 0xDDF7FCFF.toInt()
            flakes.forEach { f -> canvas.drawCircle(f.x * width, f.y * height, dp(f.radius.toInt().coerceAtLeast(2)).toFloat(), paint) }
        }
    }
}
