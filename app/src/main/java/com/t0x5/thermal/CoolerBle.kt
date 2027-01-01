package com.t0x5.thermal

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Minimal Android BLE GATT transport for the Flydigi B8X cooler.
 * Only moves bytes; protocol parsing lives in [CoolerProtocol].
 */
internal class CoolerBle(private val context: Context) {

    interface Listener {
        fun onScanState(scanning: Boolean, error: String?)

        fun onDevice(name: String, mac: String, rssi: Int)

        fun onConnecting()

        fun onReady()

        fun onDisconnected(error: String?)

        fun onNotify(bytes: ByteArray)

        fun onError(message: String)
    }

    var listener: Listener? = null

    private val handler = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter?
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private var scanner: BluetoothLeScanner? = null

    @Volatile private var scanning = false

    @Volatile private var gatt: BluetoothGatt? = null

    @Volatile private var writeChar: BluetoothGattCharacteristic? = null

    @Volatile private var notifyChar: BluetoothGattCharacteristic? = null

    @Volatile private var connected = false

    private val queue = ArrayDeque<ByteArray>()

    private var writing = false

    private val writeTimeout =
        Runnable {
            writing = false
            pump()
        }

    private val scanCallback =
        object : ScanCallback() {
            @SuppressLint("MissingPermission")
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                if (!scanning || result == null) return
                val recordName = result.scanRecord?.deviceName
                val deviceName =
                    recordName
                        ?: try {
                            result.device.name
                        } catch (_: SecurityException) {
                            null
                        }
                if (deviceName == null || !CoolerProtocol.isFlydigiName(deviceName)) return
                val mac =
                    try {
                        result.device.address
                    } catch (_: SecurityException) {
                        return
                    }
                if (mac.isNullOrEmpty()) return
                listener?.onDevice(deviceName, mac, result.rssi)
            }

