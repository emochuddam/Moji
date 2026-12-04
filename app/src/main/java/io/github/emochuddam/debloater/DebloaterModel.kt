package io.github.emochuddam.debloater

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class PackageEntry(val id: String, val type: String, val state: String)
private data class PackageScan(val candidates: List<Candidate>, val inventory: List<PackageEntry>)

data class Candidate(val rule: Rule, val enabled: Boolean, val installed: Boolean)
data class History(val id: String, val user: Int, val firmware: String, val action: String, val date: Long, val result: String)

class DebloaterModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("debloater", 0)
    private val adb by lazy { LocalAdb(app) }
    var theme by mutableStateOf(prefs.getString("theme", "Light") ?: "Light")
        private set
    var motion by mutableStateOf(prefs.getBoolean("motion", true))
        private set
    var reconnect by mutableStateOf(prefs.getBoolean("reconnect", true))
        private set
    var busy by mutableStateOf("")
        private set
    var message by mutableStateOf("")
        private set
    var user by mutableStateOf<Int?>(null)
        private set
    internal var inventory by mutableStateOf(emptyList<PackageEntry>())
        private set
    var candidates by mutableStateOf(emptyList<Candidate>())
        private set
    var lastScan by mutableStateOf<Long?>(null)
        private set
    var history by mutableStateOf(readHistory())
        private set
    var selected by mutableStateOf(emptySet<String>())
        private set
    var paired by mutableStateOf(app.getSharedPreferences("adb", 0).getBoolean("paired", false))
        private set

    private val releaseCheck = ReleaseCheck()
    internal var updateStatus by mutableStateOf(ReleaseStatus(""))
        private set
    internal var checkingRelease by mutableStateOf(false)
        private set

    internal var updateSheet by mutableStateOf(false)
    internal var downloadState by mutableStateOf<UpdateDownload>(UpdateDownload.Idle)
        private set
    private var downloadJob: Job? = null

    internal fun startUpdateDownload() {
        val update = updateStatus.update ?: return
        if (downloadJob?.isActive == true || downloadState is UpdateDownload.Ready) return
        downloadState = UpdateDownload.Downloading(0, update.size)
        downloadJob = viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    downloadUpdate(app, update) { copied ->
                        downloadState = UpdateDownload.Downloading(copied, update.size)
                    }
                }
                downloadState = UpdateDownload.Ready(file)
            } catch (cancelled: CancellationException) {
                downloadState = UpdateDownload.Idle
                throw cancelled
            } catch (_: Exception) {
                downloadState = UpdateDownload.Failed("Couldn’t download or verify the update. Try again.")
            }
        }
    }

    internal fun cancelUpdateDownload() {
        downloadJob?.cancel()
    }

    internal suspend fun checkRelease() {
        if (checkingRelease || downloadState is UpdateDownload.Downloading || downloadState is UpdateDownload.Ready) return
        checkingRelease = true
        try {
            val status = withContext(Dispatchers.IO) { releaseCheck.check() }
            val previous = updateStatus.update
            // Preserve a verified offer if a temporary network failure follows it.
            if (status.update != null || previous == null) updateStatus = status
            status.update?.let { showUpdateNotification(app, it) }
        } finally {
            checkingRelease = false
        }
    }

    fun theme(value: String) { theme = value; prefs.edit().putString("theme", value).apply() }
    fun motion(value: Boolean) { motion = value; prefs.edit().putBoolean("motion", value).apply() }
    fun reconnect(value: Boolean) { reconnect = value; prefs.edit().putBoolean("reconnect", value).apply() }
    fun select(id: String) { selected = if (id in selected) selected - id else selected + id }
    fun clear() { selected = emptySet() }
    fun selectVisible(rows: List<Candidate>) { selected = rows.filter { it.installed && it.enabled }.map { it.rule.id }.toSet() }

    private fun task(label: String, body: suspend () -> Unit) {
        if (busy.isNotEmpty()) return
        busy = label
        message = ""
        viewModelScope.launch {
            try {
                body()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                user = null
                candidates = emptyList()
                inventory = emptyList()
                selected = emptySet()
                message = error.message?.takeIf { it.startsWith("Pair") || it.startsWith("Android") || it.startsWith("Wireless") }
                    ?: "Wireless debugging could not complete the request. Check Android Settings and reconnect."
                runCatching { io { adb.disconnect() } }
            } finally {
                busy = ""
            }
        }
    }

    private suspend fun <T> io(body: () -> T): T =
        withTimeoutOrNull(18000) { runInterruptible(Dispatchers.IO, body) }
            ?: error("Wireless debugging timed out. Reconnect and check package state.")

    fun start() {
        if (paired && reconnect && busy.isEmpty() && user == null) connect(null)
    }

    fun pair(port: Int, code: String) = task("Pairing") {
        io { adb.pair(port, code) }
        paired = true
        message = "Paired. Connect using the port shown on the main Wireless debugging screen."
        val discovered = discoverLocalPort(app)
        if (discovered != null) {
            io { adb.connect(discovered) }
            scanNow()
        }
    }

    fun connect(manualPort: Int?) = task("Connecting") {
        user = null
        candidates = emptyList()
        inventory = emptyList()
        selected = emptySet()
        check(paired) { "Pair Debloater in Android’s Wireless debugging settings first." }
        val port = manualPort ?: discoverLocalPort(app) ?: io { adb.port }
        check(port in 1024..65535) { "Wireless debugging port unavailable. Enter the connection port shown in Settings." }
        io { adb.connect(port) }
        scanNow()
    }

    fun disconnect() = task("Disconnecting") {
        io { adb.disconnect() }
        user = null
        candidates = emptyList()
        inventory = emptyList()
        selected = emptySet()
        message = "Disconnected."
    }

    fun scan() = task("Scanning") { scanNow() }

    private suspend fun activeUser(): Int = io { adb.shell("am get-current-user") }.trim().toIntOrNull()
        ?.takeIf { it >= 0 } ?: error("Android could not identify the active user.")

    private suspend fun scanRows(current: Int): List<Candidate> =
        scanPackages(current, includeInventory = false).candidates

    private suspend fun scanPackages(current: Int, includeInventory: Boolean): PackageScan = io {
        val paths = Safety.paths(adb.shell("pm list packages -f -u --user $current"))
        val system = Safety.ids(adb.shell("pm list packages -s -u --user $current"))
        val thirdParty = Safety.ids(adb.shell("pm list packages -3 -u --user $current"))
        val installed = Safety.ids(adb.shell("pm list packages --user $current"))
        val enabled = Safety.ids(adb.shell("pm list packages -e --user $current"))
        val disabled = Safety.ids(adb.shell("pm list packages -d --user $current"))
        val candidates = paths.mapNotNull { (id, path) ->
            if (id in installed && ((id in enabled) == (id in disabled))) return@mapNotNull null
            Safety.candidate(id, path, id in system && id !in thirdParty, Build.MANUFACTURER, Build.MODEL)?.let {
                Candidate(it, id in enabled, id in installed)
            }
        }.sortedBy { it.rule.label }
        val inventory = if (includeInventory) {
            (paths.keys + installed + system + thirdParty).sorted().map { id ->
                val type = when {
                    id in system && id !in thirdParty -> "System"
                    id in thirdParty && id !in system -> "User app"
                    else -> "Package"
                }
                val state = when {
                    id !in installed -> "Uninstalled for this user"
                    id in enabled && id !in disabled -> "Enabled"
                    id in disabled && id !in enabled -> "Disabled"
                    else -> "Installed"
                }
                PackageEntry(id, type, state)
            }
        } else emptyList()
        PackageScan(candidates, inventory)
    }

    private suspend fun scanNow() {
        val current = activeUser()
        val scan = scanPackages(current, includeInventory = true)
        val rows = scan.candidates
        check(activeUser() == current) { "Android switched users during the scan. Reconnect and scan again." }
        user = current
        candidates = rows
        inventory = scan.inventory
        selected = selected.intersect(rows.filter { it.enabled && it.installed }.map { it.rule.id }.toSet())
        lastScan = System.currentTimeMillis()
        message = "Scan complete."
    }

    fun modify(ids: Set<String>, action: String) = task(if (action == "restore") "Restoring" else "Applying changes") {
        require(action in setOf("disable", "remove", "restore"))
        val current = user ?: error("Wireless debugging is disconnected.")
        var verified = 0
        var unresolved = 0
        for (id in ids) {
            val eligible = Safety.rules.any { it.id == id }
            if (!eligible || activeUser() != current) {
                unresolved++
                continue
            }
            val row = scanRows(current).firstOrNull { it.rule.id == id }
            val previous = history.lastOrNull { it.id == id && it.user == current && it.firmware == Build.FINGERPRINT && (it.action != "restore" || it.result == "Verified") }
            val command = when {
                action == "disable" && row?.installed == true && row.enabled -> "pm disable-user --user $current $id"
                action == "remove" && row?.installed == true && row.enabled && !row.rule.medium -> "pm uninstall --user $current $id"
                action == "restore" && row != null && !row.installed && previous?.action == "remove" ->
                    "cmd package install-existing --user $current $id"
                action == "restore" && row?.installed == true && !row.enabled && previous?.action in setOf("disable", "remove") ->
                    "pm enable --user $current $id"
                else -> null
            }
            if (command == null || activeUser() != current) {
                unresolved++
                continue
            }
            val record = History(id, current, Build.FINGERPRINT, action, System.currentTimeMillis(), "Pending verification")
            saveHistory(history + record)
            val ok = try {
                io { adb.shell(command) }
                check(activeUser() == current)
                val result = scanRows(current).firstOrNull { it.rule.id == id }
                when (action) {
                    "disable" -> result?.installed == true && !result.enabled
                    "remove" -> result?.installed == false
                    else -> result?.installed == true && result.enabled
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
            saveHistory(history.dropLast(1) + record.copy(result = if (ok) "Verified" else "State unverified"))
            if (ok) verified++ else unresolved++
        }
        selected = emptySet()
        try {
            scanNow()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            user = null
            candidates = emptyList()
            inventory = emptyList()
        }
        message = "$verified verified · $unresolved skipped or unverified."
    }

    private fun readHistory(): List<History> = runCatching {
        val array = JSONArray(prefs.getString("history", "[]"))
        List(array.length()) {
            val row = array.getJSONObject(it)
            History(row.getString("id"), row.getInt("user"), row.getString("firmware"),
                row.getString("action"), row.getLong("date"), row.getString("result"))
        }
    }.getOrDefault(emptyList())

    private fun saveHistory(rows: List<History>) {
        val array = JSONArray()
        rows.forEach { row ->
            array.put(JSONObject().put("id", row.id).put("user", row.user).put("firmware", row.firmware)
                .put("action", row.action).put("date", row.date).put("result", row.result))
        }
        check(prefs.edit().putString("history", array.toString()).commit()) { "Android could not save the restore record." }
        history = rows
    }
}
