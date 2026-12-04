package io.github.emochuddam.debloater

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DiagnosticsUi(model: DebloaterModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var includePackages by rememberSaveable { mutableStateOf(false) }
    val report = if (model.diagnosticsOpen) model.diagnosticReport(includePackages) else ""
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val approvedReport = model.pendingDiagnosticExport
        model.pendingDiagnosticExport = null
        if (uri != null && approvedReport != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use {
                        it.write(approvedReport.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            Toast.makeText(context, if (result.isSuccess) "Diagnostic log saved." else "Could not save diagnostic log.",
                Toast.LENGTH_SHORT).show()
        }
    }
    if (!model.diagnosticsOpen) return
    fun close() {
        includePackages = false
        model.diagnosticsOpen = false
    }
    AlertDialog(
        onDismissRequest = ::close,
        title = { Text("Review diagnostic logs") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includePackages, onCheckedChange = { includePackages = it },
                        enabled = model.diagnosticInventory != null)
                    Text("Include all package IDs from the last scan")
                }
                Caption(if (model.diagnosticInventory == null) "Complete a scan to include a package list."
                    else "The package list can reveal which apps you use. Review it before posting publicly.")
                SelectionContainer {
                    Text(report, Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                model.pendingDiagnosticExport = report
                save.launch("moji-diagnostics.txt")
            }) { Text("Save log") }
        },
        dismissButton = { TextButton(onClick = ::close) { Text("Close") } }
    )
}
