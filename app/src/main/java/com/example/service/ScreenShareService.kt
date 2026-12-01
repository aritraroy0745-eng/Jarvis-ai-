package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Foreground MediaProjection service enabling live Screen Share with JARVIS.
 * Started strictly after user consent via MediaProjectionManager.createScreenCaptureIntent().
 * Captures frames on-demand at scaled resolution for fast multimodal AI analysis.
 */
class ScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var renderThread: HandlerThread? = null
    private var renderHandler: Handler? = null

    private var captureWidth: Int = 720
    private var captureHeight: Int = 1280

    private val frameLock = Any()
    @Volatile
    private var pendingFrameDeferred: CompletableDeferred<Bitmap?>? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            teardownProjection()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            teardownProjection()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notification)
        }

        val started = setupProjection(resultCode, resultData)
        if (!started) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun setupProjection(resultCode: Int, data: Intent): Boolean {
        teardownProjection()
        return try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager ?: return false
            val projection = mgr.getMediaProjection(resultCode, data) ?: return false

            val thread = HandlerThread("JarvisScreenShareThread").apply { start() }
            val handler = Handler(thread.looper)
            renderThread = thread
            renderHandler = handler

            val dm = resources.displayMetrics
            val rawW = dm.widthPixels.coerceAtLeast(360)
            val rawH = dm.heightPixels.coerceAtLeast(640)
            val scale = minOf(1f, 720f / rawW.toFloat())
            captureWidth = (rawW * scale).toInt().coerceAtLeast(360)
            captureHeight = (rawH * scale).toInt().coerceAtLeast(480)
            val densityDpi = dm.densityDpi.coerceAtLeast(160)

            // Android 14+ requires registering MediaProjection.Callback BEFORE createVirtualDisplay
            projection.registerCallback(projectionCallback, handler)

            val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            reader.setOnImageAvailableListener({ imgReader ->
                val waiting = synchronized(frameLock) { pendingFrameDeferred }
                if (waiting != null && !waiting.isCompleted) {
                    val bmp = runCatching {
                        imgReader.acquireLatestImage()?.use { imageToBitmap(it, captureWidth, captureHeight) }
                    }.getOrNull()
                    if (bmp != null) {
                        waiting.complete(bmp)
                    }
                } else {
                    // Drain stale buffer so surface never stalls
                    runCatching { imgReader.acquireLatestImage()?.close() }
                }
            }, handler)

            val display = projection.createVirtualDisplay(
                "JarvisScreenShare",
                captureWidth,
                captureHeight,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )

            mediaProjection = projection
            imageReader = reader
            virtualDisplay = display
            _isSharing.value = true
            true
        } catch (_: Exception) {
            teardownProjection()
            false
        }
    }

    suspend fun captureBitmap(): Bitmap? {
        val reader = imageReader ?: return null
        // 1. Try grabbing already buffered latest frame immediately
        val immediate = runCatching {
            reader.acquireLatestImage()?.use { imageToBitmap(it, captureWidth, captureHeight) }
        }.getOrNull()
        if (immediate != null) return immediate

        // 2. Otherwise await next available frame callback
        val deferred = CompletableDeferred<Bitmap?>()
        synchronized(frameLock) {
            pendingFrameDeferred?.cancel()
            pendingFrameDeferred = deferred
        }
        return try {
            withTimeoutOrNull(1800L) { deferred.await() }
        } finally {
            synchronized(frameLock) {
                if (pendingFrameDeferred === deferred) pendingFrameDeferred = null
            }
        }
    }

    private fun imageToBitmap(image: Image, targetW: Int, targetH: Int): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride.coerceAtLeast(4)
        val rowStride = plane.rowStride
        val rowPadding = (rowStride - pixelStride * targetW).coerceAtLeast(0)
        val paddedW = targetW + rowPadding / pixelStride
        val rawBmp = Bitmap.createBitmap(paddedW, targetH, Bitmap.Config.ARGB_8888)
        rawBmp.copyPixelsFromBuffer(buffer)
        return if (paddedW == targetW) {
            rawBmp
        } else {
            val cropped = Bitmap.createBitmap(rawBmp, 0, 0, targetW, targetH)
            rawBmp.recycle()
            cropped
        }
    }

    private fun teardownProjection() {
        _isSharing.value = false
        synchronized(frameLock) {
            pendingFrameDeferred?.complete(null)
            pendingFrameDeferred = null
        }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        }
        imageReader = null
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
        runCatching { renderThread?.quitSafely() }
        renderThread = null
        renderHandler = null
    }

    override fun onDestroy() {
        teardownProjection()
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.screen_share_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this, 412, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            this, 413,
            Intent(this, ScreenShareService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS Screen Share Active")
            .setContentText("Say \"What is on my screen\" or tap Screen on HUD")
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(0, "Stop Sharing", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "jarvis_screen_share"
        const val NOTIF_ID = 4105
        const val ACTION_STOP = "com.example.action.STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "media_projection_result_code"
        const val EXTRA_RESULT_DATA = "media_projection_result_data"

        @Volatile
        private var activeInstance: ScreenShareService? = null

        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        suspend fun captureCurrentScreenBitmap(): Bitmap? = activeInstance?.captureBitmap()
    }
}
