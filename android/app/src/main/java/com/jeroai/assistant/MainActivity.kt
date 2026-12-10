package com.jeroai.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Background = Color(0xFF08111E)
private val Panel = Color(0xFF122033)
private val Accent = Color(0xFF48D7C1)
private val Muted = Color(0xFF9BAFC4)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Background, surface = Panel, onBackground = Color.White, onSurface = Color.White)) {
                TradingDesk(this)
            }
        }
    }
}

@Composable
private fun TradingDesk(context: Context) {
    var page by remember { mutableStateOf("Overview") }
    Surface(Modifier.fillMaxSize(), color = Background) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            item {
                Spacer(Modifier.height(26.dp))
                Text("JERO AI", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Trading Desk", fontSize = 29.sp, fontWeight = FontWeight.Bold)
                Text("Study the market. Test your plan. You control every decision.", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                OverlayControl(context)
                ScreenCaptureControl(context)
                ScreenCapturePreview(context)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Overview", "Risk Lab", "Journal", "Coach", "Paper Lab", "Backtest", "Online AI", "Market Data", "Device", "Chart Notes", "Knowledge", "Backup", "Indicators").forEach { tab ->
                        FilterChip(selected = page == tab, onClick = { page = tab }, label = { Text(tab) })
                    }
                }
            }
            when (page) {
                "Risk Lab" -> item { RiskLab() }
                "Journal" -> item { Journal(context) }
                "Coach" -> item { OfflineLearningCoach() }
                "Paper Lab" -> item { PaperTradingLab(context) }
                "Backtest" -> item { BacktestLab(context) }
                "Online AI" -> item { OnlineAiLab(context) }
                "Market Data" -> item { MarketDataLab(context) }
                "Device" -> item { DeviceDashboard(context) }
                "Chart Notes" -> item { ChartNotesLab(context) }
                "Knowledge" -> item { KnowledgeBaseLab(context) }
                "Backup" -> item { DataManagementLab(context) }
                "Indicators" -> item { IndicatorLab(context) }
                else -> {
                    item { OverviewCard() }
                    item { WatchlistCard() }
                    item { FeatureList() }
                }
            }
            item {
                Spacer(Modifier.height(10.dp))
                Text("SIMULATION & EDUCATION • NO BROKER CONNECTION • NO ORDER EXECUTION", color = Muted, fontSize = 9.sp, modifier = Modifier.padding(bottom = 25.dp))
            }
        }
    }
}

@Composable
private fun PanelCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title.uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun OverviewCard() {
    PanelCard("Workspace status") {
        Text("Your analysis workspace is ready.", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("Market data is not connected yet. For now, use manual chart observations and the risk calculator.", color = Muted, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("Learning", color = Muted, fontSize = 10.sp); Text("Available", color = Accent, fontSize = 10.sp) }
            Column { Text("Paper lab", color = Muted, fontSize = 10.sp); Text("Available", color = Accent, fontSize = 10.sp) }
            Column { Text("Execution", color = Muted, fontSize = 10.sp); Text("Manual only", color = Accent, fontSize = 10.sp) }
        }
    }
}

