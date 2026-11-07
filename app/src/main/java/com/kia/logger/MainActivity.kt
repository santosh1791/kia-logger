package com.kia.logger

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.kia.logger.bluetooth.BluetoothService
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var tvConnectionStatus: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var tvRpm: TextView
    private lateinit var tvAccel: TextView
    private lateinit var tvBrake: TextView
    private lateinit var tvHeadlamp: TextView
    private lateinit var tvAcTemp: TextView
    private lateinit var tvGear: TextView
    private lateinit var tvHealth: TextView
    private lateinit var tvRawLogs: TextView
    private lateinit var btnExport: Button
    private lateinit var btnConnectBt: Button

    private var bluetoothAdapter: BluetoothAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvConnectionStatus = findViewById(R.id.tvConnectionStatus)
        tvSpeed = findViewById(R.id.tvSpeed)
        tvRpm = findViewById(R.id.tvRpm)
        tvAccel = findViewById(R.id.tvAccel)
        tvBrake = findViewById(R.id.tvBrake)
        tvHeadlamp = findViewById(R.id.tvHeadlamp)
        tvAcTemp = findViewById(R.id.tvAcTemp)
        tvGear = findViewById(R.id.tvGear)
        tvHealth = findViewById(R.id.tvHealth)
        tvRawLogs = findViewById(R.id.tvRawLogs)
        btnExport = findViewById(R.id.btnExport)
        btnConnectBt = findViewById(R.id.btnConnectBt)

        // Bluetooth Setup
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter

        btnConnectBt.setOnClickListener { checkPermissionsAndConnect() }

        simulateDataForDemo()
    }

    private fun checkPermissionsAndConnect() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN, Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            showPairedDevicesDialog()
        } else {
            requestPermissionsLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    private val requestPermissionsLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.all { it.value }) {
            showPairedDevicesDialog()
        } else {
            Toast.makeText(this, "Bluetooth permissions required", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showPairedDevicesDialog() {
        if (bluetoothAdapter == null) return
        
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return
        }

        val pairedDevices: Set<BluetoothDevice>? = bluetoothAdapter?.bondedDevices
        val deviceList = mutableListOf<String>()
        val deviceAddresses = mutableListOf<String>()

        pairedDevices?.forEach { device ->
            val name = try { device.name ?: "Unknown Device" } catch (e: SecurityException) { "Unknown Device" }
            deviceList.add("$name\n${device.address}")
            deviceAddresses.add(device.address)
        }

        if (deviceList.isEmpty()) {
            Toast.makeText(this, "No paired Bluetooth devices found", Toast.LENGTH_LONG).show()
            return
        }

        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, deviceList)
        AlertDialog.Builder(this)
            .setTitle("Select OBD-II Device")
            .setAdapter(adapter) { _, which ->
                val intent = Intent(this, BluetoothService::class.java)
                intent.putExtra("device_address", deviceAddresses[which])
                startService(intent)
                tvConnectionStatus.text = "Status: Connecting..."
            }
            .show()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply {
            addAction(BluetoothService.ACTION_BT_CONNECTED)
            addAction(BluetoothService.ACTION_BT_DISCONNECTED)
            addAction(BluetoothService.ACTION_BT_DATA)
            addAction(BluetoothService.ACTION_BT_ERROR)
        }
        ContextCompat.registerReceiver(this, btReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(btReceiver)
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothService.ACTION_BT_CONNECTED -> {
                    tvConnectionStatus.text = "Status: Bluetooth Connected"
                    tvConnectionStatus.setTextColor(Color.parseColor("#4CAF50"))
                }
                BluetoothService.ACTION_BT_DISCONNECTED -> {
                    tvConnectionStatus.text = "Status: Bluetooth Disconnected"
                    tvConnectionStatus.setTextColor(Color.parseColor("#FF5252"))
                }
                BluetoothService.ACTION_BT_DATA -> {
                    val rawData = intent.getStringExtra("raw_data") ?: ""
                    appendLog(rawData)
                    parseCanData(rawData)
                }
                BluetoothService.ACTION_BT_ERROR -> {
                    val msg = intent.getStringExtra("message")
                    tvConnectionStatus.text = "Status: Error"
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun appendLog(msg: String) {
        val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val time = sdf.format(Date())
        tvRawLogs.append("[$time] $msg\n")
        if (tvRawLogs.text.length > 5000) {
            tvRawLogs.text = tvRawLogs.text.substring(tvRawLogs.text.length - 4000)
        }
    }

    private fun parseCanData(data: String) {
        // Implement logic for Bluetooth OBD-II (ELM327) responses
        if (data.contains("410D")) {
            val speed = data.substringAfter("410D").trim().take(2).toIntOrNull(16) ?: 0
            tvSpeed.text = "$speed km/h"
        }
    }

    private fun simulateDataForDemo() {
        var tick = 0
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                tick++
                if (tvConnectionStatus.text.contains("Disconnected") || tvConnectionStatus.text.contains("Bluetooth Connected")) {
                    tvSpeed.text = "${(Math.random() * 80).toInt()} km/h"
                    tvRpm.text = "${1000 + (Math.random() * 2000).toInt()}"
                    tvAcTemp.text = "22.5 °C"
                    tvGear.text = "D"
                    tvHealth.text = "GOOD"
                    tvHeadlamp.text = "OFF"
                    tvAccel.text = "${(Math.random() * 40).toInt()}%"
                    appendLog("BT-OBD DATA: 41 0D ${Integer.toHexString((Math.random() * 100).toInt()).uppercase()}")
                }
                handler.postDelayed(this, 2000)
            }
        }
        handler.post(runnable)
    }
}
