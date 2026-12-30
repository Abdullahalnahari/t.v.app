@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.tv.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.icu.util.IslamicCalendar
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.util.Calendar

data class Channel(val name: String, val url: String)
data class QualityPreset(val label: String, val width: Int, val height: Int, val maxBitrate: Int)

class MainActivity : AppCompatActivity() {

    private val channels = listOf(
        Channel("القناة الأولى", "http://30.10.10.10:9088/live4/index.m3u8"),
        Channel("القناة الثانية", "http://30.10.10.10:9088/live2/index.m3u8"),
        Channel("القناة الثالثة", "http://30.10.10.10:9088/live3/index.m3u8"),
        Channel("القناة الرابعة", "http://30.10.10.10:9088/live/index.m3u8"),
        Channel("القناة الخامسة", "http://30.10.10.10:9088/remote1/index.m3u8"),
        Channel("القناة السادسة", "http://30.10.10.10:9088/remote2/index.m3u8"),
        Channel("القناة السابعة", "http://30.10.10.10:9088/remote3/index.m3u8"),
        Channel("القناة الثامنة", "http://30.10.10.10:9088/remote4/index.m3u8")
    )

    private val resizeModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "ملاءمة",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "ملء",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "تمدد"
    )
    private var resizeIndex = 0

    private val qualityPresets = listOf(
        QualityPreset("تلقائي", Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE),
        QualityPreset("720p", 1280, 720, 2_000_000),
        QualityPreset("480p", 854, 480, 1_000_000),
        QualityPreset("360p", 640, 360, 600_000)
    )
    private var qualityIndex = 0
    private var isFullscreen = false

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var tickerText: TextView
    private lateinit var statusText: TextView
    private lateinit var controlsBar: LinearLayout
    private lateinit var resizeBtn: Button
    private lateinit var qualityBtn: Button
    private lateinit var fullscreenBtn: Button
    private lateinit var scroll: ScrollView

    private val channelButtons = mutableListOf<Button>()
    private var currentUrl: String = channels[0].url
    private val retryHandler = Handler(Looper.getMainLooper())
    private val retryRunnable = Runnable { startStream(currentUrl) }
    private val tickerRunnable = object : Runnable {
        override fun run() {
            updateTickerMessage()
            retryHandler.postDelayed(this, 60_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1220"))
        }

        playerView = PlayerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1.0f
            )
            setBackgroundColor(Color.BLACK)
            resizeMode = resizeModes[resizeIndex].first
            setFullscreenButtonClickListener { enterFullscreen ->
                toggleFullscreen(enterFullscreen)
            }
        }
        root.addView(playerView)

        val tickerDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                3
            )
            setBackgroundColor(Color.parseColor("#FBBF24"))
        }
        root.addView(tickerDivider)

        tickerText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setBackgroundColor(Color.parseColor("#0F172A"))
            setTextColor(Color.parseColor("#FDE68A"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 8, 12, 8)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            isFocusable = true
            isFocusableInTouchMode = true
            isSelected = true
        }
        root.addView(tickerText)

        statusText = TextView(this).apply {
            text = "جاري التحضير..."
            setTextColor(Color.parseColor("#FBBF24"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(12, 10, 12, 8)
        }
        root.addView(statusText)

        controlsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(12, 4, 12, 10)
        }

        resizeBtn = Button(this).apply {
            text = "المقاس: ${resizeModes[resizeIndex].second}"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E293B"))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { setMargins(0, 0, 6, 0) }
            setOnClickListener { cycleResizeMode() }
        }

        qualityBtn = Button(this).apply {
            text = "الجودة: ${qualityPresets[qualityIndex].label}"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0F766E"))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { setMargins(6, 0, 6, 0) }
            setOnClickListener { cycleQuality() }
        }

        fullscreenBtn = Button(this).apply {
            text = "ملء / دوران"
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#FBBF24"))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { setMargins(6, 0, 0, 0) }
            setOnClickListener { toggleFullscreen(!isFullscreen) }
        }

        controlsBar.addView(resizeBtn)
        controlsBar.addView(qualityBtn)
        controlsBar.addView(fullscreenBtn)
        root.addView(controlsBar)

        scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                0.95f
            )
        }

        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 6, 20, 24)
        }

        channels.forEachIndexed { index, ch ->
            val btn = Button(this).apply {
                text = "${index + 1}. ${ch.name}"
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#131C31"))
                textSize = 15f
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 12) }
                layoutParams = lp
                setOnClickListener { selectChannel(index) }
            }
            channelButtons.add(btn)
            listLayout.addView(btn)
        }

        scroll.addView(listLayout)
        root.addView(scroll)
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isFullscreen) {
                    toggleFullscreen(false)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        updateTickerMessage()
        retryHandler.postDelayed(tickerRunnable, 60_000)

        initPlayer()
        selectChannel(0)
    }

    private fun cycleQuality() {
        qualityIndex = (qualityIndex + 1) % qualityPresets.size
        val preset = qualityPresets[qualityIndex]
        qualityBtn.text = "الجودة: ${preset.label}"
        player?.let { exo ->
            val builder = exo.trackSelectionParameters.buildUpon()
            if (preset.width == Int.MAX_VALUE) {
                builder.clearVideoSizeConstraints()
                builder.setMaxVideoBitrate(Int.MAX_VALUE)
            } else {
                builder.setMaxVideoSize(preset.width, preset.height)
                builder.setMaxVideoBitrate(preset.maxBitrate)
            }
            exo.trackSelectionParameters = builder.build()
        }
    }

    private fun buildGreeting(): String {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)

        val timeGreeting = when (hour) {
            in 5..11 -> "صباح الخير"
            in 12..16 -> "طابت أوقاتكم بكل خير"
            in 17..20 -> "مساء الخير"
            else -> "مساء الخير وسهرة ممتعة"
        }

        val occasion = getOccasionGreeting(dayOfWeek)
        return if (occasion != null) "$occasion  •  $timeGreeting" else timeGreeting
    }

    private fun getOccasionGreeting(dayOfWeek: Int): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                val hijri = IslamicCalendar()
                val month = hijri.get(IslamicCalendar.MONTH)
                val day = hijri.get(IslamicCalendar.DAY_OF_MONTH)
                when {
                    month == 8 -> return "رمضان كريم وكل عام وأنتم بخير"
                    month == 9 && day in 1..3 -> return "عيد فطر مبارك وعساكم من عواده"
                    month == 11 && day in 9..13 -> return "عيد أضحى مبارك وكل عام وأنتم بخير"
                }
            } catch (_: Exception) {
            }
        }
        return if (dayOfWeek == Calendar.FRIDAY) "جمعة مباركة وطيبة" else null
    }

    private fun updateTickerMessage() {
        val greeting = buildGreeting()
        val segment = "$greeting  •  شبكة جلاكسي نت ترحب بكم ومشاهدة ممتعة - ٧٨٣٣٠٣٤٨٩"
        val fullText = "$segment      ★      $segment      ★      "
        if (tickerText.text.toString() != fullText) {
            tickerText.text = fullText
        }
        tickerText.isSelected = true
    }

    private fun cycleResizeMode() {
        resizeIndex = (resizeIndex + 1) % resizeModes.size
        playerView.resizeMode = resizeModes[resizeIndex].first
        resizeBtn.text = "المقاس: ${resizeModes[resizeIndex].second}"
    }

    private fun toggleFullscreen(enable: Boolean) {
        isFullscreen = enable
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        if (enable) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            statusText.visibility = View.GONE
            controlsBar.visibility = View.GONE
            scroll.visibility = View.GONE
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            statusText.visibility = View.VISIBLE
            controlsBar.visibility = View.VISIBLE
            scroll.visibility = View.VISIBLE
        }
        tickerText.isSelected = true
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (landscape != isFullscreen) {
            isFullscreen = landscape
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (landscape) {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                statusText.visibility = View.GONE
                controlsBar.visibility = View.GONE
                scroll.visibility = View.GONE
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                statusText.visibility = View.VISIBLE
                controlsBar.visibility = View.VISIBLE
                scroll.visibility = View.VISIBLE
            }
            tickerText.isSelected = true
        }
    }

    private fun initPlayer() {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 30_000, 1_500, 2_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .build()
            .also { exo ->
                playerView.player = exo
                exo.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        statusText.text = when (state) {
                            Player.STATE_BUFFERING -> "جاري التخزين المؤقت..."
                            Player.STATE_READY -> "البث يعمل الآن"
                            Player.STATE_ENDED -> "انتهى البث"
                            else -> ""
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        statusText.text = "انقطع الاتصال، إعادة المحاولة..."
                        retryHandler.removeCallbacks(retryRunnable)
                        retryHandler.postDelayed(retryRunnable, 3000)
                    }
                })
            }
    }

    private fun selectChannel(index: Int) {
        channelButtons.forEachIndexed { i, btn ->
            btn.setBackgroundColor(
                Color.parseColor(if (i == index) "#1D4ED8" else "#131C31")
            )
        }
        currentUrl = channels[index].url
        updateTickerMessage()
        startStream(currentUrl)
    }

    private fun startStream(url: String) {
        retryHandler.removeCallbacks(retryRunnable)
        player?.apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }

    override fun onStop() {
        super.onStop()
        retryHandler.removeCallbacks(retryRunnable)
        retryHandler.removeCallbacks(tickerRunnable)
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        retryHandler.removeCallbacks(retryRunnable)
        retryHandler.removeCallbacks(tickerRunnable)
        player?.release()
        player = null
    }
}
