package com.jeroai.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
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
import android.os.SystemClock
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var stopping = false
    private var lastSavedAt = 0L
    private val handler by lazy { Handler(mainLooper) }

    private val sessionTimeout = Runnable {
        Toast.makeText(this, "JERO screen-sharing session ended after 10 minutes.", Toast.LENGTH_LONG).show()
        stopCapture()
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopSelf()
            return START_NOT_STICKY
        }
        if (projection != null) return START_NOT_STICKY

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification())
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, data)
            val metrics = resources.displayMetrics
            val screenWidth = metrics.widthPixels
            val screenHeight = metrics.heightPixels
            val density = metrics.densityDpi

            // Downscale the virtual display itself to reduce ImageReader and bitmap memory use.
            val captureWidth = minOf(screenWidth, MAX_IMAGE_WIDTH)
            val captureHeight = (screenHeight * (captureWidth.toFloat() / screenWidth)).toInt().coerceAtLeast(1)

            thread = HandlerThread("JeroScreenCapture").also { it.start() }
            val captureHandler = Handler(thread!!.looper)
            reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)

            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCapture(stopProjection = false)
                    stopSelf()
                }
            }, captureHandler)

            reader?.setOnImageAvailableListener({ source ->
                val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastSavedAt >= CAPTURE_INTERVAL_MS) {
                        val plane = image.planes[0]
                        val paddedWidth = plane.rowStride / plane.pixelStride
                        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                        padded.copyPixelsFromBuffer(plane.buffer)
                        val screenshot = if (paddedWidth == image.width) {
                            padded
                        } else {
                            Bitmap.createBitmap(padded, 0, 0, image.width, image.height).also { padded.recycle() }
                        }

                        val file = File(filesDir, SCREENSHOT_FILE)
                        val tempFile = File(filesDir, "$SCREENSHOT_FILE.tmp")
                        try {
                            FileOutputStream(tempFile).use { output ->
                                val encoded = screenshot.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                                output.flush()
                                if (!encoded) throw IllegalStateException("JPEG encoding failed.")
                            }
                            if (file.exists() && !file.delete()) throw IllegalStateException("Could not replace the previous screenshot.")
                            if (!tempFile.renameTo(file)) throw IllegalStateException("Could not finalize the new screenshot.")
                            lastSavedAt = now
                        } finally {
                            if (tempFile.exists()) tempFile.delete()
                            screenshot.recycle()
                        }
                        handler.post {
                            getSystemService(NotificationManager::class.java).notify(
                                NOTIFICATION_ID,
                                notification("Latest screenshot saved privately. Sharing is still active.")
                            )
                        }
                    }
                } catch (_: Exception) {
                    handler.post {
                        Toast.makeText(this, "Could not save the screen image.", Toast.LENGTH_SHORT).show()
                    }
                } finally {
                    image.close()
                }
            }, captureHandler)

            display = projection?.createVirtualDisplay(
                "JERO-user-approved-screen-share",
                captureWidth,
                captureHeight,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader!!.surface,
                null,
                captureHandler
            )
            if (display == null) throw IllegalStateException("Could not create the screen-sharing display.")
            getSharedPreferences(SHARE_STATE_PREFS, MODE_PRIVATE).edit()
                .putBoolean(SHARE_ACTIVE_KEY, true)
                .putLong(SHARE_STARTED_AT_KEY, System.currentTimeMillis())
                .apply()
            lastSavedAt = 0L
            handler.postDelayed(sessionTimeout, MAX_SESSION_MS)
        } catch (_: Exception) {
            stopCapture()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(message: String = "Capturing one screenshot every 15 seconds. Tap Stop to end sharing."): Notification {
        val channelId = "jero_screen_share"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "JERO screen sharing", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val stopIntent = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            44,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId) else Notification.Builder(this)
        return builder.setContentTitle("JERO AI screen sharing is ON")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .addAction(android.R.drawable.ic_media_pause, "STOP SHARING", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun stopCapture(stopProjection: Boolean = true) {
        if (stopping) return
        stopping = true
        getSharedPreferences(SHARE_STATE_PREFS, MODE_PRIVATE).edit()
            .putBoolean(SHARE_ACTIVE_KEY, false)
            .putLong(SHARE_STARTED_AT_KEY, 0L)
            .apply()
        handler.removeCallbacks(sessionTimeout)
        display?.release()
        display = null
        reader?.setOnImageAvailableListener(null, null)
        reader?.close()
        reader = null
        val activeProjection = projection
        projection = null
        if (stopProjection) activeProjection?.stop()
        thread?.quitSafely()
        thread = null
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "jero_result_code"
        const val EXTRA_RESULT_DATA = "jero_result_data"
        const val ACTION_STOP = "com.jeroai.assistant.STOP_SCREEN_SHARE"
        const val SCREENSHOT_FILE = "last_shared_screen.jpg"
        const val SHARE_STATE_PREFS = "jero_screen_share_state"
        const val SHARE_ACTIVE_KEY = "active"
        const val SHARE_STARTED_AT_KEY = "started_at"
        const val MAX_SESSION_MS = 10 * 60 * 1000L
        private const val NOTIFICATION_ID = 43
        private const val CAPTURE_INTERVAL_MS = 15_000L
        private const val MAX_IMAGE_WIDTH = 960
        private const val JPEG_QUALITY = 78
    }
}
