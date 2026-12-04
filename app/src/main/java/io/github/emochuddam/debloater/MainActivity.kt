package io.github.emochuddam.debloater

import android.content.Intent
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    private val model by viewModels<DebloaterModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Debloater(model) }
        scheduleUpdateChecks(this)
        if (intent.action == OPEN_UPDATE) model.updateSheet = true
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    model.checkRelease()
                    delay(60_000)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == OPEN_UPDATE) {
            model.updateSheet = true
            lifecycleScope.launch { model.checkRelease() }
        }
    }

    override fun onResume() {
        super.onResume()
        model.start()
    }
}

private val tabs = listOf("Apps", "Device", "Restore", "Settings")
private val icons = listOf("▦", "▯", "↶", "⚙")

@Composable
private fun Debloater(model: DebloaterModel) {
    val dark = model.theme in listOf("Dark", "AMOLED") || (model.theme == "System" && isSystemInDarkTheme())
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFD4C0FF), onPrimary = Color(0xFF372159),
        background = if (model.theme == "AMOLED") Color.Black else Color(0xFF111421),
        surface = if (model.theme == "AMOLED") Color(0xFF131218) else Color(0xFF1B1E2C),
        surfaceVariant = Color(0xFF292636), onSurface = Color.White, onBackground = Color.White,
        secondaryContainer = Color(0xFF3C2D56), onSecondaryContainer = Color.White,
    ) else lightColorScheme(primary = Color(0xFF624493), background = Color(0xFFF8F7FD),
        surface = Color.White, surfaceVariant = Color(0xFFEEE8FA), onSurface = Color(0xFF251C36),
        onBackground = Color(0xFF251C36), secondaryContainer = Color(0xFFEEE8FA))
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var review by rememberSaveable { mutableIntStateOf(0) }
    val holder = rememberSaveableStateHolder()
    MaterialTheme(colorScheme = scheme) {
        Scaffold(bottomBar = {
            NavigationBar(containerColor = scheme.surface) {
                tabs.forEachIndexed { index, name ->
                    NavigationBarItem(selected = tab == index, onClick = { tab = index },
                        icon = { Text(icons[index], fontSize = 22.sp) }, label = { Text(name) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (model.busy.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                Box(Modifier.weight(1f)) {
                    holder.SaveableStateProvider(tab) {
                        when (tab) {
                            0 -> Apps(model, dark) { review = 1 }
                            1 -> Device(model) { tab = 3 }
                            2 -> Restore(model)
                            3 -> Preferences(model)
                        }
                    }
                }
                if (model.message.isNotBlank()) {
                    Text(model.message, Modifier.fillMaxWidth().background(scheme.surfaceVariant).padding(12.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        UpdateUi(model)
        if (review > 0) {
            val rows = model.candidates.filter { it.rule.id in model.selected }
            if (rows.isEmpty()) {
                LaunchedEffect(Unit) { review = 0 }
            } else AlertDialog(onDismissRequest = { review = 0 },
                title = { Text(if (review == 1) "Review ${rows.size} selected" else "Uninstall for this user?") },
                text = {
                    Text(if (review == 1) rows.joinToString("\n\n") { "${it.rule.label}\n${it.rule.impact}" }
                    else "This can erase app data for the current Android user. Restore can reinstall an available system copy.")
                },
                confirmButton = {
                    TextButton(onClick = { model.modify(rows.map { it.rule.id }.toSet(), if (review == 1) "disable" else "remove"); review = 0 }) {
                        Text(if (review == 1) "Disable selected" else "Confirm uninstall")
                    }
                },
                dismissButton = {
                    Row {
                        if (review == 1 && rows.size == 1 && !rows.single().rule.medium) TextButton(onClick = { review = 2 }) { Text("Uninstall") }
                        TextButton(onClick = { review = 0 }) { Text("Cancel") }
                    }
                })
        }
    }
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}
@Composable
internal fun Title(name: String, subtitle: String) {
    Text(name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    Text(subtitle, style = MaterialTheme.typography.bodyMedium)
}
@Composable
internal fun Caption(text: String) = Text(text, style = MaterialTheme.typography.bodySmall)

@Composable
private fun Apps(model: DebloaterModel, dark: Boolean, review: () -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(model.rootConnected) {
        if (!model.rootConnected && filter == 2) filter = 0
    }
    var connect by rememberSaveable { mutableStateOf(false) }
    var allApps by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val packages = remember(allApps, model.inventory, query) {
        if (allApps) model.inventory.filter { it.id.contains(query.trim(), ignoreCase = true) }
        else emptyList()
    }
    val rows = model.candidates.filter { it.installed && (filter == 0 && !it.rule.medium || filter == 1 && it.rule.medium) }
    val removed = if (filter == 0) model.candidates.filterNot { it.installed } else emptyList()
    val ready = model.busy.isEmpty()
    Column {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Title("Moji The Debloater", "Less clutter. More space.") }
                    if (model.user == null) {
                        AssistChip(onClick = { connect = true }, label = { Text("Connection setup") })
                    } else {
                        Caption(if (model.rootConnected) "Root connected" else "Connected")
                    }
                }
            }
            item {
                val colors = if (dark) listOf(Color(0xFF35264B), Color(0xFF222D49)) else listOf(Color(0xFFF2E6FF), Color(0xFFE0EBFF))
                Row(Modifier.fillMaxWidth().background(Brush.linearGradient(colors), RoundedCornerShape(24.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Caption(Build.MANUFACTURER.replaceFirstChar { it.titlecase() })
                        Text(Build.MODEL, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Caption("Android ${Build.VERSION.RELEASE}")
                        Text(when {
                            model.busy.isNotEmpty() -> model.busy + "…"
                            model.selected.isNotEmpty() -> "${model.selected.size} ready for review"
                            model.user != null -> "Ready to tidy up?"
                            else -> "Let’s connect your device."
                        }, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { if (model.user == null) connect = true else model.scan() }, enabled = ready) {
                            Text(if (model.user == null) "Connect" else "Rescan")
                        }
                    }
                    Dragon(Modifier.size(132.dp), model.motion, model.busy, model.user != null, model.selected.size)
                }
            }
            item {
                FilterChip(allApps, {
                    allApps = !allApps
                    model.clear()
                }, { Text("All apps (read-only)") })
            }
            if (allApps) {
                item {
                    Text("All apps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (model.user == null) Caption("Connect Wireless debugging to scan.")
                    else {
                        Caption("${packages.size} of ${model.inventory.size} packages for Android user ${model.user}")
                        OutlinedTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            label = { Text("Search package IDs") }, modifier = Modifier.fillMaxWidth()
                        )
                        if (packages.isEmpty()) Caption("No matching packages.")
                    }
                }
                items(packages, key = { "inventory:${it.id}" }) { entry ->
                    Panel {
                        Text(entry.id, fontWeight = FontWeight.SemiBold)
                        Caption("${entry.type} · ${entry.state}")
                    }
                }
            } else {
                item {
                    Text("Clean up", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Caption("${model.candidates.size} classified candidates")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Low", "Medium", "High").forEachIndexed { index, label ->
                            FilterChip(filter == index, { filter = index; model.clear() }, { Text(label) },
                                enabled = index != 2 || model.rootConnected)
                        }
                    }
                    if (!model.rootConnected) Caption("High requires a root connection.")
                }
                item {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Recommended packages", fontWeight = FontWeight.SemiBold)
                        if (rows.any { it.enabled && it.installed }) TextButton(onClick = { model.selectVisible(rows) }, enabled = ready) { Text("Select all") }
                    }
                    if (rows.isEmpty()) Caption(if (model.user == null) "Connect Wireless debugging to scan." else "No installed candidates in this risk group.")
                }
                items(rows, key = { it.rule.id }) { row ->
                    var expanded by rememberSaveable { mutableStateOf(false) }
                    Panel {
                        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(row.rule.label.take(1), Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(row.rule.label, fontWeight = FontWeight.SemiBold)
                                Caption(if (!row.enabled) "Disabled" else "Optional system package")
                            }
                            Checkbox(row.rule.id in model.selected, { model.select(row.rule.id) }, enabled = ready && row.enabled && row.installed)
                        }
                        AnimatedVisibility(expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Caption(row.rule.id)
                                Text(row.rule.impact, style = MaterialTheme.typography.bodyMedium)
                                Caption("Risk: ${if (row.rule.medium) "Medium" else "Low"} · Recommended: disable first")
                            }
                        }
                    }
                }
                if (removed.isNotEmpty()) {
                    item {
                        Text("Uninstalled for this user", style = MaterialTheme.typography.titleMedium)
                        Caption("Reference only · ${removed.size} classified packages")
                    }
                    items(removed, key = { it.rule.id }) { row ->
                        Panel {
                            Text(row.rule.label, fontWeight = FontWeight.SemiBold)
                            Caption(row.rule.id)
                            Caption("Original risk: ${if (row.rule.medium) "Medium" else "Low"}")
                        }
                    }
                }
            }
        }
        if (!allApps && model.selected.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${model.selected.size} selected", Modifier.weight(1f))
                TextButton(onClick = model::clear, enabled = ready) { Text("Clear") }
                Button(onClick = review, enabled = ready) { Text("Review") }
            }
        }
    }
    if (connect) ConnectionChooser(model) { connect = false }
}

@Composable
private fun ConnectionChooser(model: DebloaterModel, close: () -> Unit) {
    var wireless by rememberSaveable { mutableStateOf(false) }
    var notice by rememberSaveable { mutableStateOf("") }
    if (wireless) {
        Connection(model, close)
        return
    }
    val request = 140
    DisposableEffect(model) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code == request) {
                if (result == PackageManager.PERMISSION_GRANTED) model.connectShizuku()
                else notice = "Shizuku permission was denied."
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        onDispose { Shizuku.removeRequestPermissionResultListener(listener) }
    }
    LaunchedEffect(model.user, model.connectionMethod) {
        if (model.user != null && model.connectionMethod == "Shizuku") close()
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Choose connection method") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { wireless = true }, modifier = Modifier.fillMaxWidth(), enabled = model.busy.isEmpty()) {
                    Text("Wireless debugging")
                }
                Button(onClick = {
                    notice = ""
                    runCatching {
                        check(Shizuku.pingBinder() && Shizuku.getVersion() >= 13)
                        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) model.connectShizuku()
                        else Shizuku.requestPermission(request)
                    }.onFailure { notice = "Start Shizuku v13 or newer, then try again." }
                }, modifier = Modifier.fillMaxWidth(), enabled = model.busy.isEmpty()) { Text("Shizuku") }
                Caption("High requires Shizuku started in root mode.")
                if (notice.isNotBlank()) Text(notice)
                else if (model.busy.isNotBlank()) Text(model.busy)
                else if (model.message.contains("Shizuku")) Text(model.message)
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } }
    )
}

