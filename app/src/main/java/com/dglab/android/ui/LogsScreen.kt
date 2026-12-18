package com.dglab.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dglab.android.MainViewModel
import com.dglab.android.R
import com.dglab.android.ui.theme.GoldBorder
import com.dglab.android.ui.theme.GoldText
import com.dglab.android.ui.theme.LocalIsEnglish
import com.dglab.android.ui.theme.tr

@Composable
fun LogsScreen(vm: MainViewModel) {
    var showBle by remember { mutableStateOf(false) }
    val logs by vm.logs.collectAsState()
    val bleLogs by vm.bleLogs.collectAsState()
    val isEn = LocalIsEnglish.current
    val itemsList = if (showBle) bleLogs else logs

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("แพ็กเก็ต BLE (TX/RX)", "BLE Packets (TX/RX)"), fontSize = 13.sp)
                Spacer(Modifier.width(8.dp))
                Switch(checked = showBle, onCheckedChange = { showBle = it })
            }
            OutlinedButton(onClick = { vm.clearLogs() }, shape = RoundedCornerShape(10.dp)) {
                Text(tr("ล้าง", "Clear"), fontSize = 12.sp)
            }
        }
        MinimalCard(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(itemsList.reversed()) { line ->
                    val displayLine = if (isEn && line == "โปรแกรมพร้อมใช้งาน") "Program ready" else line
                    Text(displayLine, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
        }

        // Independent Community Info Footer Banner (No external link)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0A0D14),
            border = BorderStroke(1.dp, GoldBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "DG-LAB TH",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                )
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("DG-LAB TH (ชุมชน)", "DG-LAB TH (Community)"), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = GoldText)
                        Text("v1.0", fontSize = 10.sp, color = Color(0xFF94A3B8))
                    }
                    Text(
                        tr(
                            "แอปอิสระโดยชุมชนสำหรับแจกฟรี ไม่เกี่ยวข้องอย่างเป็นทางการกับผู้ผลิต",
                            "Unofficial free community app — Not affiliated with the manufacturer."
                        ),
                        fontSize = 10.8.sp,
                        lineHeight = 14.5.sp,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }
    }
}
