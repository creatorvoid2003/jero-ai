package com.jeroai.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class FloatingAssistantService : Service() {
    private val windowManager by lazy(LazyThreadSafetyMode.NONE) {
        getSystemService(WINDOW_SERVICE) as WindowManager
    }
    private var bubble: View? = null
    private var panel: View? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.END; x = 24; y = 220 }

    private fun showBubble() {
        if (bubble != null) return
        val view = TextView(this).apply {
            text = "J"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(23, 190, 165))
            setOnTouchListener(object : View.OnTouchListener {
                private var startX = 0
                private var startY = 0
                private var downX = 0f
                private var downY = 0f
                override fun onTouch(v: View, event: MotionEvent): Boolean {
                    val params = v.layoutParams as WindowManager.LayoutParams
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            startX = params.x
                            startY = params.y
                            downX = event.rawX
                            downY = event.rawY
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            params.x = (startX - (event.rawX - downX)).toInt()
                            params.y = (startY + (event.rawY - downY)).toInt()
                            windowManager.updateViewLayout(v, params)
                            return true
                        }
                        MotionEvent.ACTION_UP -> {
                            if (kotlin.math.abs(event.rawX - downX) < 8 && kotlin.math.abs(event.rawY - downY) < 8) showPanel()
                            return true
                        }
                    }
                    return false
                }
            })
        }
        bubble = view
        windowManager.addView(view, overlayParams(58, 58))
    }

    private fun showPanel() {
        if (panel != null) {
            panel?.visibility = View.VISIBLE
            return
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            setBackgroundColor(Color.rgb(12, 27, 43))
        }
        val title = TextView(this).apply {
            text = "JERO AI • TRADING COMPANION"
            textSize = 14f
            setTextColor(Color.rgb(72, 215, 193))
        }
        val body = TextView(this).apply {
            text = "Analysis companion\n\nOpen the trading desk to review a chart, study market concepts, or practise a plan. This overlay does not place or manage trades."
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, 18, 0, 18)
        }
        val open = TextView(this).apply {
            text = "OPEN TRADING DESK"
            textSize = 13f
            setTextColor(Color.rgb(72, 215, 193))
            setPadding(0, 16, 0, 8)
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(packageName)
                launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (launch != null) startActivity(launch)
            }
        }
        val minimize = TextView(this).apply {
            text = "MINIMIZE PANEL"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 12, 0, 4)
            setOnClickListener { panel?.visibility = View.GONE }
        }
        val stop = TextView(this).apply {
            text = "STOP FLOATING COMPANION"
            textSize = 12f
            setTextColor(Color.rgb(255, 145, 145))
            setPadding(0, 12, 0, 4)
            setOnClickListener { stopSelf() }
        }
        layout.addView(title)
        layout.addView(body)
        layout.addView(open)
        layout.addView(minimize)
        layout.addView(stop)
        panel = layout
        val params = overlayParams(300, WindowManager.LayoutParams.WRAP_CONTENT).apply {
            flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        windowManager.addView(layout, params)
    }

    private fun buildNotification(): Notification {
        val channelId = "jero_trading_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "JERO AI floating companion", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val stopIntent = Intent(this, FloatingAssistantService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            42,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, channelId) else Notification.Builder(this)
        return builder.setContentTitle("JERO AI Trading Companion")
            .setContentText("Floating companion is active")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "STOP COMPANION", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        panel?.let { runCatching { windowManager.removeView(it) } }
        bubble?.let { runCatching { windowManager.removeView(it) } }
        panel = null
        bubble = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.jeroai.assistant.STOP_FLOATING_COMPANION"
        private const val NOTIFICATION_ID = 42
    }
}
