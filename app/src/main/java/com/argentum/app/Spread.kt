package com.argentum.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun numText(v: Double): String = if (v <= 0) "" else "%.2f".format(v).removeSuffix(".00")

/** how much of a spread lands in a given budget period */
fun spreadShareFor(sp: Spread, key: String): Double {
    if (key == POT) return sp.amount
    val overlap = (minOf(sp.end, Repo.periodEndMillis(key)) - maxOf(sp.start, Repo.periodStartMillis(key))).coerceAtLeast(0L)
    return sp.amount * overlap / (sp.days * DAY_MS).toDouble()
}

/** how much of a would-be spread lands in the current budget period */
fun spreadShareNow(amount: Double, days: Int, start: Long): Double {
    if (amount <= 0 || days <= 0) return 0.0
    val key = Repo.currentKey()
    if (key == POT) return amount
    val s = startOfDay(start)
    val e = s + days * DAY_MS
    val overlap = (minOf(e, Repo.periodEndMillis(key)) - maxOf(s, Repo.periodStartMillis(key))).coerceAtLeast(0L)
    return amount * overlap / (days * DAY_MS).toDouble()
}

fun spreadPreview(amount: Double, days: Int, start: Long): String {
    if (amount <= 0 || days <= 0) return "Enter an amount and a number of days."
    val until = fmtDate(startOfDay(start) + (days - 1) * DAY_MS)
    val base = "${money(amount / days)} a day until $until"
    return if (Repo.oneOff) base else "$base · ${money(spreadShareNow(amount, days, start))} of it falls in this budget period"
}

@Composable
fun SpreadDialog(onDone: () -> Unit) {
    var amountText by remember { mutableStateOf(numText(Repo.spreadDefaultAmount)) }
    var daysText by remember { mutableStateOf(Repo.spreadDefaultDays.toString()) }
    var start by remember { mutableStateOf(System.currentTimeMillis()) }
    var note by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val amt = amountText.toDoubleOrNull() ?: 0.0
    val days = daysText.toIntOrNull() ?: 0

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Spread money over days") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount") }, prefix = { Text(Repo.currency) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    daysText, { daysText = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("Over how many days") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Starts ${fmtDate(start)}", Modifier.weight(1f))
                    TextButton(onClick = { picking = true }) { Text("Change") }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
                Text(spreadPreview(amt, days, start), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = amt > 0 && days > 0, onClick = {
                Repo.addSpread(amt, days, start, note.trim()); onDone()
            }) { Text("Spread it") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
    if (picking) PickDate(start, { start = it }) { picking = false }
}

/** Settings section: active spreads and the defaults */
@Composable
fun SpreadSection() {
    var adding by remember { mutableStateOf(false) }
    var defDays by remember { mutableStateOf(Repo.spreadDefaultDays.toString()) }
    var defAmt by remember { mutableStateOf(numText(Repo.spreadDefaultAmount)) }
    val now = System.currentTimeMillis()

    Section("Spread money over days")
    Repo.spreads.sortedByDescending { it.start }.forEach { sp ->
        val over = sp.end <= now
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${money(sp.amount)} over ${sp.days} days" + if (over) " · finished" else "",
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (over) 0.5f else 1f))
                Text(
                    "${fmtDate(sp.start)} – ${fmtDate(sp.end - DAY_MS)} · ${money(sp.perDay)} a day" +
                        (if (sp.note.isNotBlank()) " · ${sp.note}" else ""),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            IconButton(onClick = { Repo.removeSpread(sp.id) }) { Icon(Icons.Default.Delete, "Remove") }
        }
    }
    TextButton(onClick = { adding = true }) { Text("+ Spread an amount over days") }
    Text("Defaults (pre-filled each time)", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            defAmt, {
                defAmt = it.filter { c -> c.isDigit() || c == '.' }
                Repo.spreadDefaultAmount = defAmt.toDoubleOrNull() ?: 0.0; Repo.save()
            },
            label = { Text("Amount") }, prefix = { Text(Repo.currency) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            defDays, {
                defDays = it.filter { c -> c.isDigit() }.take(4)
                defDays.toIntOrNull()?.takeIf { d -> d > 0 }?.let { d -> Repo.spreadDefaultDays = d; Repo.save() }
            },
            label = { Text("Days") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
        )
    }
    if (adding) SpreadDialog { adding = false }
}
