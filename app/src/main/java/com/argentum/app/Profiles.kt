package com.argentum.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val dateFmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
fun fmtDate(t: Long): String = dateFmt.format(t)

/** the date picker returns UTC midnight; turn it into local midnight of the same date */
private fun utcDateToLocal(ms: Long): Long {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = ms }
    return Calendar.getInstance().apply {
        clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }.timeInMillis
}

private fun localToUtcDate(ms: Long): Long {
    val l = Calendar.getInstance().apply { timeInMillis = ms }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDate(initial: Long, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val st = rememberDatePickerState(initialSelectedDateMillis = localToUtcDate(if (initial > 0) initial else System.currentTimeMillis()))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { st.selectedDateMillis?.let { onPicked(utcDateToLocal(it)) }; onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) { DatePicker(st) }
}

/** Home title: tap to switch budgets */
@Composable
fun ProfileSwitcher(onManage: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.clickable { open = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Repo.active.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f))
            Icon(Icons.Default.ArrowDropDown, "Switch budget")
        }
        DropdownMenu(open, { open = false }) {
            Repo.profiles.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.name + if (p.oneOff) "  · one-off" else "") },
                    leadingIcon = { if (p.id == Repo.activeId) Icon(Icons.Default.Check, null) else Spacer(Modifier.size(24.dp)) },
                    onClick = { open = false; Repo.switchProfile(p.id) }
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("New budget…") }, onClick = { open = false; creating = true })
            DropdownMenuItem(text = { Text("Manage budgets") }, onClick = { open = false; onManage() })
        }
    }
    if (creating) NewProfileDialog { creating = false }
}

@Composable
fun NewProfileDialog(onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var oneOff by remember { mutableStateOf(true) }
    var end by remember { mutableStateOf(0L) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("New budget") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name (e.g. Fresher's party)") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(oneOff, { oneOff = true }, { Text("One-off") })
                    FilterChip(!oneOff, { oneOff = false }, { Text("Monthly") })
                }
                Text(
                    if (oneOff) "One pot of money for a party, trip or project."
                    else "A fresh budget every month, like your main one.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (oneOff) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (end > 0) "Ends ${fmtDate(end)}" else "No end date", Modifier.weight(1f))
                        TextButton(onClick = { picking = true }) { Text(if (end > 0) "Change" else "Set end date") }
                    }
                }
                Text("It's kept completely separate from your other budgets.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                Repo.createProfile(name.trim(), oneOff, if (oneOff) end else 0L); onDone()
            }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
    if (picking) PickDate(end, { end = it }) { picking = false }
}

@Composable
private fun RenameDialog(p: Profile, onDone: () -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    AlertDialog(
        onDismissRequest = onDone, title = { Text("Rename budget") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { Repo.renameProfile(p.id, name.trim()); onDone() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransferDialog(onDone: () -> Unit) {
    val others = Repo.profiles.filter { it.id != Repo.activeId }
    var to by remember { mutableStateOf(others.firstOrNull()?.id ?: "") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val amt = amountText.toDoubleOrNull() ?: 0.0
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Move money") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("From ${Repo.active.name} to:")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { p -> FilterChip(to == p.id, { to = p.id }, { Text(p.name) }) }
                }
                OutlinedTextField(
                    amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount") }, prefix = { Text(Repo.currency) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
                Text("Logged as spent here and added money there.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = amt > 0 && to.isNotEmpty(), onClick = { Repo.transferTo(to, amt, note.trim()); onDone() }) {
                Text("Move")
            }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}

/** Settings section for managing budgets */
@Composable
fun ProfilesSection() {
    var renaming by remember { mutableStateOf<Profile?>(null) }
    var deleting by remember { mutableStateOf<Profile?>(null) }
    var creating by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    Section("Budgets")
    Repo.profiles.forEach { p ->
        Row(Modifier.fillMaxWidth().clickable { Repo.switchProfile(p.id) }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name + if (p.id == Repo.activeId) "  ✓" else "", fontWeight = FontWeight.Medium)
                Text(
                    if (p.oneOff) "One-off" + (if (p.end > 0) " · ends ${fmtDate(p.end)}" else "") else "Monthly",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            IconButton(onClick = { renaming = p }) { Icon(Icons.Default.Edit, "Rename") }
            IconButton(onClick = { deleting = p }, enabled = p.id != Repo.activeId && Repo.profiles.size > 1) {
                Icon(Icons.Default.Delete, "Delete")
            }
        }
    }
    Text("Tap a budget to switch to it. Each one keeps its own money, ledger, loans and people.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    Row {
        TextButton(onClick = { creating = true }) { Text("+ New budget") }
        if (Repo.profiles.size > 1) TextButton(onClick = { moving = true }) { Text("Move money between") }
    }
    if (Repo.oneOff) {
        TextButton(onClick = { pickingEnd = true }) {
            Text(if (Repo.active.end > 0) "End date: ${fmtDate(Repo.active.end)} (change)" else "Set an end date")
        }
    }

    renaming?.let { RenameDialog(it) { renaming = null } }
    if (creating) NewProfileDialog { creating = false }
    if (moving) TransferDialog { moving = false }
    if (pickingEnd) PickDate(Repo.active.end, { Repo.setProfileEnd(Repo.activeId, it) }) { pickingEnd = false }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("Its money, ledger, loans and people are removed for good. Export a backup first if you might want them.") },
            confirmButton = { TextButton(onClick = { Repo.deleteProfile(p.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}
