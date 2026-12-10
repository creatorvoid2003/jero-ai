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
    private var startedAt = 0L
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
        val data = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java) else intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, data)
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val density = metrics.densityDpi
            thread = HandlerThread("JeroScreenCapture").also { it.start() }
            val captureHandler = Handler(thread!!.looper)
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)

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
                    // Keep only the latest screenshot and update it every 15 seconds.
                    if (now - lastSavedAt >= CAPTURE_INTERVAL_MS) {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val paddedWidth = rowStride / pixelStride
                        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                        padded.copyPixelsFromBuffer(buffer)
                        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
                        padded.recycle()

                        val saved = if (cropped.width > MAX_IMAGE_WIDTH) {
                            val scaledHeight = (cropped.height * (MAX_IMAGE_WIDTH.toFloat() / cropped.width)).toInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(cropped, MAX_IMAGE_WIDTH, scaledHeight, true).also { cropped.recycle() }
                        } else cropped

                        val file = File(filesDir, "last_shared_screen.png")
                        FileOutputStream(file).use { saved.compress(Bitmap.CompressFormat.PNG, 90, it) }
                        saved.recycle()
                        lastSavedAt = now
                        handler.post {
                            val manager = getSystemService(NotificationManager::class.java)
                            manager.notify(NOTIFICATION_ID, notification("Latest chart screenshot saved. Sharing is still active."))
                        }
                    }
                } catch (_: Exception) {
                    handler.post { Toast.makeText(this, "Could not save the screen image.", Toast.LENGTH_SHORT).show() }
                } finally {
                    image.close()
                }
            }, captureHandler)

            display = projection?.createVirtualDisplay(
                "JERO-user-approved-screen-share", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, captureHandler
            )
            startedAt = SystemClock.elapsedRealtime()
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
            this, 44, stopIntent,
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
        private const val NOTIFICATION_ID = 43
        private const val CAPTURE_INTERVAL_MS = 15_000L
        private const val MAX_SESSION_MS = 10 * 60 * 1000L
        private const val MAX_IMAGE_WIDTH = 1280
    }
}
