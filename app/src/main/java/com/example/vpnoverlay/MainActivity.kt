package com.example.vpnoverlay

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private companion object {
        const val REQ_NOTIF = 1
        const val REQ_VPN = 2
    }

    private var waitingOverlayPermission = false
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
        }

        val title = TextView(this).apply {
            text = "VPN Flotante"
            textSize = 28f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Toca el botón para dar los permisos y mostrar el botón VPN sobre otras apps."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, pad, 0, pad)
        }
        val start = Button(this).apply {
            text = "Mostrar botón flotante"
            setOnClickListener { proceed() }
        }
        val stop = Button(this).apply {
            text = "Quitar botón flotante"
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
                stopService(Intent(this@MainActivity, VpnTunnelService::class.java))
                status.text = "Botón flotante quitado."
            }
        }

        root.addView(title)
        root.addView(status)
        root.addView(start)
        root.addView(stop)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (waitingOverlayPermission) {
            waitingOverlayPermission = false
            if (Settings.canDrawOverlays(this)) proceed()
        }
    }

    private fun proceed() {
        // 1) Mostrar sobre otras apps
        if (!Settings.canDrawOverlays(this)) {
            waitingOverlayPermission = true
            status.text = "Activa \"Mostrar sobre otras apps\" para VPN Flotante y vuelve."
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }

        // 2) Notificaciones
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
            return
        }

        // 3) VPN
        val vpnIntent = VpnService.prepare(this)
        if (vpnIntent != null) {
            startActivityForResult(vpnIntent, REQ_VPN)
            return
        }

        launchOverlay()
    }

    private fun launchOverlay() {
        startForegroundService(Intent(this, OverlayService::class.java))
        status.text = "Listo. El botón VPN flotante está activo.\n" +
            "Toca = conectar/desconectar. Mantén presionado = cerrar."
        Toast.makeText(this, "Botón flotante activado", Toast.LENGTH_SHORT).show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIF) {
            proceed()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VPN) {
            if (resultCode == RESULT_OK) {
                proceed()
            } else {
                status.text = "Necesito el permiso de VPN para continuar."
            }
        }
    }
}