            override fun onScanFailed(errorCode: Int) {
                scanning = false
                scanner = null
                listener?.onScanState(false, "扫描失败（错误码 $errorCode）")
            }
        }

    private val gattCallback =
        object : BluetoothGattCallback() {
            @SuppressLint("MissingPermission")
            override fun onConnectionStateChange(g: BluetoothGatt?, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        g?.discoverServices()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        connected = false
                        writeChar = null
                        notifyChar = null
                        if (gatt === g) gatt = null
                        try {
                            g?.close()
                        } catch (_: Exception) {
                        }
                        listener?.onDisconnected(null)
                    }
                }
            }

            @SuppressLint("MissingPermission")
            @Suppress("DEPRECATION")
            override fun onServicesDiscovered(g: BluetoothGatt?, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    listener?.onError("服务发现失败（$status）")
                    return
                }
                if (g == null) return
                val service = g.getService(CoolerProtocol.serviceUuid)
                val wc = service?.getCharacteristic(CoolerProtocol.writeUuid)
                val nc = service?.getCharacteristic(CoolerProtocol.notifyUuid)
                if (wc == null || nc == null) {
                    listener?.onError("未找到 FFE1/FFE4 特征")
                    return
                }
                writeChar = wc
                notifyChar = nc
                g.setCharacteristicNotification(nc, true)
                val cccd = nc.getDescriptor(CoolerProtocol.cccdUuid)
                if (cccd == null) {
                    listener?.onError("未找到通知描述符")
                    return
                }
                val enabled =
                    try {
                        if (Build.VERSION.SDK_INT >= 33) {
                            g.writeDescriptor(cccd, byteArrayOf(0x01, 0x00)) ==
                                BluetoothStatusCodes.SUCCESS
                        } else {
                            cccd.value = byteArrayOf(0x01, 0x00)
                            g.writeDescriptor(cccd)
                        }
                    } catch (_: SecurityException) {
                        false
                    }
                if (!enabled) listener?.onError("无法启用设备通知")
            }

            override fun onDescriptorWrite(
                g: BluetoothGatt?,
                descriptor: BluetoothGattDescriptor?,
                status: Int,
            ) {
                if (descriptor?.uuid == CoolerProtocol.cccdUuid) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        connected = true
                        listener?.onReady()
                    } else {
                        listener?.onError("启用通知失败（$status）")
                    }
                }
            }

            override fun onCharacteristicChanged(
                g: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                listener?.onNotify(value)
            }

            @Deprecated("Deprecated in Java")
            @SuppressLint("MissingPermission")
            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(
                g: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
            ) {
                val value =
                    try {
                        characteristic.value
                    } catch (_: SecurityException) {
                        null
                    }
                if (value != null) listener?.onNotify(value)
            }

            override fun onCharacteristicWrite(
                g: BluetoothGatt?,
                characteristic: BluetoothGattCharacteristic?,
                status: Int,
            ) {
                if (characteristic?.uuid == CoolerProtocol.writeUuid) {
                    writing = false
                    handler.removeCallbacks(writeTimeout)
                    handler.postDelayed({ pump() }, 35)
                }
            }
        }

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_CONNECT,
            )
        else arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasPermissions(): Boolean =
        requiredPermissions().all {
            context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

    fun missingPermissions(): Array<String> =
        requiredPermissions()
            .filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            .toTypedArray()

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasPermissions()) {
            listener?.onScanState(false, "缺少蓝牙权限")
            return
        }
        val a = adapter
        if (a == null) {
            listener?.onScanState(false, "此设备不支持蓝牙")
            return
        }
        if (!a.isEnabled) {
            listener?.onScanState(false, "请先开启蓝牙")
            return
        }
        val s =
            try {
                a.bluetoothLeScanner
            } catch (_: SecurityException) {
                null
            }
        if (s == null) {
            listener?.onScanState(false, "无法获取蓝牙扫描器")
            return
        }
        stopScan()
        val settings =
            ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setReportDelay(0L)
                .build()
        try {
            scanner = s
            scanning = true
            s.startScan(emptyList<ScanFilter>(), settings, scanCallback)
            listener?.onScanState(true, null)
        } catch (e: Exception) {
            scanner = null
            scanning = false
            listener?.onScanState(false, "启动扫描失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val was = scanning
        scanning = false
        val s = scanner
        scanner = null
        if (s != null) {
            try {
                s.stopScan(scanCallback)
            } catch (_: Exception) {
            }
        }
        if (was) listener?.onScanState(false, null)
    }

    @SuppressLint("MissingPermission")
    fun connect(mac: String) {
        if (!hasPermissions()) {
            listener?.onError("缺少蓝牙连接权限")
            return
        }
        val a = adapter
        if (a == null || !a.isEnabled) {
            listener?.onError("蓝牙未开启")
            return
        }
        stopScan()
        disconnectGatt()
        val device =
            try {
                a.getRemoteDevice(mac)
            } catch (e: Exception) {
                listener?.onError("无效的设备地址：$mac")
                return
            }
        listener?.onConnecting()
        try {
            val created =
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            if (created == null) {
                listener?.onError("连接失败")
            } else {
                gatt = created
            }
        } catch (e: SecurityException) {
            listener?.onError("缺少蓝牙连接权限")
        } catch (e: Exception) {
            listener?.onError("连接失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun disconnect() {
        stopScan()
        disconnectGatt()
        listener?.onDisconnected(null)
    }

    @SuppressLint("MissingPermission")
    private fun disconnectGatt() {
        handler.removeCallbacks(writeTimeout)
        writing = false
        queue.clear()
        connected = false
        writeChar = null
        notifyChar = null
        val g = gatt
        gatt = null
        if (g != null) {
            try {
                g.disconnect()
            } catch (_: Exception) {
            }
            try {
                g.close()
            } catch (_: Exception) {
            }
        }
    }

    fun write(frame: ByteArray) {
        if (!connected) return
        queue.addLast(frame)
        pump()
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun pump() {
        if (writing) return
        val g = gatt ?: return
        val ch = writeChar ?: return
        val frame = if (queue.isEmpty()) null else queue.removeFirst()
        if (frame == null) return
        writing = true
        val ok =
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(
                        ch,
                        frame,
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                    ) == BluetoothStatusCodes.SUCCESS
                } else {
                    ch.value = frame
                    g.writeCharacteristic(ch)
                }
            } catch (_: SecurityException) {
                false
            }
        if (!ok) {
            writing = false
            handler.postDelayed({ pump() }, 60)
        } else {
            handler.postDelayed(writeTimeout, 220)
        }
    }
}
