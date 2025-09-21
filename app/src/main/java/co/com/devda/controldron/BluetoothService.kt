package co.com.devda.controldron

import android.app.Service
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.os.IBinder
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class BluetoothService : Service() {

    companion object {
        private var socket: BluetoothSocket? = null
        private var connectedThread: ConnectedThread? = null

        // Referencia segura al contexto de aplicación
        private var appContext: Context? = null

        fun startConnection(context: Context, bluetoothSocket: BluetoothSocket) {
            stopConnection() // Asegura cerrar conexión anterior

            socket = bluetoothSocket

            // Usar applicationContext para evitar memory leaks
            appContext = context.applicationContext

            connectedThread = ConnectedThread(bluetoothSocket)
            connectedThread?.start()

            sendStatusBroadcast(true)
        }

        fun sendMessage(message: String) {
            connectedThread?.write((message + "\n").toByteArray())
        }

        fun isConnected(): Boolean {
            return socket?.isConnected == true
        }

        fun stopConnection() {
            try {
                connectedThread?.interrupt()
                connectedThread = null

                socket?.close()
                socket = null

                sendStatusBroadcast(false)

            } catch (e: IOException) {
                e.printStackTrace()
            }
        }

        private fun sendStatusBroadcast(connected: Boolean) {
            appContext?.let {
                val intent = Intent("BluetoothStatus")
                intent.putExtra("connected", connected)
                it.sendBroadcast(intent)
            }
        }

        private fun sendMessageBroadcast(message: String) {
            appContext?.let {
                val intent = Intent("BluetoothMessage")
                intent.putExtra("message", message)
                it.sendBroadcast(intent)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
    }

    override fun onDestroy() {
        super.onDestroy()
        stopConnection()

        // Limpia la referencia al contexto para evitar memory leaks
        appContext = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private class ConnectedThread(
        private val socket: BluetoothSocket
    ) : Thread() {

        private val inputStream: InputStream = socket.inputStream
        private val outputStream: OutputStream = socket.outputStream
        private val buffer = ByteArray(1024)

        override fun run() {
            try {
                while (!isInterrupted) {
                    val bytes = inputStream.read(buffer)
                    if (bytes > 0) {
                        val message = String(buffer, 0, bytes)
                        sendMessageBroadcast(message)
                    }
                }
            } catch (e: IOException) {
                e.printStackTrace()
            } finally {
                try {
                    socket.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
                sendStatusBroadcast(false)
            }
        }

        fun write(bytes: ByteArray) {
            try {
                outputStream.write(bytes)
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }
}