@Composable
private fun Connection(model: DebloaterModel, close: () -> Unit) {
    val context = LocalContext.current
    var pairing by rememberSaveable { mutableStateOf(!model.paired) }
    var port by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val number = port.toIntOrNull()
    LaunchedEffect(model.paired) {
        if (model.paired) { pairing = false; port = ""; code = "" }
    }
    LaunchedEffect(model.user) { if (model.user != null) close() }
    AlertDialog(onDismissRequest = close, title = { Text("Wireless debugging") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (pairing) "In Developer options, open Wireless debugging → Pair device with pairing code. Use split screen if your device closes the pairing dialog when you switch apps."
                else "Use discovery or enter the connection port shown on the main Wireless debugging screen.")
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                }) { Text("Open Developer options") }
                OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text(if (pairing) "Pairing port" else "Connection port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                if (pairing) OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("Six-digit code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), visualTransformation = PasswordVisualTransformation(), singleLine = true)
                TextButton(onClick = { pairing = !pairing; port = ""; code = "" }) { Text(if (pairing) "Already paired?" else "Pair again") }
                if (model.busy.isNotEmpty()) Caption(model.busy + "…") else if (model.message.isNotEmpty()) Caption(model.message)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (pairing && number != null) { model.pair(number, code); code = "" }
                else model.connect(number)
            }, enabled = model.busy.isEmpty() && (number != null && number in 1024..65535 || (!pairing && port.isEmpty())) && (!pairing || code.length == 6)) {
                Text(if (pairing) "Pair" else if (port.isEmpty()) "Discover" else "Connect")
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Close") } })
}

