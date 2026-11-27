package org.TheIza.fortrush.prototype

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class PrototypeActivity : Activity() {
    private lateinit var status: TextView
    private var host: LanHost? = null
    private var client: LanClient? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private lateinit var nsd: NsdManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nsd = getSystemService(Context.NSD_SERVICE) as NsdManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
        }
        root.addView(TextView(this).apply {
            text = "FortRush · pruebas LAN y del motor JS"
            textSize = 22f
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2))
        status = TextView(this).apply {
            text = "Conecta ambos teléfonos a la misma Wi-Fi o al punto de acceso del otro móvil."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 24)
        }
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(button("Anunciar esta partida") { withLanPermission { startHost() } }, LinearLayout.LayoutParams(-1, -2))
        root.addView(button("Buscar anfitrión") { withLanPermission { startClient() } }, LinearLayout.LayoutParams(-1, -2))
        root.addView(button("Comprobar motor de combate JS") { runEngineParity() }, LinearLayout.LayoutParams(-1, -2))
        root.addView(button("Detener pruebas LAN") { stopLan(); status.text = "Pruebas detenidas." }, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    private fun button(label: String, action: () -> Unit) =
        Button(this).apply { text = label; setOnClickListener { action() } }

    private fun withLanPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 37 &&
            checkSelfPermission(LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(LOCAL_NETWORK_PERMISSION), REQUEST_LOCAL_NETWORK)
        } else action()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCAL_NETWORK) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                setStatus("Permiso concedido. Pulsa otra vez la acción LAN.")
            } else setStatus("Sin permiso de red local, Android bloquea NSD y los sockets en SDK 37.")
        }
    }

    private fun startHost() {
        stopLan()
        holdMulticastLock()
        host = LanHost(nsd, ::setStatus).also { it.start() }
    }

    private fun startClient() {
        stopLan()
        holdMulticastLock()
        client = LanClient(nsd, ::setStatus).also { it.findAndConnect() }
    }

    private fun holdMulticastLock() {
        if (multicastLock?.isHeld == true) return
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("FortRushLanPrototype").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun stopLan() {
        host?.stop()
        client?.stop()
        host = null
        client = null
        multicastLock?.let { if (it.isHeld) it.release() }
        multicastLock = null
    }

    private fun setStatus(message: String) = runOnUiThread { status.text = message }

    private fun runEngineParity() {
        status.text = "Ejecutando los módulos originales de combate en QuickJS…"
        Thread({
            try {
                val (actual, expected) = QuickJsParityRunner.run(this)
                check(actual == expected) { "DIFERENCIA entre motor Node y Android QuickJS" }
                setStatus("Motor JS: equivalencia exacta con Node ✓")
            } catch (error: Throwable) {
                setStatus("Error de prueba JS: ${error.message ?: error.javaClass.simpleName}")
            }
        }, "FortRush-engine-parity").start()
    }

    override fun onDestroy() {
        stopLan()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_LOCAL_NETWORK = 301
        private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
