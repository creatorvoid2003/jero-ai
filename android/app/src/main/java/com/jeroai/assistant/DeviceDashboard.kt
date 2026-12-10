package com.jeroai.assistant

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class DeviceSnapshot(
    val model: String,
    val availableRamMb: Long,
    val totalRamMb: Long,
    val freeStorageMb: Long,
    val totalStorageMb: Long,
    val batteryPercent: Int,
    val charging: Boolean
)

private fun readDeviceSnapshot(context: Context): DeviceSnapshot {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memory)
    val storage = StatFs(context.filesDir.absolutePath)
    val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val battery = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(-1, 100)
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    return DeviceSnapshot(
        model = "${Build.MANUFACTURER} ${Build.MODEL}",
        availableRamMb = memory.availMem / (1024 * 1024),
        totalRamMb = memory.totalMem / (1024 * 1024),
        freeStorageMb = storage.availableBytes / (1024 * 1024),
        totalStorageMb = storage.totalBytes / (1024 * 1024),
        batteryPercent = battery,
        charging = charging
    )
}

@Composable
fun DeviceDashboard(context: Context) {
    var snapshot by remember(context) { mutableStateOf(readDeviceSnapshot(context)) }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("DEVICE RESOURCE DASHBOARD", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(snapshot.model, color = Color.White, fontWeight = FontWeight.SemiBold)
            ResourceRow("Available RAM", "${snapshot.availableRamMb} MB")
            ResourceRow("Total physical RAM", "${snapshot.totalRamMb} MB")
            ResourceRow("Free device storage", "${snapshot.freeStorageMb} MB")
            ResourceRow("Total device storage", "${snapshot.totalStorageMb} MB")
            ResourceRow("Battery", if (snapshot.batteryPercent >= 0) "${snapshot.batteryPercent}%" else "Unavailable")
            ResourceRow("Power", if (snapshot.charging) "Charging" else "Not charging")
            Button(onClick = { snapshot = readDeviceSnapshot(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("REFRESH DEVICE STATUS")
            }
            Text("These are Android system-reported snapshots. Refresh manually; JERO does not run continuous monitoring or collect device identifiers.", color = Color(0xFF9BAFC4), fontSize = 10.sp)
        }
    }
}

@Composable
private fun ResourceRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF9BAFC4), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
