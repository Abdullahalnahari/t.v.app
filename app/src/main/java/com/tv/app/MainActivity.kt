package com.tv.app

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

data class Channel(val name: String, val url: String)

class MainActivity : AppCompatActivity() {

    private val channels = listOf(
        Channel("القناة الأولى", "http://30.10.10.10:9088/live4/index.m3u8"),
        Channel("القناة الثانية", "http://30.10.10.10:9088/live2/index.m3u8"),
        Channel("القناة الثالثة", "http://30.10.10.10:9088/live3/index.m3u8"),
        Channel("القناة الرابعة", "http://30.10.10.10:9088/live/index.m3u8")
    )

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var statusText: TextView
    private val channelButtons = mutableListOf<Button>()
    private var currentUrl: String = channels[0].url
    private val retryHandler = Handler(Looper.getMainLooper())
    private val retryRunnable = Runnable { startStream(currentUrl) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
        }
        root.addView(playerView)

        statusText = TextView(this).apply {
            text = "جاري التحضير..."
            setTextColor(Color.parseColor("#FBBF24"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(16, 16, 16, 16)
        }
        root.addView(statusText)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                0.75f
            )
        }

        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 24)
        }

        channels.forEachIndexed { index, ch ->
            val btn = Button(this).apply {
                text = ch.name
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#131C31"))
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 14) }
                layoutParams = lp
                setOnClickListener { selectChannel(index) }
            }
            channelButtons.add(btn)
            listLayout.addView(btn)
        }

        scroll.addView(listLayout)
        root.addView(scroll)
        setContentView(root)

        initPlayer()
        selectChannel(0)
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