@Composable
private fun Restore(model: DebloaterModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var ask by rememberSaveable { mutableStateOf<String?>(null) }
    val eligible = model.candidates.filter { row ->
        (!row.installed || !row.enabled) && model.history.lastOrNull {
            it.id == row.rule.id && it.user == model.user && it.firmware == Build.FINGERPRINT &&
                (it.action != "restore" || it.result == "Verified")
        }?.action in setOf("disable", "remove")
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Title("Restore", "Recover packages changed with Debloater.") }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true)
            if (eligible.isEmpty()) Caption(if (model.user == null) "Connect to check restore availability." else "No eligible entries for this user and build.")
            else TextButton(onClick = { ask = "*" }, enabled = model.busy.isEmpty()) { Text("Restore all eligible") }
        }
        items(eligible.filter { it.rule.label.contains(query, true) }) { row ->
            Panel {
                Text(row.rule.label, fontWeight = FontWeight.Bold)
                Caption(if (row.installed) "Disabled" else "Removed for current user")
                TextButton(onClick = { ask = row.rule.id }, enabled = model.busy.isEmpty()) { Text("Restore") }
            }
        }
        item { Text("Local history", style = MaterialTheme.typography.titleLarge) }
        items(model.history.asReversed().filter { it.id.contains(query, true) || Safety.rules.any { rule -> rule.id == it.id && rule.label.contains(query, true) } }) { row ->
            Panel {
                Text(Safety.rules.firstOrNull { it.id == row.id }?.label ?: "Package change", fontWeight = FontWeight.Bold)
                Caption("${row.action.replaceFirstChar { it.titlecase() }} · ${row.result}")
                Caption(DateFormat.getDateTimeInstance().format(Date(row.date)))
            }
        }
    }
    ask?.let { id ->
        AlertDialog(onDismissRequest = { ask = null }, title = { Text("Restore packages?") },
            text = { Text("Restore re-enables a package or reinstalls its system copy for this user. Removed app data may be lost.") },
            confirmButton = { TextButton(onClick = {
                model.modify(eligible.filter { id == "*" || it.rule.id == id }.map { it.rule.id }.toSet(), "restore")
                ask = null
            }) { Text("Restore") } }, dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel") } })
    }
}