@Composable
private fun WatchlistCard() {
    PanelCard("Starter watchlist") {
        Text("Prices are not fabricated. Live data will appear only after a verified provider is connected.", color = Muted, fontSize = 12.sp)
        listOf("EUR/USD", "GBP/USD", "USD/JPY", "XAU/USD", "BTC/USD").forEach { symbol ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(symbol, fontWeight = FontWeight.SemiBold)
                Text("Awaiting data", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun FeatureList() {
    PanelCard("Trading toolkit") {
        listOf("Offline market concepts and learning coach", "Educational risk/reward calculator", "Local simulated trade journal", "Long/short paper-trade examples", "CSV moving-average historical simulation", "User-approved private screen capture").forEach { name ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, fontSize = 12.sp)
                Text("Available", color = Accent, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun RiskLab() {
    var balance by remember { mutableStateOf("1000") }
    var risk by remember { mutableStateOf("1") }
    var entry by remember { mutableStateOf("1.1000") }
    var stop by remember { mutableStateOf("1.0950") }
    var target by remember { mutableStateOf("1.1100") }
    var direction by remember { mutableStateOf("Long") }
    val b = balance.toDoubleOrNull()
    val r = risk.toDoubleOrNull()
    val e = entry.toDoubleOrNull()
    val s = stop.toDoubleOrNull()
    val t = target.toDoubleOrNull()
    val valid = b != null && r != null && e != null && s != null && t != null &&
        b.isFinite() && r.isFinite() && e.isFinite() && s.isFinite() && t.isFinite() &&
        b > 0 && r > 0 && r <= 100 && e > 0 && s > 0 && t > 0 &&
        if (direction == "Long") (s < e && t > e) else (s > e && t < e)
    val riskCash = if (valid) b!! * r!! / 100.0 else null
    val stopDistance = if (valid) kotlin.math.abs(e!! - s!!) else null
    val rr = if (valid) kotlin.math.abs(t!! - e!!) / kotlin.math.abs(e!! - s!!) else null
    val theoreticalUnits = if (riskCash != null && stopDistance != null && stopDistance > 0) riskCash / stopDistance else null
    val illustrativeReward = if (riskCash != null && rr != null) riskCash * rr else null
    val resultValid = valid && riskCash?.isFinite() == true && stopDistance?.isFinite() == true &&
        rr?.isFinite() == true && theoreticalUnits?.isFinite() == true && illustrativeReward?.isFinite() == true
    PanelCard("Position risk calculator") {
        Text("Practice calculations only. This does not recommend a trade or submit orders.", color = Muted, fontSize = 12.sp)
        NumberField("Account balance (simulation)", balance) { balance = it }
        NumberField("Risk percentage", risk) { risk = it }
        NumberField("Entry price", entry) { entry = it }
        NumberField("Stop level", stop) { stop = it }
        NumberField("Target level", target) { target = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Long", "Short").forEach { side ->
                FilterChip(selected = direction == side, onClick = { direction = side }, label = { Text(side) })
            }
        }
        Divider(color = Muted.copy(alpha = 0.3f))
        if (resultValid && riskCash != null && rr != null && stopDistance != null && theoreticalUnits != null && illustrativeReward != null) {
            Text("Planned risk amount: " + String.format(Locale.US, "%.2f", riskCash), color = Accent, fontWeight = FontWeight.Bold)
            Text("Reward-to-risk ratio: 1 : " + String.format(Locale.US, "%.2f", rr), fontWeight = FontWeight.SemiBold)
            Text("Illustrative reward amount: " + String.format(Locale.US, "%.2f", illustrativeReward), color = Accent, fontSize = 12.sp)
            Text("Theoretical units: " + String.format(Locale.US, "%.2f", theoreticalUnits), color = Color.White, fontSize = 12.sp)
            Text("Stop distance: " + String.format(Locale.US, "%.6f", stopDistance), color = Muted, fontSize = 12.sp)
            Text("Units assume a 1:1 price-value relationship. Actual contract size, pip value, conversion, spread and fees are not modelled.", color = Muted, fontSize = 10.sp)
        } else {
            Text("Check positive finite values, risk between 0 and 100%, and ensure stop/target are on the correct side of entry for the selected direction.", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onValue, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

@Composable
private fun Journal(context: Context) {
    val prefs = remember(context) { context.getSharedPreferences("jero_trade_journal", Context.MODE_PRIVATE) }
    var symbol by remember { mutableStateOf("EUR/USD") }
    var setup by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("Win") }
    var entries by remember { mutableStateOf(prefs.getString("entries", "") ?: "") }
    PanelCard("Paper-trade journal") {
        Text("Record simulated trades and review your decisions. No live orders are possible here.", color = Muted, fontSize = 12.sp)
        OutlinedTextField(symbol, { symbol = it }, label = { Text("Instrument") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(setup, { setup = it }, label = { Text("Setup and reason") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = result == "Win", onClick = { result = "Win" }, label = { Text("Win") })
            FilterChip(selected = result == "Loss", onClick = { result = "Loss" }, label = { Text("Loss") })
            FilterChip(selected = result == "Break-even", onClick = { result = "Break-even" }, label = { Text("Break-even") })
        }
        Button(onClick = {
            if (symbol.isNotBlank() && setup.isNotBlank()) {
                val line = result + " • " + symbol.trim().replace("\n", " ").take(40) + " • " + setup.trim().replace("\n", " ").take(300)
                entries = (listOf(line) + entries.lines().filter { it.isNotBlank() }).take(100).joinToString("\n")
                prefs.edit().putString("entries", entries).apply()
                setup = ""
            }
        }, enabled = symbol.isNotBlank() && setup.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Save simulated trade") }
        Divider(color = Muted.copy(alpha = 0.3f))
        Text("SAVED ENTRIES", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(if (entries.isBlank()) "No journal entries yet." else entries, fontSize = 12.sp)
        TextButton(onClick = { entries = ""; prefs.edit().remove("entries").apply() }) { Text("Clear journal") }
    }
}

@Composable
private fun OverlayControl(context: Context) {
    var allowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var status by remember { mutableStateOf("A visible notification provides the stop control for the floating service.") }

    fun startOverlay() {
        val service = Intent(context, FloatingAssistantService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service) else context.startService(service)
        status = "Floating companion started. Stop it from its panel or notification."
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startOverlay() else status = "Allow notifications before starting the floating service so its stop control remains available."
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        allowed = Settings.canDrawOverlays(context)
        if (allowed) {
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else startOverlay()
        } else status = "Display-over-other-apps permission was not granted."
    }

    Button(onClick = {
        if (!Settings.canDrawOverlays(context)) {
            overlayPermissionLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
        } else if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startOverlay()
    }, modifier = Modifier.fillMaxWidth()) {
        Text(if (allowed) "START FLOATING COMPANION" else "ENABLE FLOATING COMPANION")
    }
    Text(status, color = Muted, fontSize = 11.sp)
    Text("Android asks for display-over-other-apps permission. On Android 13+, JERO also asks for notification permission so the visible stop action can be shown.", color = Muted, fontSize = 10.sp)
}


private fun isScreenShareActive(prefs: android.content.SharedPreferences): Boolean {
    val active = prefs.getBoolean(ScreenCaptureService.SHARE_ACTIVE_KEY, false)
    if (!active) return false
    val startedAt = prefs.getLong(ScreenCaptureService.SHARE_STARTED_AT_KEY, 0L)
    val expired = startedAt <= 0L || System.currentTimeMillis() - startedAt > ScreenCaptureService.MAX_SESSION_MS + 30_000L
    if (expired) {
        prefs.edit().putBoolean(ScreenCaptureService.SHARE_ACTIVE_KEY, false).putLong(ScreenCaptureService.SHARE_STARTED_AT_KEY, 0L).apply()
        return false
    }
    return true
}

@Composable
private fun ScreenCaptureControl(context: Context) {
    val sharePrefs = remember(context) { context.getSharedPreferences(ScreenCaptureService.SHARE_STATE_PREFS, Context.MODE_PRIVATE) }
    var sharing by remember { mutableStateOf(isScreenShareActive(sharePrefs)) }
    var status by remember { mutableStateOf("Screen sharing is off. Start a session to capture automatically after approval.") }
    val manager = remember(context) { context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager }

    LaunchedEffect(sharePrefs) {
        while (true) {
            sharing = isScreenShareActive(sharePrefs)
            delay(1500)
        }
    }

    val captureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            val service = Intent(context, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service) else context.startService(service)
            status = "Screen-sharing request sent. The session will appear here when Android starts it."
        } else {
            status = "Screen sharing was cancelled. Nothing was captured."
        }
    }

    fun beginCapture() {
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginCapture() else status = "Allow notifications before screen sharing so the persistent Stop Sharing control is available."
    }

    Button(
        onClick = {
            if (sharing) {
                context.startService(Intent(context, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
                status = "Stop requested. The capture session is ending."
            } else if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else beginCapture()
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text(if (sharing) "STOP SCREEN SHARING" else "START AUTOMATIC SCREENSHOTS") }
    Text(if (sharing) "Screen sharing is active. One screenshot is saved every 15 seconds; the session ends automatically after 10 minutes." else status, color = Muted, fontSize = 11.sp)
    Text("This captures the full visible screen, not only the chart. Hide account balances, names and other private details first. Screenshots stay on this phone unless you separately confirm a chart review upload. Stop sharing here or from the persistent notification.", color = Muted, fontSize = 10.sp)
}


@Composable
private fun ScreenCapturePreview(context: Context) {
    val file = remember(context) { java.io.File(context.filesDir, ScreenCaptureService.SCREENSHOT_FILE) }
    var version by remember { mutableLongStateOf(file.lastModified()) }
    LaunchedEffect(file) {
        while (true) {
            delay(5000)
            val updated = file.lastModified()
            if (updated != version) version = updated
        }
    }
    val bitmap = remember(version) {
        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }
    DisposableEffect(bitmap) {
        onDispose { bitmap?.recycle() }
    }
    PanelCard("Last approved screen capture") {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Preview of the last screen image you approved",
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                contentScale = ContentScale.Fit
            )
            Text("Stored privately inside JERO AI on this phone.", color = Muted, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { version = file.lastModified() }) { Text("REFRESH") }
                TextButton(onClick = {
                    file.delete()
                    version = 0L
                }) { Text("DELETE IMAGE") }
            }
        } else {
            Text("No screenshot saved yet. Start an approved screen-sharing session to create one.", color = Muted, fontSize = 12.sp)
        }
    }
}
