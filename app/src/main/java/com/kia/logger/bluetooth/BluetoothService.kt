package com.kia.logger.bluetooth

import android.Manifest
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.*

class BluetoothService : Service() {

    companion object {
        const val ACTION_BT_CONNECTED = "com.kia.logger.BT_CONNECTED"
        const val ACTION_BT_DISCONNECTED = "com.kia.logger.BT_DISCONNECTED"
        const val ACTION_BT_DATA = "com.kia.logger.BT_DATA"
        const val ACTION_BT_ERROR = "com.kia.logger.BT_ERROR"
        
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val TAG = "BluetoothService"

        // OBD-II Polling Commands
        private val POLL_COMMANDS = arrayOf("010C\r", "010D\r", "0104\r", "0105\r")
    }

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var connectThread: ConnectThread? = null
    private var connectedThread: ConnectedThread? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isPolling = false

    override fun onCreate() {
        super.onCreate()
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val address = intent?.getStringExtra("device_address")
        if (address != null) {
            val device = bluetoothAdapter?.getRemoteDevice(address)
            if (device != null) {
                connect(device)
            }
        }
        return START_STICKY
    }

    @Synchronized
    private fun connect(device: BluetoothDevice) {
        connectThread?.cancel()
        connectThread = ConnectThread(device)
        connectThread?.start()
    }

    @Synchronized
    private fun connected(socket: BluetoothSocket) {
        connectThread = null
        connectedThread?.cancel()
        connectedThread = ConnectedThread(socket)
        connectedThread?.start()
        
        sendBroadcast(Intent(ACTION_BT_CONNECTED))
        startAutoPolling()
    }

    private fun startAutoPolling() {
        isPolling = true
        var index = 0
        val pollingRunnable = object : Runnable {
            override fun run() {
                if (!isPolling) return
                val command = POLL_COMMANDS[index]
                write(command)
                index = (index + 1) % POLL_COMMANDS.size
                handler.postDelayed(this, 1000) // Poll every 1 second
            }
        }
        handler.post(pollingRunnable)
    }

    private fun stopAutoPolling() {
        isPolling = false
    }

    fun write(data: String) {
        connectedThread?.write(data.toByteArray())
    }

    private inner class ConnectThread(private val device: BluetoothDevice) : Thread() {
        private val mmSocket: BluetoothSocket? by lazy(LazyThreadSafetyMode.NONE) {
            try {
                if (ActivityCompat.checkSelfPermission(this@BluetoothService, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    return@lazy null
                }
                device.createRfcommSocketToServiceRecord(SPP_UUID)
            } catch (e: IOException) {
                Log.e(TAG, "Socket creation failed", e)
                null
            }
        }

        override fun run() {
            if (ActivityCompat.checkSelfPermission(this@BluetoothService, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
                bluetoothAdapter?.cancelDiscovery()
            }
            
            try {
                mmSocket?.connect()
                mmSocket?.let { connected(it) }
            } catch (e: IOException) {
                Log.e(TAG, "Connect failed", e)
                try {
                    mmSocket?.close()
                } catch (e2: IOException) {
                    Log.e(TAG, "Could not close the client socket", e2)
                }
                sendBroadcast(Intent(ACTION_BT_ERROR).putExtra("message", "Connection failed: ${e.message}"))
                return
            }
        }

        fun cancel() {
            try {
                mmSocket?.close()
            } catch (e: IOException) {
                Log.e(TAG, "Could not close the client socket", e)
            }
        }
    }

    private inner class ConnectedThread(private val mmSocket: BluetoothSocket) : Thread() {
        private val mmInStream: InputStream = mmSocket.inputStream
        private val mmOutStream: OutputStream = mmSocket.outputStream

        override fun run() {
            val buffer = ByteArray(1024)
            var bytes: Int

            while (true) {
                try {
                    bytes = mmInStream.read(buffer)
                    val readMessage = String(buffer, 0, bytes).trim()
                    if (readMessage.isNotEmpty()) {
                        val intent = Intent(ACTION_BT_DATA)
                        intent.putExtra("raw_data", readMessage)
                        sendBroadcast(intent)
                    }
                } catch (e: IOException) {
                    Log.e(TAG, "Input stream disconnected", e)
                    sendBroadcast(Intent(ACTION_BT_DISCONNECTED))
                    stopAutoPolling()
                    break
                }
            }
        }

        fun write(buffer: ByteArray) {
            try {
                mmOutStream.write(buffer)
            } catch (e: IOException) {
                Log.e(TAG, "Exception during write", e)
            }
        }

        fun cancel() {
            try {
                mmSocket.close()
            } catch (e: IOException) {
                Log.e(TAG, "Could not close the connect socket", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAutoPolling()
        connectThread?.cancel()
        connectedThread?.cancel()
    }
}
