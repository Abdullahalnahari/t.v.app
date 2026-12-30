@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.tv.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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

data class Channel(val name: String, val url: String)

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
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "المقاس: ملاءمة",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "المقاس: ملء",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "المقاس: تمدد"
    )
    private var resizeIndex = 0
    private var isFullscreen = false

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var statusText: TextView
    private lateinit var controlsBar: LinearLayout
    private lateinit var resizeBtn: Button
    private lateinit var fullscreenBtn: Button
    private lateinit var scroll: ScrollView

    private val channelButtons = mutableListOf<Button>()
    private var currentUrl: String = channels[0].url
    private val retryHandler = Handler(Looper.getMainLooper())
    private val retryRunnable = Runnable { startStream(currentUrl) }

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
            setPadding(16, 4, 16, 10)
        }

        resizeBtn = Button(this).apply {
            text = resizeModes[resizeIndex].second
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E293B"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { setMargins(0, 0, 8, 0) }
            setOnClickListener { cycleResizeMode() }
        }

        fullscreenBtn = Button(this).apply {
            text = "ملء الشاشة / دوران"
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#FBBF24"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { setMargins(8, 0, 0, 0) }
            setOnClickListener { toggleFullscreen(!isFullscreen) }
        }

        controlsBar.addView(resizeBtn)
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

        initPlayer()
        selectChannel(0)
    }

    private fun cycleResizeMode() {
        resizeIndex = (resizeIndex + 1) % resizeModes.size
        playerView.resizeMode = resizeModes[resizeIndex].first
        resizeBtn.text = resizeModes[resizeIndex].second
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
        }
    }

    private fun initPlayer() {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 3_000, 5_000)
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
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        retryHandler.removeCallbacks(retryRunnable)
        player?.release()
        player = null
    }
}
