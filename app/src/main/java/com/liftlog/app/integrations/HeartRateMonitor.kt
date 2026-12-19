package com.liftlog.app.integrations

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.liftlog.app.data.Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** Bluetooth LE heart-rate sensor (standard Heart Rate profile: chest straps, many watches in broadcast mode). */
@SuppressLint("MissingPermission")
object HeartRateMonitor {
    private val HR_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
    private val HR_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
    private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    data class Device(val name: String, val address: String)
    data class State(
        val scanning: Boolean = false,
        val found: List<Device> = emptyList(),
        val connected: Boolean = false,
        val bpm: Int? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private val handler = Handler(Looper.getMainLooper())
    private val samples = mutableListOf<Pair<Long, Int>>()
    @Volatile private var recording = false

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasPermissions(ctx: Context) = requiredPermissions().all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun adapter(ctx: Context): BluetoothAdapter? = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = Device(result.scanRecord?.deviceName ?: result.device.name ?: "Heart rate sensor", result.device.address)
            _state.update { s -> if (s.found.any { it.address == dev.address }) s else s.copy(found = s.found + dev) }
        }
        override fun onScanFailed(errorCode: Int) { _state.update { it.copy(scanning = false, error = "Scan failed ($errorCode)") } }
    }

    fun startScan(ctx: Context) {
        val a = adapter(ctx)
        if (a == null || !a.isEnabled) { _state.update { it.copy(error = "Turn on Bluetooth to find sensors") }; return }
        if (!hasPermissions(ctx)) { _state.update { it.copy(error = "Bluetooth permission needed") }; return }
        scanCtx = ctx.applicationContext
        _state.update { it.copy(scanning = true, found = emptyList(), error = null) }
        val filters = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(HR_SERVICE)).build())
        a.bluetoothLeScanner?.startScan(filters, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback)
        handler.postDelayed({ stopScan(ctx) }, 20_000)
    }

    private var scanCtx: Context? = null
    fun stopScan(ctx: Context? = scanCtx) {
        handler.removeCallbacksAndMessages(null)
        runCatching { ctx?.let { adapter(it)?.bluetoothLeScanner?.stopScan(scanCallback) } }
        _state.update { it.copy(scanning = false) }
    }

    fun pair(ctx: Context, address: String, name: String) {
        stopScan(ctx)
        Repository.updateSettings { it.copy(hrDeviceAddress = address, hrDeviceName = name) }
        connect(ctx)
    }

    fun forget(ctx: Context) {
        disconnect()
        Repository.updateSettings { it.copy(hrDeviceAddress = null, hrDeviceName = null) }
    }

    /** Connects to the saved sensor if there is one and we're allowed to. */
    fun connect(ctx: Context) {
        val addr = Repository.data.settings.hrDeviceAddress ?: return
        if (!hasPermissions(ctx) || gatt != null) return
        val a = adapter(ctx) ?: return
        val device = runCatching { a.getRemoteDevice(addr) }.getOrNull() ?: return
        gatt = device.connectGatt(ctx.applicationContext, true, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
        _state.update { it.copy(connected = false, bpm = null) }
    }

    fun startSession() { synchronized(samples) { samples.clear() }; recording = true }

    fun endSession(): List<Pair<Long, Int>> {
        recording = false
        return synchronized(samples) { samples.toList().also { samples.clear() } }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) { _state.update { it.copy(connected = true, error = null) }; g.discoverServices() }
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) _state.update { it.copy(connected = false, bpm = null) }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val ch = g.getService(HR_SERVICE)?.getCharacteristic(HR_MEASUREMENT) ?: return
            g.setCharacteristicNotification(ch, true)
            val desc = ch.getDescriptor(CCCD) ?: return
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            else @Suppress("DEPRECATION") run { desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(desc) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) = handle(value)

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") ch.value?.let { handle(it) }
        }
    }

    private fun handle(v: ByteArray) {
        if (v.size < 2) return
        val sixteen = (v[0].toInt() and 0x01) != 0
        val bpm = if (sixteen && v.size >= 3) (v[1].toInt() and 0xFF) or ((v[2].toInt() and 0xFF) shl 8) else v[1].toInt() and 0xFF
        if (bpm <= 0) return
        _state.update { it.copy(bpm = bpm) }
        if (recording) synchronized(samples) {
            val now = System.currentTimeMillis()
            if (samples.isEmpty() || now - samples.last().first >= 1000) samples += now to bpm
        }
    }
}
