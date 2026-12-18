@file:OptIn(ExperimentalMaterial3Api::class)

package com.dglab.android

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.dglab.android.service.FloatingControllerService
import com.dglab.android.ui.*
import com.dglab.android.ui.theme.*

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val denied = results.filterValues { !it }.keys
        if (denied.isEmpty()) vm.appendLog("อนุญาตสิทธิ์ Bluetooth & Location ครบถ้วน")
        else vm.appendLog("สิทธิ์ที่ยังไม่ได้รับ: ${denied.joinToString(", ")}")
    }

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchMediaProjectionPrompt()
        else vm.appendLog("ต้องอนุญาตสิทธิ์เสียง (RECORD_AUDIO) เพื่อเปิดระบบซิงก์เสียงจากมือถือ")
    }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == Activity.RESULT_OK && data != null) {
            vm.startPhoneAudioWithProjection(res.resultCode, data)
        } else {
            vm.appendLog("ยกเลิกการขอสิทธิ์ซิงก์เสียงจากมือถือ")
        }
    }

    private val overlaySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (FloatingControllerService.canDraw(this)) {
            FloatingControllerService.start(this)
            vm.appendLog("เปิดหน้าต่างลอย (Floating Mini Controller) แล้ว")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestAppPermissions()
        setContent {
            val ui by vm.ui.collectAsState()
            CompositionLocalProvider(LocalIsEnglish provides ui.isEnglish) {
                DglabTheme(darkTheme = ui.darkMode) {
                    DglabMinimalApp(
                        vm = vm,
                        onRequestPermissions = ::requestAppPermissions,
                        onStartPhoneAudioSync = ::requestPhoneAudioSync,
                        onToggleFloating = ::toggleFloatingController
                    )
                }
            }
        }
    }

    private fun requestAppPermissions() {
        val perms = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
            perms.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun requestPhoneAudioSync() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            vm.appendLog("ซิงก์เสียงจากมือถือรองรับ Android 10 ขึ้นไป")
            return
        }
        val hasAudio = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasAudio) {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            launchMediaProjectionPrompt()
        }
    }

    private fun launchMediaProjectionPrompt() {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager ?: return
        runCatching { projectionLauncher.launch(mgr.createScreenCaptureIntent()) }
            .onFailure { err -> vm.appendLog("เปิดหน้าต่างขอสิทธิ์ซิงก์เสียงไม่ได้: ${err.message}") }
    }

    private fun toggleFloatingController() {
        if (vm.floatingRunning.value) {
            FloatingControllerService.stop(this)
            vm.appendLog("ปิดหน้าต่างลอยแล้ว")
            return
        }
        if (FloatingControllerService.canDraw(this)) {
            FloatingControllerService.start(this)
            vm.appendLog("เปิดหน้าต่างลอย (Floating Mini Controller) แล้ว")
        } else {
            vm.appendLog("กรุณาอนุญาตสิทธิ์ 'แสดงทับแอปอื่น' เพื่อใช้งานหน้าต่างลอย")
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            runCatching { overlaySettingsLauncher.launch(intent) }
        }
    }
}

@Composable
fun DglabMinimalApp(
    vm: MainViewModel,
    onRequestPermissions: () -> Unit,
    onStartPhoneAudioSync: () -> Unit,
    onToggleFloating: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val ui by vm.ui.collectAsState()
    val connMode by vm.coyote.connectionMode.collectAsState()
    val status by vm.coyote.statusText.collectAsState()
    val battery by vm.coyote.battery.collectAsState()
    val civetKpa by vm.civet.pressureKpa.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(ui.toastMessage) {
        val msg = ui.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        vm.clearToast()
    }

    val navItems = listOf(
        tr("เล่น", "Play") to Icons.Rounded.PlayArrow,
        tr("อุปกรณ์", "Devices") to Icons.Rounded.Bluetooth,
        "A/B" to Icons.Rounded.Tune,
        tr("คลื่น", "Waves") to Icons.Rounded.GraphicEq,
        tr("บันทึก", "Logs") to Icons.Rounded.Terminal
    )

    val dotColor = when (connMode) {
        "BLE" -> Color(0xFF22C55E)
        "DEMO" -> Color(0xFF2DD4BF)
        else -> Color(0xFF94A3B8)
    }

    val displayStatus = if (ui.isEnglish) {
        when (connMode) {
            "BLE" -> "BLE Ready"
            "DEMO" -> "Demo Mode"
            else -> "Disconnected"
        }
    } else status

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TopBarDarkBg,
                    titleContentColor = Color.White
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "DG-LAB TH",
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                                Text("DG-LAB TH", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            val batLbl = tr("แบต", "Bat")
                            val batTxt = battery?.let { "$it%" } ?: "—"
                            val civTxt = civetKpa?.let { " • ${"%.1f".format(it)}kPa" } ?: ""
                            Text("$displayStatus • $batLbl $batTxt$civTxt", fontSize = 10.sp, color = Color(0xFF94A3B8), maxLines = 1)
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { vm.toggleDarkMode() },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (ui.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = tr("สลับโหมดสีมืด/สว่าง", "Toggle Dark/Light"),
                            tint = if (ui.darkMode) Color(0xFFFDE047) else Color(0xFFCBD5E1),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    LanguageFlagButton(
                        isEnglish = ui.isEnglish,
                        onClick = { vm.toggleLanguage() },
                        modifier = Modifier.padding(end = 5.dp)
                    )
                    Button(
                        onClick = { vm.stopAll(if (ui.isEnglish) "Emergency Stop" else "หยุดฉุกเฉิน") },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonStop, contentColor = Color.White),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            tr("■ หยุดฉุกเฉิน", "■ E-STOP"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                navItems.forEachIndexed { idx, (label, icon) ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> PlayScreen(
                    vm = vm,
                    onStartPhoneAudioSync = onStartPhoneAudioSync,
                    onToggleFloating = onToggleFloating
                )
                1 -> DevicesScreen(vm, onRequestPermissions)
                2 -> AbSettingsScreen(vm)
                3 -> WavesScreen(vm)
                4 -> LogsScreen(vm)
            }
        }
    }
}
