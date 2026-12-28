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
    return overlapShare(sp.amount, sp.start, sp.end, Repo.periodStartMillis(key), Repo.periodEndMillis(key))
}

/** how much of a would-be spread lands in the current budget period */
fun spreadShareNow(amount: Double, count: Int, unit: Int, start: Long): Double {
    if (amount <= 0 || count <= 0) return 0.0
    val key = Repo.currentKey()
    if (key == POT) return amount
    val s = startOfDay(start)
    return overlapShare(amount, s, spreadEnd(s, count, unit), Repo.periodStartMillis(key), Repo.periodEndMillis(key))
}

fun spreadPreview(amount: Double, count: Int, unit: Int, start: Long): String {
    if (amount <= 0 || count <= 0) return "Enter an amount and how long it should last."
    val s = startOfDay(start)
    val until = fmtDate(spreadEnd(s, count, unit) - DAY_MS)
    val base = "${money(amount / count)} a ${unitWord(unit)} until $until"
    return if (Repo.oneOff) base else "$base · ${money(spreadShareNow(amount, count, unit, start))} of it falls in this budget period"
}

/** a days / weeks / months choice */
@Composable
fun UnitChips(unit: Int, onUnit: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(UNIT_DAYS to "Days", UNIT_WEEKS to "Weeks", UNIT_MONTHS to "Months").forEach { (u, name) ->
            FilterChip(selected = unit == u, onClick = { onUnit(u) }, label = { Text(name) })
        }
    }
}

/** a number field ("over how many") with the unit choice under it */
@Composable
fun SpanInput(count: String, onCount: (String) -> Unit, unit: Int, onUnit: (Int) -> Unit) {
    OutlinedTextField(
        count, { onCount(it.filter { c -> c.isDigit() }.take(4)) },
        label = { Text("Over how many") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    UnitChips(unit, onUnit)
}

@Composable
fun SpreadDialog(onDone: () -> Unit) {
    var amountText by remember { mutableStateOf(numText(Repo.spreadDefaultAmount)) }
    var countText by remember { mutableStateOf(Repo.spreadDefaultCount.toString()) }
    var unit by remember { mutableStateOf(Repo.spreadDefaultUnit) }
    var start by remember { mutableStateOf(System.currentTimeMillis()) }
    var note by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val amt = amountText.toDoubleOrNull() ?: 0.0
    val count = countText.toIntOrNull() ?: 0

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Spread money over time") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount") }, prefix = { Text(Repo.currency) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Spacer(Modifier.height(8.dp))
                SpanInput(countText, { countText = it }, unit, { unit = it })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Starts ${fmtDate(start)}", Modifier.weight(1f))
                    TextButton(onClick = { picking = true }) { Text("Change") }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
                Text(spreadPreview(amt, count, unit, start), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = amt > 0 && count > 0, onClick = {
                Repo.addSpread(amt, count, unit, start, note.trim()); onDone()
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
    var defCount by remember { mutableStateOf(Repo.spreadDefaultCount.toString()) }
    var defUnit by remember { mutableStateOf(Repo.spreadDefaultUnit) }
    var defAmt by remember { mutableStateOf(numText(Repo.spreadDefaultAmount)) }
    val now = System.currentTimeMillis()

    Section("Spread money over time")
    Repo.spreads.sortedByDescending { it.start }.forEach { sp ->
        val over = sp.end <= now
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${money(sp.amount)} over ${sp.label}" + if (over) " · finished" else "",
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (over) 0.5f else 1f))
                Text(
                    "${fmtDate(sp.start)} – ${fmtDate(sp.end - DAY_MS)} · ${money(sp.perUnit)} a ${unitWord(sp.unit)}" +
                        (if (sp.note.isNotBlank()) " · ${sp.note}" else ""),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            IconButton(onClick = { Repo.removeSpread(sp.id) }) { Icon(Icons.Default.Delete, "Remove") }
        }
    }
    TextButton(onClick = { adding = true }) { Text("+ Spread an amount over time") }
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
            defCount, {
                defCount = it.filter { c -> c.isDigit() }.take(4)
                defCount.toIntOrNull()?.takeIf { d -> d > 0 }?.let { d -> Repo.spreadDefaultCount = d; Repo.save() }
            },
            label = { Text("Over") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(8.dp))
    UnitChips(defUnit) { defUnit = it; Repo.spreadDefaultUnit = it; Repo.save() }
    if (adding) SpreadDialog { adding = false }
}
