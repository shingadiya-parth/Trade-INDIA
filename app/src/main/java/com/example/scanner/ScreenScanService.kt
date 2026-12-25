package com.example.scanner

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
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CaptureStatus

class ScreenScanService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var isPaused = false
    private var lastCaptureMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        handlerThread = HandlerThread("ChartCaptureThread").apply { start() }
        backgroundHandler = Handler(handlerThread!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureAndSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                isPaused = true
                ScannerStateBus.updateStatus(CaptureStatus.PAUSED)
                updateNotification("Paused — tap Resume in app or floating scanner")
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                isPaused = false
                ScannerStateBus.updateStatus(CaptureStatus.CAPTURING)
                updateNotification("Authorized screen capture active (local processing)")
                return START_NOT_STICKY
            }
            ACTION_START -> {
                isPaused = false
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScannerStateBus.updateStatus(CaptureStatus.PERMISSION_REQUIRED)
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat("Authorized screen capture active (local processing)")
                startMediaProjection(resultCode, resultData)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startMediaProjection(resultCode: Int, data: Intent) {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, data) ?: run {
                ScannerStateBus.updateStatus(CaptureStatus.PERMISSION_REQUIRED)
                stopSelf()
                return
            }
            mediaProjection = projection
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCaptureAndSelf()
                }
            }, backgroundHandler)

            val metrics = resources.displayMetrics
            val width = (metrics.widthPixels / 2).coerceAtLeast(360)
            val height = (metrics.heightPixels / 2).coerceAtLeast(360)
            val density = metrics.densityDpi

            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).apply {
                setOnImageAvailableListener({ reader ->
                    if (isPaused) {
                        reader.acquireLatestImage()?.close()
                        return@setOnImageAvailableListener
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastCaptureMs < 1500L) {
                        reader.acquireLatestImage()?.close()
                        return@setOnImageAvailableListener
                    }
                    val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val bitmap = Bitmap.createBitmap(
                            width + rowPadding / pixelStride,
                            height,
                            Bitmap.Config.ARGB_8888,
                        )
                        bitmap.copyPixelsFromBuffer(buffer)
                        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, height)
                        if (cropped !== bitmap) bitmap.recycle()
                        ScannerStateBus.publishFrame(cropped)
                        lastCaptureMs = now
                    } catch (e: Exception) {
                        Log.w("ScreenScanService", "Frame read skipped: ${e.message}")
                    } finally {
                        image.close()
                    }
                }, backgroundHandler)
            }

            virtualDisplay = projection.createVirtualDisplay(
                "TradeIntelligenceCapture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                backgroundHandler,
            )
            ScannerStateBus.updateStatus(CaptureStatus.CAPTURING)
        } catch (e: Exception) {
            Log.e("ScreenScanService", "Failed to start MediaProjection", e)
            ScannerStateBus.updateStatus(CaptureStatus.PERMISSION_REQUIRED)
            stopSelf()
        }
    }

    private fun stopCaptureAndSelf() {
        try {
            virtualDisplay?.release()
            imageReader?.close()
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        ScannerStateBus.clearFrame()
        ScannerStateBus.updateStatus(CaptureStatus.IDLE)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        try {
            virtualDisplay?.release()
            imageReader?.close()
            mediaProjection?.stop()
            handlerThread?.quitSafely()
        } catch (_: Exception) {
        }
        ScannerStateBus.updateStatus(CaptureStatus.IDLE)
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Chart Screen Scanner",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Persistent indicator while authorized chart scanning is active."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun updateNotification(content: String) {
        try {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.notify(NOTIFICATION_ID, buildNotification(content))
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(content: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, ScreenScanService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Trade Intelligence AI")
            .setContentText(content)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop Scanning", stopIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "ti_screen_scan_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.scanner.START"
        const val ACTION_PAUSE = "com.example.scanner.PAUSE"
        const val ACTION_RESUME = "com.example.scanner.RESUME"
        const val ACTION_STOP = "com.example.scanner.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenScanService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendAction(context: Context, action: String) {
            if (!isRunning) {
                when (action) {
                    ACTION_PAUSE -> ScannerStateBus.updateStatus(CaptureStatus.PAUSED)
                    ACTION_STOP -> {
                        ScannerStateBus.clearFrame()
                        ScannerStateBus.updateStatus(CaptureStatus.IDLE)
                    }
                    ACTION_RESUME -> ScannerStateBus.updateStatus(CaptureStatus.IDLE, "Start capture first")
                }
                return
            }
            try {
                context.startService(Intent(context, ScreenScanService::class.java).apply { this.action = action })
            } catch (_: Exception) {
                if (action == ACTION_PAUSE) ScannerStateBus.updateStatus(CaptureStatus.PAUSED)
                if (action == ACTION_STOP) ScannerStateBus.updateStatus(CaptureStatus.IDLE)
            }
        }
    }
}