@Composable
private fun Preferences(model: DebloaterModel) {
    var about by rememberSaveable { mutableStateOf(false) }
    var donation by rememberSaveable { mutableStateOf(false) }
    var connect by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun open(url: String) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (about) {
            item {
                TextButton(onClick = { about = false }) { Text("‹ Settings") }
                Panel { Title("About & updates", "Moji The Debloater ${BuildConfig.VERSION_NAME} · Less clutter. More space.") }
            }
            item {
                Panel {
                    Text("App updates", fontWeight = FontWeight.Bold)
                    if (model.updateStatus.message.isNotBlank()) Caption(model.updateStatus.message)
                    TextButton(onClick = { scope.launch { model.checkRelease() } }, enabled = !model.checkingRelease) {
                        Text(if (model.checkingRelease) "Checking…" else "Check for updates")
                    }
                    if (model.updateStatus.update != null) {
                        Button(onClick = {
                            model.updateSheet = true
                            model.startUpdateDownload()
                        }) { Text("Download update") }
                    }
                }
            }
            item {
                Panel {
                    Text("Community", style = MaterialTheme.typography.titleMedium)
                    Caption("Powered by GitHub Issues. Submissions are public.")
                    listOf("Feedback" to "feedback.yml", "Suggestions" to "suggestion.yml", "Report a bug" to "bug.yml").forEach { (label, template) ->
                        TextButton(onClick = { open("$REPO/issues/new?template=$template") }) { Text("$label ↗") }
                    }
                }
            }
            item {
                Panel {
                    Text("Information", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { open(REPO) }) { Text("Source code") }
                    TextButton(onClick = { open("$REPO/blob/main/PRIVACY.md") }) { Text("Privacy policy") }
                    TextButton(onClick = { open("$REPO/blob/main/LICENSE") }) { Text("Open-source licence") }
                }
            }
        } else {
            item { Title("Settings", "Appearance, connection and privacy") }
            if (BuildConfig.DONATIONS_ENABLED) item {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Loved Moji?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Donate to support more development.", style = MaterialTheme.typography.bodyLarge)
                        Button(
                            onClick = { donation = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                        ) {
                            Text("Donate via UPI", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            item {
                Panel {
                    Text("Appearance", fontWeight = FontWeight.Bold)
                    FlowThemes(model)
                }
            }
            item {
                Panel {
                    Text("Connection", fontWeight = FontWeight.Bold)
                    Caption(if (model.user == null) "Disconnected" else
                        "${model.connectionMethod} · ${if (model.rootConnected) "Root" else "Shell"} · Android user ${model.user}")
                    Toggle("Reconnect when opened", model.reconnect, model::reconnect)
                    Row {
                        TextButton(onClick = { if (model.user == null) connect = true else model.disconnect() }, enabled = model.busy.isEmpty()) {
                            Text(if (model.user == null) "Connect" else "Disconnect")
                        }
                    }
                }
            }
            item {
                Panel {
                    Text("Dragon", fontWeight = FontWeight.Bold)
                    Toggle("Mascot motion", model.motion, model::motion)
                }
            }
            item {
                Panel {
                    Text("Privacy", fontWeight = FontWeight.Bold)
                    Caption("Package scans and restore history stay on this device.")
                    TextButton(onClick = { about = true }) { Text("About & updates  ›") }
                }
            }
        }
    }
    if (connect) ConnectionChooser(model) { connect = false }
    if (BuildConfig.DONATIONS_ENABLED && donation) DonationDialog(model.motion) { donation = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowThemes(model: DebloaterModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("System", "Light", "Dark", "AMOLED").forEach { value ->
            FilterChip(value == model.theme, { model.theme(value) }, { Text(value) })
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, change)
    }
}
