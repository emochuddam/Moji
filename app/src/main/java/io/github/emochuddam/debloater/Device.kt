package io.github.emochuddam.debloater

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@Composable
internal fun Device(model: DebloaterModel, appearance: () -> Unit) {
    val context = LocalContext.current
    val display = LocalView.current.display
    val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    val storage = StatFs(Environment.getDataDirectory().path)
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val fraction = if (scale > 0 && level in 0..scale) level.toFloat() / scale else null
    val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }
    val battery = when (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
        BatteryManager.BATTERY_STATUS_FULL -> "Full"
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
        else -> "Battery status unavailable"
    }
    fun bytes(value: Long) = Formatter.formatFileSize(context, value)
    val technical = listOf(
        "Manufacturer" to Build.MANUFACTURER, "Model" to Build.MODEL, "Device" to Build.DEVICE,
        "Build" to Build.DISPLAY, "Security patch" to Build.VERSION.SECURITY_PATCH,
        "Kernel" to (System.getProperty("os.version") ?: "Unavailable"), "Architecture" to Build.SUPPORTED_ABIS.joinToString(),
        "SDK" to Build.VERSION.SDK_INT.toString(), "Active Android user" to (model.user?.toString() ?: "Disconnected"),
        "Last scan" to (model.lastScan?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "No scan this session")
    )
    var expanded by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Title("My device", "Hardware & system overview") }
                TextButton(onClick = appearance) { Text("Appearance") }
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Canvas(Modifier.size(60.dp, 82.dp)) {
                            drawRoundRect(Color(0xFF332445), Offset(size.width * .15f, 0f), Size(size.width * .7f, size.height), CornerRadius(12f))
                            drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF0DBFF), Color(0xFF9675DD))),
                                Offset(size.width * .19f, size.height * .032f), Size(size.width * .62f, size.height * .94f), CornerRadius(9f))
                            drawCircle(Color(0xFF332445), 3f, Offset(size.width / 2, size.height * .09f))
                        }
                        Column {
                            Caption(Build.MANUFACTURER)
                            Text(Build.MODEL, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Caption(if (model.user != null) "${model.connectionMethod} connected" else "Disconnected")
                        }
                    }
                    HorizontalDivider()
                    Row {
                        Column(Modifier.weight(1f)) { Caption("Android"); Text(Build.VERSION.RELEASE, fontWeight = FontWeight.Bold) }
                        Column(Modifier.weight(1f)) { Caption("Build"); Text(Build.DISPLAY, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        item {
            Text("Hardware", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(Modifier.weight(1f), "Processor", if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else Build.HARDWARE)
                Metric(Modifier.weight(1f), "Memory", "${bytes(memory.availMem)} available\n${bytes(memory.totalMem)} total")
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(Modifier.weight(1f), "Display", display?.let {
                    "${it.mode.physicalWidth} × ${it.mode.physicalHeight}\n${it.refreshRate.toInt()} Hz · ${it.supportedModes.maxOf { mode -> mode.refreshRate }.toInt()} Hz max"
                } ?: "Unavailable")
                Metric(Modifier.weight(1f), "Data storage", bytes(storage.totalBytes))
            }
        }
        item {
            Panel {
                Text("Battery", style = MaterialTheme.typography.titleMedium)
                Text(fraction?.let { "${(it * 100).toInt()}%" } ?: "Unavailable", style = MaterialTheme.typography.headlineSmall)
                Caption(listOfNotNull(battery, temp?.let { "${it / 10f} °C" }).joinToString(" · "))
                fraction?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
            }
        }
        item {
            Panel {
                val used = (storage.totalBytes - storage.availableBytes).coerceAtLeast(0)
                Text("Storage overview", style = MaterialTheme.typography.titleMedium)
                Text("${bytes(used)} used of ${bytes(storage.totalBytes)}")
                if (storage.totalBytes > 0) LinearProgressIndicator(progress = { (used.toDouble() / storage.totalBytes).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Caption("${bytes(storage.availableBytes)} available on the Android data volume")
            }
        }
        item {
            Panel {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Technical information  −" else "Technical information  +") }
                Caption("Build, kernel, architecture & security")
                if (expanded) {
                    technical.forEach { (label, value) -> Caption("$label · $value") }
                    TextButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("Device information", technical.joinToString("\n") { "${it.first}: ${it.second}" }))
                    }) { Text("Copy device information") }
                }
            }
        }
    }
}

@Composable
private fun Metric(modifier: Modifier, title: String, value: String) {
    Box(modifier) { Panel { Caption(title); Text(value, fontWeight = FontWeight.SemiBold) } }
}
