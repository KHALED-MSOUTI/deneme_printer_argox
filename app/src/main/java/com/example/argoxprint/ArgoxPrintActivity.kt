package com.example.argoxprint

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class ArgoxPrintActivity : AppCompatActivity() {
    private lateinit var usbManager: UsbManager
    private lateinit var statusText: TextView
    private lateinit var printButton: Button

    private var currentDevice: UsbDevice? = null

    private val usbPermissionAction = "com.example.argoxprint.USB_PERMISSION"

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (usbPermissionAction != intent.action) return
            val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE) ?: return
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            if (granted) {
                currentDevice = device
                statusText.text = "USB permission granted for ${device.productName ?: "Argox printer"}."
            } else {
                statusText.text = "USB permission denied for printer."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        statusText = findViewById(R.id.status_text)
        printButton = findViewById(R.id.print_button)

        registerReceiver(usbPermissionReceiver, IntentFilter(usbPermissionAction))

        printButton.setOnClickListener {
            val device = findArgoxPrinter()
            if (device == null) {
                statusText.text = "No USB printer detected. Plug in the Argox OS-214 Plus."
                return@setOnClickListener
            }
            requestPermission(device)
            if (usbManager.hasPermission(device)) {
                currentDevice = device
                val result = printSampleLabel(device)
                statusText.text = result
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(usbPermissionReceiver)
    }

    private fun requestPermission(device: UsbDevice) {
        if (usbManager.hasPermission(device)) return
        val permissionIntent = PendingIntent.getBroadcast(
            this,
            0,
            Intent(usbPermissionAction),
            PendingIntent.FLAG_IMMUTABLE
        )
        usbManager.requestPermission(device, permissionIntent)
    }

    private fun findArgoxPrinter(): UsbDevice? {
        return usbManager.deviceList.values.firstOrNull { device ->
            deviceHasPrinterInterface(device)
        }
    }

    private fun deviceHasPrinterInterface(device: UsbDevice): Boolean {
        for (i in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(i)
            if (usbInterface.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                return true
            }
        }
        return false
    }

    private fun printSampleLabel(device: UsbDevice): String {
        val usbInterface = findPrinterInterface(device) ?: return "Printer interface not found."
        val endpoint = findOutEndpoint(usbInterface) ?: return "Printer endpoint not found."

        val connection = usbManager.openDevice(device) ?: return "Unable to open printer connection."
        if (!connection.claimInterface(usbInterface, true)) {
            connection.close()
            return "Unable to claim printer interface."
        }

        val labelCommand = buildPplbLabel(
            title = "ARGOX OS-214 PLUS",
            subtitle = "USB LABEL",
            barcodeData = "ARGOX-214PLUS"
        )
        val bytes = labelCommand.toByteArray(Charsets.US_ASCII)
        val sent = connection.bulkTransfer(endpoint, bytes, bytes.size, 2_000)

        connection.releaseInterface(usbInterface)
        connection.close()

        return if (sent > 0) "Label sent to printer." else "Failed to send label data."
    }

    private fun findPrinterInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(i)
            if (usbInterface.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                return usbInterface
            }
        }
        return null
    }

    private fun findOutEndpoint(usbInterface: UsbInterface): UsbEndpoint? {
        for (i in 0 until usbInterface.endpointCount) {
            val endpoint = usbInterface.getEndpoint(i)
            if (endpoint.direction == UsbConstants.USB_DIR_OUT) {
                return endpoint
            }
        }
        return null
    }

    private fun buildPplbLabel(title: String, subtitle: String, barcodeData: String): String {
        return listOf(
            "N", // Clear image buffer.
            "q400", // Set label width to 400 dots (about 2 inches at 203 dpi).
            "Q203,24", // Label length 203 dots (1 inch) + gap 24 dots.
            "D10", // Print density.
            "A20,20,0,3,1,1,N,\"$title\"",
            "A20,60,0,2,1,1,N,\"$subtitle\"",
            "B20,110,0,1,2,4,80,N,\"$barcodeData\"",
            "P1" // Print one label.
        ).joinToString(separator = "\n", postfix = "\n")
    }
}
