package com.jeroai.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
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
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
            val handler = Handler(thread!!.looper)
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopCapture(stopProjection = false) }
            }, handler)

            // Give the user five seconds to switch from JERO to the chart app.
            handler.postDelayed({
                val activeProjection = projection ?: return@postDelayed
                reader?.setOnImageAvailableListener({ source ->
                    val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val paddedWidth = rowStride / pixelStride
                        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                        padded.copyPixelsFromBuffer(buffer)
                        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
                        padded.recycle()

                        // Keep the saved preview modest in size for lower-memory phones.
                        val saved = if (cropped.width > MAX_IMAGE_WIDTH) {
                            val scaledHeight = (cropped.height * (MAX_IMAGE_WIDTH.toFloat() / cropped.width)).toInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(cropped, MAX_IMAGE_WIDTH, scaledHeight, true).also { cropped.recycle() }
                        } else cropped

                        val file = File(filesDir, "last_shared_screen.png")
                        FileOutputStream(file).use { saved.compress(Bitmap.CompressFormat.PNG, 90, it) }
                        saved.recycle()
                        Handler(mainLooper).post {
                            Toast.makeText(this, "Chart screen image saved privately in JERO AI.", Toast.LENGTH_LONG).show()
                        }
                    } catch (_: Exception) {
                        Handler(mainLooper).post {
                            Toast.makeText(this, "Could not save the screen image.", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        image.close()
                        stopCapture()
                        stopSelf()
                    }
                }, handler)

                display = activeProjection.createVirtualDisplay(
                    "JERO-one-time-screen-share", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler
                )
            }, SWITCH_DELAY_MS)
        } catch (_: Exception) {
            stopCapture()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val channelId = "jero_screen_share"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "JERO one-time screen capture", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId) else Notification.Builder(this)
        return builder.setContentTitle("JERO AI screen sharing")
            .setContentText("Switch to your chart app. One image will be captured in five seconds.")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
    }

    private fun stopCapture(stopProjection: Boolean = true) {
        if (stopping) return
        stopping = true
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
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "jero_result_code"
        const val EXTRA_RESULT_DATA = "jero_result_data"
        private const val NOTIFICATION_ID = 43
        private const val SWITCH_DELAY_MS = 5_000L
        private const val MAX_IMAGE_WIDTH = 1280
    }
}
