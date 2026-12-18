@file:OptIn(ExperimentalMaterial3Api::class)

package com.dglab.android.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dglab.android.MainViewModel
import com.dglab.android.ble.LoveSpouseAdvertiser
import com.dglab.android.ble.ScannedBleDevice
import com.dglab.android.core.OfflineRule
import com.dglab.android.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun DevicesScreen(
    vm: MainViewModel,
    onRequestPermissions: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("COYOTE", "Civet", "Love Spouse", "Opossum", "PawPrint", tr("กฎออฟไลน์", "Rules"))

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { idx, title ->
                FilterChip(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    label = { Text(title, fontSize = 12.5.sp) },
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                0 -> CoyoteTab(vm, onRequestPermissions)
                1 -> CivetTab(vm, onRequestPermissions)
                2 -> LoveSpouseTab(vm)
                3 -> OpossumTab(vm, onRequestPermissions)
                4 -> PawPrintTab(vm, onRequestPermissions)
                5 -> OfflineRulesTab(vm)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LastMacQuickCard(
    deviceTitle: String,
    saved: Pair<String, String>?,
    onConnectNow: () -> Unit
) {
    if (saved == null) return
    val accent = MaterialTheme.colorScheme.secondary
    MinimalCard(borderColor = accent) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    tr("⚡ เชื่อมต่อเครื่องล่าสุด ($deviceTitle)", "⚡ Quick Reconnect ($deviceTitle)"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(saved.second, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Text(saved.first, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(
                onClick = onConnectNow,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) { Text(tr("เชื่อมทันที", "Connect"), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun BleWarningBanner(
    warning: String?,
    darkMode: Boolean,
    onRequestPermissions: () -> Unit
) {
    if (warning == null) return
    val ctx = LocalContext.current
    val bg = if (darkMode) AmberWarnBgDark else AmberWarnBgLight
    val fg = if (darkMode) AmberWarnTextDark else AmberWarnTextLight
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Warning, null, tint = fg, modifier = Modifier.size(18.dp))
                Text(warning, fontSize = 12.sp, color = fg)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRequestPermissions, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(tr("ขอสิทธิ์ BLE", "Grant BLE"), fontSize = 12.sp, color = fg, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text(tr("ตั้งค่า BT", "BT Settings"), fontSize = 12.sp, color = fg) }
                TextButton(
                    onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } },
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text(tr("ตั้งค่า GPS", "GPS Settings"), fontSize = 12.sp, color = fg) }
            }
        }
    }
}

@Composable
private fun ScannedListCard(
    title: String,
    devices: List<ScannedBleDevice>,
    isScanning: Boolean,
    onConnect: (String, String) -> Unit
) {
    if (devices.isEmpty() && !isScanning) return
    MinimalCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("$title (${devices.size})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (isScanning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        }
        if (devices.isEmpty() && isScanning) {
            Text(
                tr("กำลังค้นหาสัญญาณ BLE รอบข้าง… (เปิดเครื่องใกล้ ๆ และปิดแอป DG-LAB อื่น)", "Scanning nearby BLE devices… Keep device close and close other DG-LAB apps."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        devices.forEach { dev ->
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            dev.name,
                            fontWeight = if (dev.isPreferredMatch || dev.isLastSaved) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.5.sp,
                            color = if (dev.isPreferredMatch || dev.isLastSaved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                        if (dev.isLastSaved) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = GoldBorder.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, GoldBorder)
                            ) {
                                Text(tr("ล่าสุด", "Last"), fontSize = 9.5.sp, color = GoldText, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                            }
                        }
                    }
                    val meta = buildString {
                        append("${dev.address} • ${dev.rssi} dBm")
                        if (dev.uuidHint.isNotEmpty()) append(" • ${dev.uuidHint}")
                    }
                    Text(meta, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = { onConnect(dev.address, dev.name) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) { Text(tr("เชื่อมต่อ", "Connect"), fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun CoyoteTab(vm: MainViewModel, onRequestPermissions: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val mode by vm.coyote.connectionMode.collectAsState()
    val status by vm.coyote.statusText.collectAsState()
    val battery by vm.coyote.battery.collectAsState()
    val connName by vm.coyote.connectedName.collectAsState()
    val lastSaved by vm.coyote.lastSavedDevice.collectAsState()
    val scanned by vm.coyote.scanned.collectAsState()
    val isScanning by vm.coyote.isScanning.collectAsState()
    val warning by vm.coyote.scanWarning.collectAsState()
    val actual by vm.coyote.actualLevels.collectAsState()
    var manualMac by remember { mutableStateOf(lastSaved?.first ?: "") }

    if (mode != "BLE") {
        LastMacQuickCard("COYOTE 3.0", lastSaved) { vm.coyote.connectLastSaved() }
    }

    MinimalCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val headerTitle = if (mode == "BLE" && !connName.isNullOrBlank()) "COYOTE 3.0 • $connName" else "COYOTE 3.0"
            Text(headerTitle, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            if (mode == "BLE") {
                TextButton(onClick = { vm.coyote.refreshBattery() }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Icon(Icons.Rounded.BatteryStd, null, Modifier.size(16.dp))
                    Text(battery?.let { "$it%" } ?: tr("อ่านแบต", "Read Bat"), fontSize = 12.sp)
                }
            }
        }
        val statusShown = if (ui.isEnglish) {
            when (mode) {
                "BLE" -> "BLE Ready"
                "DEMO" -> "Demo Mode"
                else -> "Disconnected"
            }
        } else status
        Text(
            "${tr("สถานะ", "Status")}: $statusShown • ${tr("แบตเตอรี่", "Battery")}: ${battery?.let { "$it%" } ?: "—"} • ${tr("จริง", "Actual")} A=${actual.first} B=${actual.second}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        BleWarningBanner(warning, ui.darkMode, onRequestPermissions)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (isScanning) vm.coyote.stopScan() else vm.coyote.startScan(ui.showAllBle) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(if (isScanning) Icons.Rounded.Refresh else Icons.Rounded.Bluetooth, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isScanning) tr("หยุดค้นหา", "Stop Scan") else tr("ค้นหา BLE", "Scan BLE"), fontSize = 12.5.sp)
            }
            Button(
                onClick = { vm.coyote.connectDemo() },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White)
            ) { Text(tr("ทดลอง", "Demo"), fontSize = 12.5.sp) }
            if (mode != "DISCONNECTED") {
                OutlinedButton(onClick = { vm.coyote.disconnect() }, shape = RoundedCornerShape(10.dp)) {
                    Text(tr("ตัดเชื่อม", "Disconnect"), fontSize = 12.sp, color = CrimsonStop)
                }
            }
        }
        MinimalSwitchRow(
            label = tr("แสดงอุปกรณ์ BLE ทั้งหมด", "Show All BLE Devices"),
            subtitle = tr("อ่านชื่อจาก Bluetooth Alias / Raw Bytes / Discovery / GATT", "Resolves names via BT Alias / Raw Bytes / Discovery / GATT"),
            checked = ui.showAllBle,
            onCheckedChange = { vm.setShowAllBle(it) }
        )
        ExpandableCard(tr("เชื่อมต่อด้วย MAC Address โดยตรง", "Connect Directly by MAC Address")) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = manualMac,
                    onValueChange = { manualMac = it },
                    placeholder = { Text("e.g. E4:4C:8C:7B:6A:ED", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { vm.coyote.connectBle(manualMac) }, shape = RoundedCornerShape(10.dp)) {
                    Text(tr("เชื่อม", "Connect"), fontSize = 12.sp)
                }
            }
        }
    }

    ScannedListCard(tr("อุปกรณ์ที่พบ", "Devices Found"), scanned, isScanning) { addr, name -> vm.coyote.connectBle(addr, name) }
}

@Composable
private fun CivetTab(vm: MainViewModel, onRequestPermissions: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val connected by vm.civet.connected.collectAsState()
    val pressure by vm.civet.pressureKpa.collectAsState()
    val battery by vm.civet.battery.collectAsState()
    val lastSaved by vm.civet.lastSavedDevice.collectAsState()
    val scanned by vm.civet.scanned.collectAsState()
    val isScanning by vm.civet.isScanning.collectAsState()
    val warning by vm.civet.scanWarning.collectAsState()
    val cfg by vm.civetConfig.collectAsState()
    val secUnit = tr("วิ", "s")

    val shownPressure = when (cfg.source) {
        "sim" -> cfg.simulatedKpa
        else -> pressure
    }

    if (!connected) {
        LastMacQuickCard("Civet", lastSaved) { vm.civet.connectLastSaved() }
    }

    MinimalCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(tr("Civet เซนเซอร์แรงดัน", "Civet Pressure Sensor"), fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                Text(
                    "${if (connected) tr("เชื่อมต่อแล้ว", "Connected") else tr("ยังไม่เชื่อม", "Disconnected")} • ${tr("แบต", "Bat")}: ${battery?.let { "$it%" } ?: "—"} • ${ui.civetPhase}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                shownPressure?.let { "${"%.2f".format(it)} kPa" } ?: "— kPa",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        CivetPressureGraphCanvas(
            history = ui.civetHistory,
            blueLineKpa = cfg.blueLineKpa,
            redLineKpa = cfg.redLineKpa,
            currentKpa = shownPressure,
            darkMode = ui.darkMode
        )

        BleWarningBanner(warning, ui.darkMode, onRequestPermissions)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (isScanning) vm.civet.stopScan() else vm.civet.startScan(ui.showAllBle) }, shape = RoundedCornerShape(10.dp)) {
                Text(if (isScanning) tr("หยุดค้นหา", "Stop") else tr("ค้นหา Civet", "Scan Civet"), fontSize = 12.sp)
            }
            if (connected) {
                Button(onClick = { vm.civet.setStreaming(true) }, shape = RoundedCornerShape(10.dp)) { Text(tr("เริ่มรายงาน", "Stream"), fontSize = 12.sp) }
                OutlinedButton(onClick = { vm.civet.zeroPressure() }, shape = RoundedCornerShape(10.dp)) { Text(tr("ตั้ง 0", "Zero"), fontSize = 12.sp) }
            }
        }
        if (connected) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.civet.setScreenOrientation(false) }) { Text(tr("จอปกติ", "Normal"), fontSize = 12.sp) }
                OutlinedButton(onClick = { vm.civet.setScreenOrientation(true) }) { Text(tr("กลับจอ", "Flip"), fontSize = 12.sp) }
                OutlinedButton(onClick = { vm.civet.disconnect() }) { Text(tr("ตัดเชื่อม", "Disconnect"), fontSize = 12.sp, color = CrimsonStop) }
            }
        }
    }

    ScannedListCard(tr("Civet ที่พบ", "Civet Found"), scanned, isScanning) { addr, name -> vm.civet.connect(addr, name) }

    // Basic Red-Blue Rules
    ExpandableCard(
        title = tr("กฎแรงดันเส้นแดง–น้ำเงิน", "Red–Blue Pressure Rules"),
        subtitle = "${tr("แหล่ง", "Source")}: ${cfg.source} • ${"%.1f".format(cfg.blueLineKpa)} / ${"%.1f".format(cfg.redLineKpa)} kPa • ${cfg.targetChannels}",
        initiallyExpanded = true
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("off" to tr("ปิด", "Off"), "live" to tr("Civet จริง", "Live Civet"), "sim" to tr("จำลอง", "Sim")).forEach { (k, label) ->
                FilterChip(selected = cfg.source == k, onClick = { vm.updateCivetConfig(cfg.copy(source = k)) }, label = { Text(label, fontSize = 12.sp) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("A" to tr("คุมช่อง A", "Target A"), "B" to tr("คุมช่อง B", "Target B"), "A+B" to tr("คุม A+B", "Target A+B")).forEach { (k, lbl) ->
                FilterChip(selected = cfg.targetChannels == k, onClick = { vm.updateCivetConfig(cfg.copy(targetChannels = k)) }, label = { Text(lbl, fontSize = 11.5.sp) })
            }
        }
        MinimalSlider(tr("เส้นน้ำเงิน (กลับมาเล่น)", "Blue Line (Resume)"), "${"%.1f".format(cfg.blueLineKpa)} kPa", cfg.blueLineKpa.toFloat(), 1f..40f) {
            vm.updateCivetConfig(cfg.copy(blueLineKpa = it.toDouble()))
        }
        MinimalSlider(tr("เส้นแดง (สั่งพัก)", "Red Line (Rest)"), "${"%.1f".format(cfg.redLineKpa)} kPa", cfg.redLineKpa.toFloat(), 2f..50f) {
            vm.updateCivetConfig(cfg.copy(redLineKpa = it.toDouble()))
        }
        if (cfg.source == "sim") {
            MinimalSlider(tr("แรงดันจำลอง (อัปเดตกราฟสด)", "Simulated Pressure"), "${"%.1f".format(cfg.simulatedKpa)} kPa", cfg.simulatedKpa.toFloat(), 0f..40f) {
                vm.updateCivetConfig(cfg.copy(simulatedKpa = it.toDouble()))
            }
        }
        MinimalSlider(tr("พักอย่างน้อย", "Min Cooldown"), "${cfg.minCooldownSeconds.toInt()} $secUnit", cfg.minCooldownSeconds.toFloat(), 3f..60f) {
            vm.updateCivetConfig(cfg.copy(minCooldownSeconds = it.toDouble()))
        }
    }

    // Advanced Civet Rules (All 16 Previously Hidden Engine Fields Exposed!)
    ExpandableCard(
        title = tr("กฎแรงดันขั้นสูง", "Advanced Pressure Rules"),
        subtitle = "${tr("พุ่งฉับพลัน", "Rise")} ${cfg.suddenRisePercent}% • ${tr("พัก", "Rest")} A:${cfg.restLevelAPercent}% B:${cfg.restLevelBPercent}% • ${tr("ช่วงสุดท้าย", "Final")} ${cfg.finalCountMin}–${cfg.finalCountMax}"
    ) {
        MinimalSlider(tr("ช่องว่างขั้นต่ำ (minGapKpa)", "Min Gap (kPa)"), "${"%.1f".format(cfg.minGapKpa)} kPa", cfg.minGapKpa.toFloat(), 0.1f..5.0f) {
            vm.updateCivetConfig(cfg.copy(minGapKpa = it.toDouble()))
        }
        MinimalSlider(tr("จับแรงดันพุ่งฉับพลัน (suddenRise)", "Sudden Rise (%)"), "${cfg.suddenRisePercent}%", cfg.suddenRisePercent.toFloat(), 0f..100f) {
            vm.updateCivetConfig(cfg.copy(suddenRisePercent = it.toInt()))
        }
        MinimalSlider(tr("ค้างเหนือเส้นแดง (redHold)", "Red Hold Time"), "${"%.1f".format(cfg.redHoldSeconds)} $secUnit", cfg.redHoldSeconds.toFloat(), 0f..10f) {
            vm.updateCivetConfig(cfg.copy(redHoldSeconds = it.toDouble()))
        }
        MinimalSlider(tr("ค้างใต้เส้นน้ำเงิน (recoveryHold)", "Blue Recovery Hold"), "${"%.1f".format(cfg.recoveryHoldSeconds)} $secUnit", cfg.recoveryHoldSeconds.toFloat(), 0f..15f) {
            vm.updateCivetConfig(cfg.copy(recoveryHoldSeconds = it.toDouble()))
        }
        MinimalSlider(tr("ลดเส้นแดงหลังพัก (redDrop)", "Red Drop After Rest"), "${"%.0f".format(cfg.redDropAfterCooldownPercent)}%", cfg.redDropAfterCooldownPercent.toFloat(), 0f..50f) {
            vm.updateCivetConfig(cfg.copy(redDropAfterCooldownPercent = it.toDouble()))
        }
        MinimalSlider(tr("เส้นน้ำเงินลดตาม (blueFollow)", "Blue Follow Drop"), "${"%.0f".format(cfg.blueFollowPercent)}%", cfg.blueFollowPercent.toFloat(), 0f..100f) {
            vm.updateCivetConfig(cfg.copy(blueFollowPercent = it.toDouble()))
        }
        MinimalSlider(tr("ชดเชยลมรั่วต่อชั่วโมง (leakPerHour)", "Leak Compensation (/hr)"), "${"%.2f".format(cfg.leakPerHourKpa)} kPa", cfg.leakPerHourKpa.toFloat(), 0f..5f) {
            vm.updateCivetConfig(cfg.copy(leakPerHourKpa = it.toDouble()))
        }
        HorizontalDivider()
        Text(tr("ระดับตอนพัก & ช่วงสุดท้าย (แยก A / B)", "Rest & Final Phase Levels (A / B)"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GoldText)
        MinimalSlider(tr("ระดับตอนพัก ช่อง A", "Rest Level CH A"), "${cfg.restLevelAPercent}%", cfg.restLevelAPercent.toFloat(), 0f..100f) {
            vm.updateCivetConfig(cfg.copy(restLevelAPercent = it.toInt()))
        }
        MinimalSlider(tr("ระดับตอนพัก ช่อง B", "Rest Level CH B"), "${cfg.restLevelBPercent}%", cfg.restLevelBPercent.toFloat(), 0f..100f) {
            vm.updateCivetConfig(cfg.copy(restLevelBPercent = it.toInt()))
        }
        MinimalSlider(tr("ระดับช่วงสุดท้าย ช่อง A", "Final Level CH A"), "${cfg.finalLevelAPercent}%", cfg.finalLevelAPercent.toFloat(), 0f..100f) {
            vm.updateCivetConfig(cfg.copy(finalLevelAPercent = it.toInt()))
        }
        MinimalSlider(tr("ระดับช่วงสุดท้าย ช่อง B", "Final Level CH B"), "${cfg.finalLevelBPercent}%", cfg.finalLevelBPercent.toFloat(), 0f..100f) {
            vm.updateCivetConfig(cfg.copy(finalLevelBPercent = it.toInt()))
        }
        MinimalSlider(tr("เข้าช่วงสุดท้ายหลังพัก (รอบต่ำสุด)", "Final After Cooldowns (Min)"), "${cfg.finalCountMin}", cfg.finalCountMin.toFloat(), 0f..20f) {
            val v = it.toInt()
            vm.updateCivetConfig(cfg.copy(finalCountMin = v, finalCountMax = cfg.finalCountMax.coerceAtLeast(v)))
        }
        MinimalSlider(tr("เข้าช่วงสุดท้ายหลังพัก (รอบสูงสุด)", "Final After Cooldowns (Max)"), "${cfg.finalCountMax}", cfg.finalCountMax.toFloat(), 0f..20f) {
            vm.updateCivetConfig(cfg.copy(finalCountMax = it.toInt().coerceAtLeast(cfg.finalCountMin)))
        }
        MinimalSlider(tr("เข้าช่วงสุดท้ายหลังเวลา (finalAfter)", "Final After Time"), "${cfg.finalAfterSeconds.roundToInt()} $secUnit", cfg.finalAfterSeconds.toFloat(), 0f..3600f) {
            vm.updateCivetConfig(cfg.copy(finalAfterSeconds = it.toDouble()))
        }
        MinimalSlider(tr("หยุดอัตโนมัติหลังเข้าช่วงสุดท้าย", "Stop After Final Phase"), "${cfg.stopAfterFinalSeconds.roundToInt()} $secUnit", cfg.stopAfterFinalSeconds.toFloat(), 0f..600f) {
            vm.updateCivetConfig(cfg.copy(stopAfterFinalSeconds = it.toDouble()))
        }
    }
}

@Composable
private fun LoveSpouseTab(vm: MainViewModel) {
    val cfg by vm.loveConfig.collectAsState()
    val allModels by vm.loveSpouse.allModels.collectAsState()
    val verified by vm.loveSpouse.verifiedModels.collectAsState()
    val lastCmd by vm.loveSpouse.lastCommand.collectAsState()
    val lastHex by vm.loveSpouse.lastPacketHex.collectAsState()
    val txStatus by vm.loveSpouse.transmitterStatus.collectAsState()
    val isBound = cfg.demoMode || cfg.modelCode in verified
    var newCodeInput by remember { mutableStateOf("") }

    MinimalCard {
        Text(tr("Love Spouse (BLE Advertiser ตรงจากมือถือ)", "Love Spouse (Direct BLE Advertiser)"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("$txStatus • $lastCmd", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("TX: $lastHex", fontSize = 10.5.sp, color = TealAccentBright)

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            allModels.forEach { code ->
                val isCustom = code !in LoveSpouseAdvertiser.DEFAULT_MODELS
                FilterChip(
                    selected = cfg.modelCode == code,
                    onClick = { vm.updateLoveConfig(cfg.copy(modelCode = code)) },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(code, fontSize = 12.sp)
                            if (isCustom) {
                                Text(
                                    "✕",
                                    fontSize = 11.sp,
                                    color = CrimsonStop,
                                    modifier = Modifier.clickable { vm.removeLoveCustomModel(code) }
                                )
                            }
                        }
                    }
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newCodeInput,
                onValueChange = { newCodeInput = it },
                placeholder = { Text(tr("ใส่รหัสรุ่นเพิ่ม เช่น YCHT009…", "Add model code e.g. YCHT009…"), fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    if (newCodeInput.isNotBlank()) {
                        vm.addLoveCustomModel(newCodeInput)
                        newCodeInput = ""
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) { Text(tr("+ เพิ่ม", "+ Add"), fontSize = 12.sp) }
        }

        MinimalSwitchRow(tr("โหมดทดลอง (Demo)", "Demo Mode"), checked = cfg.demoMode) { vm.updateLoveConfig(cfg.copy(demoMode = it)) }
        MinimalSwitchRow(tr("เริ่ม Love Spouse พร้อมปุ่มเล่น A/B", "Start with A/B Play"), checked = cfg.startWithAb) { vm.updateLoveConfig(cfg.copy(startWithAb = it)) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "solo" to tr("เดี่ยว", "Solo"),
                "parallel" to tr("พร้อมแยก", "Parallel"),
                "a" to tr("ตาม A", "Follow A"),
                "b" to tr("ตาม B", "Follow B"),
                "max" to tr("ตามแรงสุด", "Follow Max")
            ).forEach { (k, lbl) ->
                FilterChip(selected = cfg.syncSource == k, onClick = { vm.updateLoveConfig(cfg.copy(syncSource = k)) }, label = { Text(lbl, fontSize = 12.sp) })
            }
        }
        MinimalSlider(tr("รูปแบบมาตรฐาน (1–9)", "Pattern (1–9)"), "${tr("รูปแบบ", "Pattern")} ${cfg.standardPattern}", cfg.standardPattern.toFloat(), 1f..9f, steps = 7) {
            vm.updateLoveConfig(cfg.copy(standardPattern = it.toInt()))
        }
        MinimalSlider(tr("ความแรง Love Spouse", "Intensity"), "${cfg.strengthPercent}%", cfg.strengthPercent.toFloat(), 0f..100f) {
            vm.updateLoveConfig(cfg.copy(strengthPercent = it.toInt()))
        }

        // Custom 3-Zone Mapping (6 Unlocked Fields!)
        ExpandableCard(
            title = tr("แผนที่ความแรง 3 ช่วง (กำหนดเอง)", "Custom 3-Zone Mapping"),
            subtitle = if (cfg.customMapping) "${tr("ต่ำ", "Low")}:${cfg.lowPattern} (<${cfg.midThreshold}%) • ${tr("กลาง", "Mid")}:${cfg.midPattern} • ${tr("สูง", "High")}:${cfg.highPattern} (≥${cfg.highThreshold}%)" else tr("ปิดอยู่", "OFF")
        ) {
            MinimalSwitchRow(tr("เปิดแผนที่ความแรง 3 ช่วง", "Enable Custom Mapping"), checked = cfg.customMapping) {
                vm.updateLoveConfig(cfg.copy(customMapping = it))
            }
            if (cfg.customMapping) {
                MinimalSlider(tr("ขีดแบ่งช่วงกลาง (midThreshold)", "Mid Threshold"), "${cfg.midThreshold}%", cfg.midThreshold.toFloat(), 5f..90f) {
                    val v = it.toInt()
                    vm.updateLoveConfig(cfg.copy(midThreshold = v, highThreshold = cfg.highThreshold.coerceAtLeast(v + 1)))
                }
                MinimalSlider(tr("ขีดแบ่งช่วงสูง (highThreshold)", "High Threshold"), "${cfg.highThreshold}%", cfg.highThreshold.toFloat(), 10f..99f) {
                    vm.updateLoveConfig(cfg.copy(highThreshold = it.toInt().coerceAtLeast(cfg.midThreshold + 1)))
                }
                MinimalSlider(tr("รูปแบบช่วงต่ำ (1–9)", "Low Zone Pattern"), "${tr("รูปแบบ", "Pattern")} ${cfg.lowPattern}", cfg.lowPattern.toFloat(), 1f..9f, steps = 7) {
                    vm.updateLoveConfig(cfg.copy(lowPattern = it.toInt()))
                }
                MinimalSlider(tr("รูปแบบช่วงกลาง (1–9)", "Mid Zone Pattern"), "${tr("รูปแบบ", "Pattern")} ${cfg.midPattern}", cfg.midPattern.toFloat(), 1f..9f, steps = 7) {
                    vm.updateLoveConfig(cfg.copy(midPattern = it.toInt()))
                }
                MinimalSlider(tr("รูปแบบช่วงสูง (1–9)", "High Zone Pattern"), "${tr("รูปแบบ", "Pattern")} ${cfg.highPattern}", cfg.highPattern.toFloat(), 1f..9f, steps = 7) {
                    vm.updateLoveConfig(cfg.copy(highPattern = it.toInt()))
                }
            }
        }

        // Protocol Prefix & Company ID Selector (Classic / Alt 42 7D / Custom Hex for newer models)
        val prefixSummary = when (cfg.prefixMode) {
            "alt_7d" -> tr("รุ่นใหม่ (42 7D)", "Alt (42 7D)")
            "custom" -> tr("กำหนดเอง", "Custom Hex")
            else -> tr("มาตรฐาน (42 7C)", "Classic (42 7C)")
        }
        val prefixValid = cfg.prefixMode != "custom" || LoveSpouseAdvertiser.parseHexBytesOrNull(cfg.customPrefixHex) != null
        val cidValid = LoveSpouseAdvertiser.parseCompanyIdOrNull(cfg.companyIdHex) != null

        ExpandableCard(
            title = tr("โปรโตคอล & Prefix (สำหรับรุ่นใหม่)", "Protocol & Prefix (Newer Models)"),
            subtitle = "$prefixSummary • ID 0x${cfg.companyIdHex.uppercase()}"
        ) {
            Text(
                tr(
                    "ใช้ Legacy BLE Connectable+Scannable (อัปเดตข้อมูลสดไม่ชนกัน รองรับ Android 8–15)",
                    "Legacy BLE Connectable+Scannable with collision-free live updates (Android 8–15)"
                ),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "classic" to tr("มาตรฐาน (42 7C)", "Classic (42 7C)"),
                    "alt_7d" to tr("รุ่นใหม่ (42 7D)", "Alt (42 7D)"),
                    "custom" to tr("กำหนดเอง (Hex)", "Custom (Hex)")
                ).forEach { (modeKey, lbl) ->
                    FilterChip(
                        selected = cfg.prefixMode == modeKey,
                        onClick = { vm.updateLoveConfig(cfg.copy(prefixMode = modeKey)) },
                        label = { Text(lbl, fontSize = 11.5.sp) }
                    )
                }
            }
            if (cfg.prefixMode == "custom") {
                OutlinedTextField(
                    value = cfg.customPrefixHex,
                    onValueChange = { vm.updateLoveConfig(cfg.copy(customPrefixHex = it.uppercase())) },
                    label = { Text(tr("Prefix Hex (เช่น 6D B6 43 CE 97 FE 42 7C)", "Prefix Hex (e.g. 6D B6 43 CE 97 FE 42 7C)"), fontSize = 11.sp) },
                    isError = !prefixValid,
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!prefixValid) {
                    Text(
                        tr("รูปแบบ Hex ไม่ถูกต้อง (ใส่เลขคู่ 2–40 ตัวอักษร เช่น 6D B6 43 CE 97 FE 42 7C)", "Invalid Hex (even count, 2–40 hex chars)"),
                        fontSize = 10.5.sp,
                        color = CrimsonStop
                    )
                }
            }
            OutlinedTextField(
                value = cfg.companyIdHex,
                onValueChange = { vm.updateLoveConfig(cfg.copy(companyIdHex = it.uppercase().take(6))) },
                label = { Text(tr("Company ID (Hex 16-bit ค่าเดิม FFF0)", "Company ID (16-bit Hex, default FFF0)"), fontSize = 11.sp) },
                isError = !cidValid,
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "${tr("แพ็กเก็ตทดสอบ", "Test Payload")}: ${LoveSpouseAdvertiser.formatHexPreview(1, cfg)}",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.testLoveSpouse1Sec() }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                Text(tr("ทดสอบ 1 วิ", "Test 1s"), fontSize = 12.5.sp)
            }
            Button(
                onClick = { vm.loveSpouse.markVerified(cfg.modelCode) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White)
            ) { Text(if (isBound) tr("ผูกแล้ว ✓", "Bound ✓") else tr("ยืนยันผูก", "Bind"), fontSize = 12.5.sp) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.startLoveSolo() }, enabled = isBound, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                Text(tr("เริ่มเดี่ยว", "Start Solo"), fontSize = 12.5.sp)
            }
            Button(
                onClick = { vm.stopLoveSpouse() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonStop, contentColor = Color.White)
            ) { Text(tr("หยุด Love Spouse", "Stop"), fontSize = 12.5.sp) }
        }
    }
}

@Composable
private fun OpossumTab(vm: MainViewModel, onRequestPermissions: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val connected by vm.opossum.connected.collectAsState()
    val lastSaved by vm.opossum.lastSavedDevice.collectAsState()
    val scanned by vm.opossum.scanned.collectAsState()
    val isScanning by vm.opossum.isScanning.collectAsState()
    val warning by vm.opossum.scanWarning.collectAsState()
    val buttons by vm.opossum.pressedButtons.collectAsState()
    val cfg by vm.opossumConfig.collectAsState()

    if (!connected) {
        LastMacQuickCard("Opossum V1", lastSaved) { vm.opossum.connectLastSaved() }
    }

    MinimalCard {
        Text("Opossum V1", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "${if (connected) tr("เชื่อมต่อแล้ว", "Connected") else tr("ยังไม่เชื่อม", "Disconnected")} • ${tr("ปุ่ม", "Buttons")}: ${buttons.joinToString(", ").ifEmpty { "—" }}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        BleWarningBanner(warning, ui.darkMode, onRequestPermissions)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (isScanning) vm.opossum.stopScan() else vm.opossum.startScan(ui.showAllBle) }, shape = RoundedCornerShape(10.dp)) {
                Text(if (isScanning) tr("หยุดค้นหา", "Stop") else tr("ค้นหา Opossum", "Scan Opossum"), fontSize = 12.5.sp)
            }
            if (connected) OutlinedButton(onClick = { vm.opossum.disconnect() }) { Text(tr("ตัดเชื่อม", "Disconnect"), fontSize = 12.sp, color = CrimsonStop) }
        }
        MinimalSwitchRow(tr("ให้ปุ่ม HOME หยุดทุกอุปกรณ์ทันที", "HOME Button Emergency Stop"), checked = cfg.homeStopsAll) {
            vm.updateOpossumConfig(cfg.copy(homeStopsAll = it))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("manual" to tr("ปรับเอง", "Manual"), "coyote" to tr("ตาม COYOTE A/B", "Follow A/B"), "civet" to tr("ตาม Civet", "Follow Civet")).forEach { (k, lbl) ->
                FilterChip(selected = cfg.source == k, onClick = { vm.updateOpossumConfig(cfg.copy(source = k)) }, label = { Text(lbl, fontSize = 12.sp) })
            }
        }
        MinimalSlider(tr("เพดาน Opossum A", "Opossum Limit A"), "${cfg.levelA}", cfg.levelA.toFloat(), 0f..200f) {
            vm.updateOpossumConfig(cfg.copy(levelA = it.toInt()))
        }
        MinimalSlider(tr("เพดาน Opossum B", "Opossum Limit B"), "${cfg.levelB}", cfg.levelB.toFloat(), 0f..200f) {
            vm.updateOpossumConfig(cfg.copy(levelB = it.toInt()))
        }
        // Unlocked pulseScaleA & pulseScaleB!
        MinimalSlider(tr("สเกลพัลส์ Opossum ช่อง A", "Opossum Pulse Scale A"), "${cfg.pulseScaleA}%", cfg.pulseScaleA.toFloat(), 0f..200f) {
            vm.updateOpossumConfig(cfg.copy(pulseScaleA = it.toInt()))
        }
        MinimalSlider(tr("สเกลพัลส์ Opossum ช่อง B", "Opossum Pulse Scale B"), "${cfg.pulseScaleB}%", cfg.pulseScaleB.toFloat(), 0f..200f) {
            vm.updateOpossumConfig(cfg.copy(pulseScaleB = it.toInt()))
        }
    }

    ScannedListCard(tr("Opossum ที่พบ", "Opossum Found"), scanned, isScanning) { addr, name -> vm.opossum.connect(addr, name) }
}

@Composable
private fun PawPrintTab(vm: MainViewModel, onRequestPermissions: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val connected by vm.pawPrint.connected.collectAsState()
    val lastSaved by vm.pawPrint.lastSavedDevice.collectAsState()
    val scanned by vm.pawPrint.scanned.collectAsState()
    val isScanning by vm.pawPrint.isScanning.collectAsState()
    val warning by vm.pawPrint.scanWarning.collectAsState()
    val battery by vm.pawPrint.battery.collectAsState()
    val reading by vm.pawPrint.liveReading.collectAsState()
    val rule by vm.pawRule.collectAsState()

    if (!connected) {
        LastMacQuickCard("PawPrint V1.1", lastSaved) { vm.pawPrint.connectLastSaved() }
    }

    MinimalCard {
        Text("PawPrint V1.1", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "${if (connected) tr("เชื่อมต่อแล้ว", "Connected") else tr("ยังไม่เชื่อม", "Disconnected")} • ${tr("แบต", "Bat")}: ${battery?.let { "$it%" } ?: "—"}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("D0: $reading", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BleWarningBanner(warning, ui.darkMode, onRequestPermissions)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (isScanning) vm.pawPrint.stopScan() else vm.pawPrint.startScan(ui.showAllBle) }, shape = RoundedCornerShape(10.dp)) {
                Text(if (isScanning) tr("หยุดค้นหา", "Stop") else tr("ค้นหา PawPrint", "Scan PawPrint"), fontSize = 12.5.sp)
            }
            if (connected) {
                Button(onClick = { vm.pawPrint.sendModeLiveD0() }, shape = RoundedCornerShape(10.dp)) { Text(tr("อ่าน D0", "Live D0"), fontSize = 12.sp) }
                OutlinedButton(onClick = { vm.pawPrint.sendModeOff() }) { Text(tr("ปิด", "Off"), fontSize = 12.sp) }
            }
        }
        HorizontalDivider()
        MinimalSwitchRow(tr("เปิดกติกา PawPrint (Fail-safe)", "Arm PawPrint Rule (Fail-safe)"), checked = rule.armed) { vm.updatePawRule(rule.copy(armed = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = rule.pauseCoyoteA, onClick = { vm.updatePawRule(rule.copy(pauseCoyoteA = !rule.pauseCoyoteA)) }, label = { Text(tr("พัก A", "Pause A"), fontSize = 12.sp) })
            FilterChip(selected = rule.pauseCoyoteB, onClick = { vm.updatePawRule(rule.copy(pauseCoyoteB = !rule.pauseCoyoteB)) }, label = { Text(tr("พัก B", "Pause B"), fontSize = 12.sp) })
            FilterChip(selected = rule.stopAll, onClick = { vm.updatePawRule(rule.copy(stopAll = !rule.stopAll)) }, label = { Text(tr("หยุดทั้งหมด", "Stop All"), fontSize = 12.sp) })
        }

        // Unlocked PawPrint eventId & Civet Condition + Threshold!
        Text(tr("เหตุการณ์ PawPrint", "PawPrint Event"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to tr("ทั้งหมด", "Any"), 1 to tr("ปุ่มกด (#1)", "Button (#1)"), 2 to tr("ขยับ (#2)", "Motion (#2)")).forEach { (id, lbl) ->
                FilterChip(selected = rule.eventId == id, onClick = { vm.updatePawRule(rule.copy(eventId = id)) }, label = { Text(lbl, fontSize = 11.5.sp) })
            }
        }
        Text(tr("เงื่อนไขร่วม Civet", "Civet Condition"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to tr("ไม่สน Civet", "Ignore Civet"), 1 to tr("≤ แรงดัน", "≤ Pressure"), 2 to tr("≥ แรงดัน", "≥ Pressure")).forEach { (cond, lbl) ->
                FilterChip(selected = rule.civetCondition == cond, onClick = { vm.updatePawRule(rule.copy(civetCondition = cond)) }, label = { Text(lbl, fontSize = 11.5.sp) })
            }
        }
        if (rule.civetCondition != 0) {
            MinimalSlider(tr("ขีดแรงดันร่วม Civet", "Civet Threshold"), "${"%.1f".format(rule.civetThresholdKpa)} kPa", rule.civetThresholdKpa.toFloat(), 1f..45f) {
                vm.updatePawRule(rule.copy(civetThresholdKpa = it.toDouble()))
            }
        }
    }

    ScannedListCard(tr("PawPrint ที่พบ", "PawPrint Found"), scanned, isScanning) { addr, name -> vm.pawPrint.connect(addr, name) }
}

@Composable
private fun OfflineRulesTab(vm: MainViewModel) {
    val rules by vm.offlineRules.collectAsState()
    var eventIdx by remember { mutableIntStateOf(0) }
    var actionIdx by remember { mutableIntStateOf(0) }
    var ruleName by remember { mutableStateOf("กฎอัตโนมัติใหม่") }

    ExpandableCard(tr("เพิ่มกฎเชื่อมโยงออฟไลน์", "Add Offline Automation Rule")) {
        OutlinedTextField(value = ruleName, onValueChange = { ruleName = it }, label = { Text(tr("ชื่อกฎ", "Rule Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { eventIdx = (eventIdx + 1) % OfflineRule.EVENTS.size }, modifier = Modifier.weight(1f)) {
                Text(OfflineRule.EVENTS[eventIdx], fontSize = 11.5.sp)
            }
            OutlinedButton(onClick = { actionIdx = (actionIdx + 1) % OfflineRule.ACTIONS.size }, modifier = Modifier.weight(1f)) {
                Text(OfflineRule.ACTIONS[actionIdx], fontSize = 11.5.sp)
            }
        }
        Button(
            onClick = {
                vm.addOfflineRule(
                    OfflineRule(
                        name = ruleName,
                        event = OfflineRule.EVENTS[eventIdx],
                        action = OfflineRule.ACTIONS[actionIdx],
                        channel = "A+B"
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) { Text(tr("+ เพิ่มกฎ", "+ Add Rule")) }
    }

    rules.forEach { rule ->
        MinimalCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rule.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("${rule.event} → ${rule.action} (${rule.channel})", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.simulateOfflineRule(rule) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(tr("จำลอง", "Test"), fontSize = 12.sp) }
                    Switch(checked = rule.enabled, onCheckedChange = { vm.toggleOfflineRule(rule.id) })
                    TextButton(onClick = { vm.removeOfflineRule(rule.id) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(tr("ลบ", "Del"), fontSize = 12.sp, color = CrimsonStop) }
                }
            }
        }
    }
}
