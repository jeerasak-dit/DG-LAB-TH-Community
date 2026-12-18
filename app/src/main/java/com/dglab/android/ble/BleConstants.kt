package com.dglab.android.ble

import java.util.UUID

object BleConstants {
    val COYOTE_SERVICE_UUID: UUID = UUID.fromString("0000180c-0000-1000-8000-00805f9b34fb")
    val WRITE_UUID: UUID = UUID.fromString("0000150a-0000-1000-8000-00805f9b34fb")
    val NOTIFY_UUID: UUID = UUID.fromString("0000150b-0000-1000-8000-00805f9b34fb")
    val BATTERY_UUID: UUID = UUID.fromString("00001500-0000-1000-8000-00805f9b34fb")
    val STD_BATTERY_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    val DEVICE_NAME_UUID: UUID = UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val PREFIX_COYOTE = "47L121000"
    const val PREFIX_CIVET = "47L124000"
    const val PREFIX_OPOSSUM = "47L127000"
    const val PREFIX_PAWPRINT = "47L120300"

    const val LOVE_SPOUSE_MANUFACTURER_ID = 0xFFF0
}

data class ScannedBleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val isPreferredMatch: Boolean = false,
    val isLastSaved: Boolean = false,
    val uuidHint: String = ""
)
