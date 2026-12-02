package io.github.emochuddam.debloater

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.RoundingMode

internal const val DONATION_UPI_ID = "79890412@naviaxis"
private val amountPattern = Regex("[0-9]{1,7}(\\.[0-9]{1,2})?")

internal fun donationAmount(input: String): String? =
    input.trim().takeIf(amountPattern::matches)?.toBigDecimalOrNull()
        ?.takeIf { it.signum() > 0 }?.setScale(2, RoundingMode.UNNECESSARY)?.toPlainString()

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DonationDialog(motion: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("50") }
    var status by rememberSaveable { mutableStateOf("") }
    val amount = donationAmount(input)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Buy me a coffee") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Dragon(Modifier.size(110.dp).align(Alignment.CenterHorizontally), motion, "", true, 0, coffee = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("20", "50", "100", "200", "500").forEach { option ->
                        FilterChip(input == option, { input = option; status = "" }, { Text("₹$option") })
                    }
                }
                OutlinedTextField(
                    value = input, onValueChange = { input = it.take(12); status = "" },
                    label = { Text("Amount in INR") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = input.isNotBlank() && amount == null,
                    supportingText = { if (input.isNotBlank() && amount == null) Text("Enter a positive amount with up to two decimal places.") }
                )
                Text("Recipient: $DONATION_UPI_ID")
                amount?.let { Text("Amount: ₹$it") }
                Caption("Your UPI app may show the recipient’s registered name. Review it before approving.")
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Moji UPI recipient", DONATION_UPI_ID))
                    status = "UPI ID copied."
                }) { Text("Copy UPI ID") }
                if (status.isNotEmpty()) Caption(status)
            }
        },
        confirmButton = {
            TextButton(enabled = amount != null, onClick = {
                val value = amount ?: return@TextButton
                val uri = Uri.Builder().scheme("upi").authority("pay")
                    .appendQueryParameter("pa", DONATION_UPI_ID)
                    .appendQueryParameter("pn", "Moji")
                    .appendQueryParameter("am", value)
                    .appendQueryParameter("cu", "INR")
                    .appendQueryParameter("tn", "Support Moji").build()
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    status = "Review and approve the donation in your UPI app."
                } catch (_: ActivityNotFoundException) {
                    status = "No compatible UPI app found. Copy the UPI ID to pay manually."
                }
            }) { Text("Open UPI app") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Close") } }
    )
}
