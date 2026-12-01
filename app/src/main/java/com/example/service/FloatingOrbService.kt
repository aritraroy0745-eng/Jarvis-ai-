package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.JarvisCoreController
import com.example.model.OrbState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class FloatingOrbService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootLayout: LinearLayout? = null
    private var orbView: FloatingHologramOrbView? = null
    private var expandedPanel: LinearLayout? = null
    private var hudStatusLabel: TextView? = null
    private var hudCaptionLabel: TextView? = null
    private var isExpanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        ensureChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        attachOverlay()
        observeCoreHudState()
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CLOSE -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW_HUD -> {
                isExpanded = true
                expandedPanel?.visibility = View.VISIBLE
            }
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        val orbSizePx = (74 * density).toInt()

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (18 * density).toInt()
            y = (180 * density).toInt()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val orb = FloatingHologramOrbView(this).apply {
            layoutParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx)
            contentDescription = getString(R.string.cd_floating_orb)
        }

        val panelBg = GradientDrawable().apply {
            setColor(Color.argb(232, 6, 15, 32))
            cornerRadius = 18 * density
            setStroke((1.5f * density).toInt(), Color.argb(190, 0, 229, 255))
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = panelBg
            setPadding((12 * density).toInt(), (9 * density).toInt(), (12 * density).toInt(), (9 * density).toInt())
        }

        val statusTv = TextView(this).apply {
            text = "JARVIS READY"
            setTextColor(Color.rgb(0, 229, 255))
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val captionTv = TextView(this).apply {
            text = "Say Hello JARVIS or tap Speak"
            setTextColor(Color.rgb(224, 244, 255))
            textSize = 12f
            maxLines = 2
            maxWidth = (210 * density).toInt()
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (6 * density).toInt(), 0, 0)
        }

        val speakBtn = makeChipButton("Speak", Color.rgb(0, 229, 255)) {
            JarvisCoreController.getInstance(applicationContext).startVoiceInteraction()
        }
        val screenBtn = makeChipButton("Screen", Color.rgb(0, 230, 118)) {
            val core = JarvisCoreController.getInstance(applicationContext)
            if (ScreenShareService.isSharing.value) {
                core.captureAndAnalyzeSharedScreenOrPrompt()
            } else {
                openAppUi()
                core.requestScreenShareConsent()
            }
        }
        val stopBtn = makeChipButton("Stop", Color.rgb(255, 193, 7)) {
            JarvisCoreController.getInstance(applicationContext).togglePowerSession()
        }
        val homeBtn = makeChipButton("Open", Color.rgb(128, 243, 255)) {
            openAppUi()
        }
        val closeBtn = makeChipButton("✕", Color.rgb(255, 82, 82)) {
            stopSelf()
        }

        btnRow.addView(speakBtn)
        btnRow.addView(screenBtn)
        btnRow.addView(stopBtn)
        btnRow.addView(homeBtn)
        btnRow.addView(closeBtn)

        panel.addView(statusTv)
        panel.addView(captionTv)
        panel.addView(btnRow)

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orb.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (dx * dx + dy * dy > 36) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    windowManager?.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isExpanded = !isExpanded
                        panel.visibility = if (isExpanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(orb)
        container.addView(panel)

        rootLayout = container
        orbView = orb
        expandedPanel = panel
        hudStatusLabel = statusTv
        hudCaptionLabel = captionTv
        windowManager?.addView(container, params)
    }

    private fun observeCoreHudState() {
        val core = JarvisCoreController.getInstance(applicationContext)
        serviceScope.launch {
            combine(
                core.orbState,
                core.audioAmplitude,
                core.partialTranscript,
                core.streamingReply,
                core.lastSpokenReply
            ) { state, amp, partial, stream, reply ->
                HudUiSnapshot(state, amp, partial, stream, reply)
            }.collect { snap ->
                orbView?.updateTelemetry(snap.state, snap.amplitude)
                hudStatusLabel?.text = "JARVIS • ${snap.state.label}"
                val caption = when {
                    snap.state == OrbState.LISTENING && snap.partial.isNotBlank() -> snap.partial
                    snap.stream.isNotBlank() -> snap.stream
                    snap.reply.isNotBlank() -> snap.reply
                    else -> "Say \"Hello JARVIS\" or tap Speak"
                }
                hudCaptionLabel?.text = caption.take(90)
            }
        }
    }

    private data class HudUiSnapshot(
        val state: OrbState,
        val amplitude: Float,
        val partial: String,
        val stream: String,
        val reply: String
    )

    private fun makeChipButton(label: String, color: Int, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            setTextColor(color)
            textSize = 12.5f
            setPadding((8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt())
            setOnClickListener { onClick() }
        }
    }

    private fun openAppUi() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        _isRunning.value = false
        serviceScope.cancel()
        orbView?.stopAnimation()
        rootLayout?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        rootLayout = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Jarvis Floating HUD", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS Floating Voice HUD")
            .setContentText("Active over all apps • Tap orb to speak")
            .setOngoing(true)
            .build()
    }

    private class FloatingHologramOrbView(context: Context) : View(context) {
        private val animHandler = Handler(Looper.getMainLooper())
        private var angle = 0f
        private var running = true
        private var audioAmp = 0f
        private var state = OrbState.IDLE

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            color = Color.argb(220, 0, 229, 255)
        }
        private val emeraldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 230, 118)
        }
        private val glowColors = intArrayOf(
            Color.argb(245, 175, 248, 255),
            Color.argb(190, 0, 229, 255),
            Color.argb(110, 41, 121, 255),
            Color.TRANSPARENT
        )
        private val glowStops = floatArrayOf(0f, 0.35f, 0.7f, 1f)

        private val tick = object : Runnable {
            override fun run() {
                if (!running) return
                val step = when (state) {
                    OrbState.LISTENING, OrbState.SPEAKING -> 5.8f + audioAmp * 4f
                    OrbState.THINKING -> 6.5f
                    else -> 3.0f
                }
                angle = (angle + step) % 360f
                invalidate()
                animHandler.postDelayed(this, 24L)
            }
        }

        init {
            animHandler.post(tick)
        }

        fun updateTelemetry(newState: OrbState, amp: Float) {
            state = newState
            audioAmp = amp.coerceIn(0f, 1f)
        }

        fun stopAnimation() {
            running = false
            animHandler.removeCallbacksAndMessages(null)
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val cx = w / 2f
            val cy = h / 2f
            val r = min(cx, cy) * 0.85f
            if (r > 0f) {
                glowPaint.shader = RadialGradient(cx, cy, r, glowColors, glowStops, Shader.TileMode.CLAMP)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = min(cx, cy) * 0.85f
            val pulse = 1f + (0.06f + audioAmp * 0.14f) * sin(Math.toRadians(angle.toDouble() * 2)).toFloat()

            canvas.save()
            canvas.scale(pulse, pulse, cx, cy)
            canvas.drawCircle(cx, cy, r, glowPaint)
            canvas.restore()

            ringPaint.color = when (state) {
                OrbState.LISTENING -> Color.argb(235, 0, 230, 118)
                OrbState.SPEAKING -> Color.argb(235, 128, 243, 255)
                OrbState.THINKING -> Color.argb(235, 86, 148, 255)
                OrbState.ERROR -> Color.argb(235, 255, 82, 82)
                else -> Color.argb(220, 0, 229, 255)
            }
            canvas.drawArc(
                cx - r * 0.85f, cy - r * 0.85f, cx + r * 0.85f, cy + r * 0.85f,
                angle, 220f, false, ringPaint
            )

            ringPaint.color = Color.argb(185, 41, 121, 255)
            canvas.drawArc(
                cx - r * 0.62f, cy - r * 0.62f, cx + r * 0.62f, cy + r * 0.62f,
                -angle * 1.4f, 190f, false, ringPaint
            )

            for (i in 0 until 4) {
                val theta = Math.toRadians(angle * 1.5 + i * 90)
                val px = cx + (r * 0.78f * cos(theta)).toFloat()
                val py = cy + (r * 0.78f * sin(theta)).toFloat()
                canvas.drawCircle(px, py, 3.2f, emeraldPaint)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "jarvis_floating_orb"
        const val NOTIF_ID = 4102
        const val ACTION_CLOSE = "com.example.action.CLOSE_FLOATING_ORB"
        const val ACTION_SHOW_HUD = "com.example.action.SHOW_FLOATING_HUD"
        const val EXTRA_START_MIC = "start_mic_from_orb"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}
