package com.example.vpnoverlay

import android.content.Intent
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.widget.Toast

class VpnTunnelService : VpnService() {

    companion object {
        const val ACTION_START = "com.example.vpnoverlay.START"
        const val ACTION_STOP = "com.example.vpnoverlay.STOP"

        @Volatile
        var running = false
            private set

        @Volatile
        var listener: ((Boolean) -> Unit)? = null
    }

    private var tunnel: ParcelFileDescriptor? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                stopTunnel()
                stopSelf()
                START_NOT_STICKY
            }
            else -> {
                startTunnel()
                START_STICKY
            }
        }
    }

    private fun startTunnel() {
        if (tunnel != null) return

        // TODO: aquí va la configuración real de tu servidor VPN
        // (dirección asignada, rutas, DNS) y el bucle que lee/escribe paquetes.
        tunnel = Builder()
            .setSession("VPN Flotante")
            .addAddress("10.0.0.2", 32)
            .addRoute("10.0.0.0", 24)
            .setMtu(1400)
            .establish()

        if (tunnel == null) {
            main.post {
                Toast.makeText(this, "Falta el permiso de VPN", Toast.LENGTH_SHORT).show()
            }
            setRunning(false)
        } else {
            setRunning(true)
        }
    }

    private fun stopTunnel() {
        try {
            tunnel?.close()
        } catch (_: Exception) {
        }
        tunnel = null
        setRunning(false)
    }

    private fun setRunning(value: Boolean) {
        running = value
        main.post { listener?.invoke(value) }
    }

    override fun onRevoke() {
        stopTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }
}
