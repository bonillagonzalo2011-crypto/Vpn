package com.example.vpnoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView

class OverlayService : Service() {

    private companion object {
        const val CHANNEL_ID = "overlay"
        const val NOTIF_ID = 1
        const val LONG_PRESS_MS = 800L
        val GRAY = Color.parseColor("#757575")
        val GREEN = Color.parseColor("#2E7D32")
    }

    private lateinit var windowManager: WindowManager
    private var button: TextView? = null
    private var background: GradientDrawable? = null
    private lateinit var params: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        createButton()
        VpnTunnelService.listener = { connected -> render(connected) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        VpnTunnelService.listener = null
        button?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        button = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Botón flotante", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("VPN Flotante activo")
            .setContentText("Toca el botón VPN flotante para conectar.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun createButton() {
        val density = resources.displayMetrics.density
        val size = (44 * density).toInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(GRAY)
        }
        background = bg

        val view = TextView(this).apply {
            text = "VPN"
            setTextColor(Color.WHITE)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = bg
            elevation = 6 * density
        }

        params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (200 * density).toInt()
        }

        view.setOnTouchListener(DragAndTapListener())
        windowManager.addView(view, params)
        button = view
        render(VpnTunnelService.running)
    }

    private fun render(connected: Boolean) {
        background?.setColor(if (connected) GREEN else GRAY)
        button?.invalidate()
    }

    private fun toggleVpn() {
        val intent = Intent(this, VpnTunnelService::class.java).apply {
            action = if (VpnTunnelService.running) {
                VpnTunnelService.ACTION_STOP
            } else {
                VpnTunnelService.ACTION_START
            }
        }
        startService(intent)
    }

    private inner class DragAndTapListener : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var downTime = 0L
        private var moved = false
        private val slop = ViewConfiguration.get(this@OverlayService).scaledTouchSlop

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    downTime = System.currentTimeMillis()
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) moved = true
                    if (moved) {
                        params.x = startX + dx
                        params.y = startY + dy
                        windowManager.updateViewLayout(v, params)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val held = System.currentTimeMillis() - downTime
                        if (held >= LONG_PRESS_MS) {
                            stopSelf()
                        } else {
                            toggleVpn()
                        }
                    }
                    return true
                }
            }
            return false
        }
    }
}
