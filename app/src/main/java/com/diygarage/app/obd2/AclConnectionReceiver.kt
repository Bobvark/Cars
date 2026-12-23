package com.diygarage.app.obd2

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.diygarage.app.data.local.dao.VehicleDao
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class AclConnectionReceiver : BroadcastReceiver() {

    @Inject lateinit var vehicleDao: VehicleDao

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        @Suppress("DEPRECATION")
        val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
        val mac = device.address ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val matchedVehicle = vehicleDao.getVehicleByMac(mac)
                if (matchedVehicle != null) {
                    ObdAutoConnectBus.emitMatchedMac(matchedVehicle.id, mac)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

object ObdAutoConnectBus {
    private val _pendingVehicleId = kotlinx.coroutines.flow.MutableSharedFlow<Pair<Long, String>>(extraBufferCapacity = 4)
    val pendingVehicleId: kotlinx.coroutines.flow.SharedFlow<Pair<Long, String>> = _pendingVehicleId

    fun emitMatchedMac(vehicleId: Long, macAddress: String) {
        _pendingVehicleId.tryEmit(vehicleId to macAddress)
    }
}
