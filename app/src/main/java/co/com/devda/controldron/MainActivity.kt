package co.com.devda.controldron

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import java.io.IOException
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private var bluetoothAdapter: BluetoothAdapter? = null

    private lateinit var heightText: TextView
    private lateinit var navigationText: TextView
    private lateinit var btnBluetooth: Button
    private lateinit var bluetoothStatusIcon : ImageView

    private lateinit var joystickHeight: JoystickView
    private lateinit var joystickNavigation: JoystickView

    private var toastErrorShown = false
    private var isConnecting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        checkBluetoothPermissions()
        hideSystemUI()
        setContentView(R.layout.activity_main)

        heightText = findViewById(R.id.heightText)
        navigationText = findViewById(R.id.navigationText)
        joystickHeight = findViewById(R.id.joystickHeight)
        joystickNavigation = findViewById(R.id.joystickNavigation)
        btnBluetooth = findViewById(R.id.btnBluetooth)
        bluetoothStatusIcon = findViewById(R.id.bluetoothStatusIcon)


        if (!BluetoothService.isConnected()) {
            connectToEsp32Preferably()
        }

        btnBluetooth.setOnClickListener {
            val intent = Intent(this,BluetoothActivity::class.java)
            startActivity(intent)
        }

        joystickHeight.movementListener = { values ->
            updateLeftText(yaw = values.x, throttle = values.y)

        }
        joystickHeight.directionListener = { dir ->
            // Aquí puedes usar la dirección si quieres mostrar o usar en lógica
        }

        joystickNavigation.movementListener = { values ->
            updateRightText(pitch = values.y, roll = values.x)
        }
        joystickNavigation.directionListener = { dir ->
            // Lo mismo para el joystick derecho
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
                return
            }
        }

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }

        registerReceiver(bluetoothReceiver, filter)

        val isConnected = BluetoothService.isConnected() // Usa tu clase real
        updateConnectionIcon(isConnected)

    }
    private fun getBluetoothAdapter(): BluetoothAdapter? {
        if (bluetoothAdapter == null) {
            val manager = getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager
            bluetoothAdapter = manager?.adapter
            if (bluetoothAdapter == null) {
                Log.e("BT_Debug", "⚠️ Bluetooth no soportado en este dispositivo")
            } else {
                Log.d("BT_Debug", "✅ bluetoothAdapter inicializado")
            }
        }
        return bluetoothAdapter
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action

            if (action == null) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w("BT_Receiver", "❌ Permiso BLUETOOTH_CONNECT no concedido")
                return
            }

            when (action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    }

                    val deviceName = device?.name ?: "Desconocido"
                    Log.d("BT_Receiver", "✅ Dispositivo conectado: $deviceName")
                    updateConnectionIcon(true)
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        }

                        val deviceName = device?.name ?: "Desconocido"
                        Log.d("BT_Receiver", "🔌 Dispositivo desconectado: $deviceName")
                        updateConnectionIcon(false)
                }

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (state == BluetoothAdapter.STATE_OFF) {
                        Log.d("BT_Receiver", "⚠️ Bluetooth apagado")
                        updateConnectionIcon(false)
                    }
                }
            }
        }
    }
    private fun updateConnectionIcon(connected: Boolean) {
        runOnUiThread {
            val iconRes = if (connected) R.drawable.ic_bluetooth_connected else R.drawable.ic_bluetooth_disabled
            findViewById<ImageView>(R.id.bluetoothStatusIcon).setImageResource(iconRes)
        }

    }

    private fun updateLeftText(yaw: Float, throttle: Float) {
        val msm = "Yaw: ${"%.2f".format(yaw)}, Throttle: ${"%.2f".format(throttle)}"
        heightText.text = msm
        sendActions(msm)
    }

    private fun updateRightText(pitch: Float, roll: Float) {
        val msm = "Pitch=${"%.2f".format(pitch)}, Roll=${"%.2f".format(roll)}"
        navigationText.text = msm
        sendActions(msm)
    }

    private fun sendActions(msg: String){
        if (msg.isNotEmpty() && BluetoothService.isConnected()) {
            BluetoothService.sendMessage((msg + "\n"))
            Log.d("Actiones ",msg)
        }
        else {
            Log.i("Actions ","Empty message ")
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            or View.SYSTEM_UI_FLAG_FULLSCREEN
                            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    )
        }
    }

    private fun connectToEsp32Preferably() {
        if (isConnecting) {
            Log.d("BT_Debug", "Ya se está intentando conectar, ignorando nueva llamada")
            return
        }

        val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        toastErrorShown = false
        isConnecting = true

        // Verificar permisos
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            Log.w("BT_Debug", "Permiso BLUETOOTH_CONNECT no concedido.")
            return
        }

        // Asegurar adapter inicializado
        val adapter = getBluetoothAdapter() ?: return

        val prefs = getSharedPreferences("BluetoothPrefs", MODE_PRIVATE)
        val savedMac = prefs.getString("ESP32_ADDRESS", null)
        val bonded = adapter.bondedDevices
        val uuidSPP = uuid

        val deviceByMac = if (!savedMac.isNullOrEmpty()) {
            bonded.find { it.address.equals(savedMac, ignoreCase = true) }
        } else null

        val device = when {
            deviceByMac != null -> {
                Log.d("BT_Debug", "Usando dispositivo emparejado por MAC: ${deviceByMac.address}")
                deviceByMac
            }
            else -> {
                Log.d("BT_Debug", "Buscando dispositivo emparejado llamado ESP32...")
                bonded.find { it.name?.contains("ESP32", ignoreCase = true) == true }
            }
        }

        if (device == null) {
            Log.e("BT_Debug", "No se encontró ningún dispositivo ESP32 emparejado")
            runOnUiThread {
                Toast.makeText(this, "No se encontró ESP32 emparejado", Toast.LENGTH_SHORT).show()
                redirectToBluetoothActivity()
            }
            return
        }

        if (BluetoothService.isConnected()) {
            Log.d("BT_Debug", "Ya conectado, omitir reconexión")
            return
        }

        Thread {
            Thread.sleep(1000) // Pequeño delay para asegurar que ESP32 esté listo

            var attempt = 0
            val maxRetries = 3
            var wasConnected = false

            getBluetoothAdapter()?.cancelDiscovery()

            while (attempt < maxRetries && !wasConnected) {
                attempt++
                var socket: BluetoothSocket? = null // 👈 Declarado aquí, fuera del try-catch

                try {
                    Log.d("BT_Debug", "Intento $attempt: conectar a ${device.name ?: device.address}")
                    socket = device.createInsecureRfcommSocketToServiceRecord(uuidSPP)

                    Thread.sleep(500) // Esperar para evitar timeout prematuro
                    socket.connect()
                    Log.d("BT_Debug", "Connect exitoso en intento $attempt")

                    wasConnected = true

                    BluetoothService.startConnection(this, socket)
                    startService(Intent(this, BluetoothService::class.java))

                    runOnUiThread {
                        Toast.makeText(
                            this,
                            "✅ Conectado a ${device.name ?: device.address}",
                            Toast.LENGTH_SHORT
                        ).show()
                        updateConnectionIcon(true)
                    }

                } catch (e: IOException) {
                    Log.e("BT_Debug", "Error al conectar en intento $attempt: ${e.message}")
                    try {
                        socket?.close()
                        Log.d("BT_Debug", "Socket cerrado tras fallo")
                    } catch (closeEx: IOException) {
                        Log.e("BT_Debug", "Error al cerrar socket: ${closeEx.message}")
                    }
                    Thread.sleep(1500)
                }
            }

            if (!wasConnected) {
                runOnUiThread {
                    if(!toastErrorShown) {
                        Toast.makeText(
                            this,
                            "🚫 No se pudo conectar al ESP32 tras $maxRetries intentos",
                            Toast.LENGTH_LONG
                        ).show()
                        toastErrorShown=true
                    }
                    updateConnectionIcon(false)
                    redirectToBluetoothActivity()
                }
            }
            isConnecting = false
        }.start()
    }

    private fun redirectToBluetoothActivity() {
        // Solo redirige si no estás ya en BluetoothActivity
        if (this.javaClass != BluetoothActivity::class.java) {
            val intent = Intent(this, BluetoothActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)
            finish()
        }
    }

    private fun checkBluetoothPermissions() {
        val permissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            }
        }

        if (permissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissions.toTypedArray(), 100)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(bluetoothReceiver)

    }

}