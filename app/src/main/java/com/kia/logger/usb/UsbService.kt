package com.kia.logger.usb

import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.IBinder

// A simplified skeleton for USB Serial communication setup.
// In actual deployment, this service interfaces heavily with the hardware
// via UsbManager and UsbDeviceConnection.
class UsbService : Service() {

    companion object {
        const val ACTION_USB_CONNECTED = "com.kia.logger.USB_CONNECTED"
        const val ACTION_USB_DISCONNECTED = "com.kia.logger.USB_DISCONNECTED"
        const val ACTION_USB_DATA = "com.kia.logger.USB_DATA"
    }

    private lateinit var usbManager: UsbManager

    override fun onCreate() {
        super.onCreate()
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        
        // At this layer, the app opens the serial port to the ELM327 or CAN Adapter
        // and spins up an async polling thread reading bytes off the wire, parsing them
        // into strings, and dispatching them via intent broadcasts.
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Perform initial connection check to see if a viable device is attached
        val deviceList = usbManager.deviceList
        if (deviceList.isNotEmpty()) {
            sendBroadcast(Intent(ACTION_USB_CONNECTED))
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
