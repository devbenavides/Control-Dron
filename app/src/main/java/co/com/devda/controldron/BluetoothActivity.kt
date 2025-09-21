package co.com.devda.controldron

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.UUID

class BluetoothActivity : AppCompatActivity() {


    private val REQUEST_PERMISSIONS = 1
    private val uuidSPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private var bluetoothAdapter: BluetoothAdapter? = null
    private lateinit var listViewDevices: ListView
    private lateinit var buttonScan: Button

    private val devicesList = mutableListOf<BluetoothDevice>()
    private lateinit var listAdapter: ArrayAdapter<String>
    private val messageLog = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bluetooth)

        listViewDevices = findViewById(R.id.listViewDevices)
        buttonScan = findViewById(R.id.btnScan)

        listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1)
        listViewDevices.adapter = listAdapter

        checkAndRequestPermissions()
        registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_FOUND))
        registerReceiver(bondReceiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED))

        buttonScan.setOnClickListener { startDiscovery() }

        listViewDevices.setOnItemClickListener { _, _, position, _ ->
            val device = devicesList[position]
            if (device.bondState == BluetoothDevice.BOND_NONE) {
                pairDevice(device)
            } else {
                connectDevice(device)
            }
        }

    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            // Bluetooth activado, puedes continuar con el escaneo si quieres
            startDiscovery() // Por ejemplo, relanzar la búsqueda
        } else {
            Toast.makeText(this, "No se activó Bluetooth", Toast.LENGTH_SHORT).show()
        }
    }

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.entries.all { it.value == true }
        if (granted) {
            startDiscovery()
        } else {
            Toast.makeText(this, "Permisos necesarios no concedidos", Toast.LENGTH_SHORT).show()
        }
    }

    // Función para obtener el BluetoothAdapter (igual que antes)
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

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
                permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (permissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissions.toTypedArray(), REQUEST_PERMISSIONS)
        }
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }
    private fun promptEnableLocation() {
        Toast.makeText(this, "Activa la ubicación para escanear dispositivos Bluetooth", Toast.LENGTH_LONG).show()
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }, 2000)

    }

    private fun startDiscovery() {

        val permissionsNeeded = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
                permissionsNeeded.add(Manifest.permission.BLUETOOTH_SCAN)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                permissionsNeeded.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (permissionsNeeded.isNotEmpty()) {
            requestPermissionsLauncher.launch(permissionsNeeded.toTypedArray())
            return
        }

        val adapter = getBluetoothAdapter()

        if (adapter == null) {
            Toast.makeText(this, "Bluetooth no soportado en este dispositivo", Toast.LENGTH_SHORT).show()
            return
        }

        if (!adapter.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            enableBluetoothLauncher.launch(enableBtIntent)
            return
        }

        if (!isLocationEnabled()) {
            promptEnableLocation()
            return
        }

        if (adapter.isDiscovering) {
            adapter.cancelDiscovery()
        }

        listAdapter.clear()
        devicesList.clear()

        if (adapter.startDiscovery()) {
            Toast.makeText(this, "Buscando dispositivos...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "No se pudo iniciar la búsqueda", Toast.LENGTH_SHORT).show()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothDevice.ACTION_FOUND) {
                val device: BluetoothDevice? =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    else
                        @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

                device?.let {
                    if (!devicesList.contains(it)) {
                        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            ContextCompat.checkSelfPermission(this@BluetoothActivity, Manifest.permission.BLUETOOTH_CONNECT)
                            != PackageManager.PERMISSION_GRANTED
                        ) "Desconocido" else it.name ?: "Desconocido"

                        devicesList.add(it)
                        listAdapter.add("$name\n${it.address}")
                        listAdapter.notifyDataSetChanged()
                    }
                }
            }
        }
    }

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
                val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                }

                val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)
                val prevBondState = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1)

                if (bondState == BluetoothDevice.BOND_BONDED && prevBondState == BluetoothDevice.BOND_BONDING) {
                    device?.let { connectDevice(it) }
                }
            }
        }
    }

    private fun connectDevice(device: BluetoothDevice) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED
        ) {
            checkAndRequestPermissions()
            return
        }

        getBluetoothAdapter()?.cancelDiscovery()
        val socket = device.createRfcommSocketToServiceRecord(uuidSPP)

        Thread {
            try {
                Log.d("BT_Debug", "🔌 Intentando conectar socket...")
                socket.connect()
                Log.d("BT_Debug", "✅ Socket conectado")

                BluetoothService.startConnection(this, socket)
                Log.d("BT_Debug", "⚙️ Servicio Bluetooth iniciado")

                startService(Intent(this, BluetoothService::class.java))

                getSharedPreferences("BluetoothPrefs", MODE_PRIVATE).edit()
                    .putString("ESP32_ADDRESS", device.address).apply()

                val prefs = getSharedPreferences("bluetooth_prefs", MODE_PRIVATE)
                prefs.edit().putBoolean("connected_once", true).apply()

                runOnUiThread {
                    Toast.makeText(this, "Conectado a ${device.name}", Toast.LENGTH_SHORT).show()

                    val mainIntent = Intent(this, MainActivity::class.java)
                    mainIntent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                    Log.d("BT_Debug", "🔁 Lanzando MainActivity")
                    startActivity(mainIntent)
                    finish()
                }
            } catch (e: IOException) {
                Log.e("BT_Debug", "❌ Error al conectar: ${e.message}")
                e.printStackTrace()
                try {
                    socket.close()
                } catch (_: IOException) {}
                runOnUiThread {
                    Toast.makeText(this, "Error al conectar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    @SuppressLint("MissingPermission")
    private fun pairDevice(device: BluetoothDevice) {
        try {
            val method = device.javaClass.getMethod("createBond")
            method.invoke(device)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Error al emparejar", Toast.LENGTH_SHORT).show()
        }
    }

    // Recepción de mensajes desde el servicio
    private val messageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val msg = intent?.getStringExtra("message")
            msg?.let {
                messageLog.append("Recibido: $it\n")
                Log.i("Message sent from ESP32 ",msg)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter("BluetoothMessage")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(messageReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(messageReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(messageReceiver)
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(receiver)
        unregisterReceiver(bondReceiver)
    }
}