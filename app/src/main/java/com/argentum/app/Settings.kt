package com.argentum.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

private val CURRENCIES = listOf("₹", "$", "€", "£", "¥", "₩", "৳")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onLockChanged: () -> Unit) {
    val ctx = LocalContext.current
    var recDialog by remember { mutableStateOf(false) }
    var budgetDialog by remember { mutableStateOf(false) }
    var goalDialog by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val nudgeGranted = remember(tick) { isNudgeServiceEnabled(ctx) }
    val listenerGranted = remember(tick) { isListenerEnabled(ctx) }

    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    fun write(uri: android.net.Uri?, text: String) {
        if (uri == null) return
        runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
            .onSuccess { toast("Saved") }.onFailure { toast("Could not save") }
    }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        write(it, Repo.toJson().toString(2))
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        write(it, Repo.csv())
    }
    val exportMd = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) {
        write(it, reportText(Repo.currentKey()))
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            Repo.fromJson(JSONObject(text)); Repo.save(); Reminders.schedule(ctx)
        }.onSuccess { toast("Imported") }.onFailure { importError = "That file isn't an Argentum backup." }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Settings") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Fold("Budgets", "Separate budgets and transfers") { ProfilesSection() }

            Fold("Money", "Budget, currency, savings jar") {
                Text("Currency", Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CURRENCIES.forEach { c -> FilterChip(Repo.currency == c, { Repo.currency = c; Repo.save() }, { Text(c) }) }
                }
                Row { Spacer(Modifier.height(4.dp)) }
                RowItem(if (Repo.oneOff) "Total budget" else "This month's budget", Repo.budgetFor(Repo.currentKey())?.let { money(it) } ?: "Not set") { budgetDialog = true }
                if (!Repo.oneOff) {
                    Stepper("Month starts on day", Repo.periodStartDay, 1..28) { Repo.periodStartDay = it; Repo.save() }
                    SwitchRow("Roll leftover into next month", Repo.rollover) { Repo.rollover = it; Repo.save() }
                }
                RowItem("Savings jar", if (Repo.goalTarget > 0) "${Repo.goalName.ifBlank { "Goal" }} · ${money(Repo.goalSaved)}/${money(Repo.goalTarget)}" else "Not set") { goalDialog = true }
                if (Repo.goalTarget > 0) {
                    LinearProgressIndicator(progress = { (Repo.goalSaved / Repo.goalTarget).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Gold)
                }
            }
            if (!Repo.oneOff) Fold("Recurring", "Bills and income that repeat") {
                Repo.recurring.forEach { r ->
                    ListItem(
                        headlineContent = { Text(r.note.ifBlank { r.category }) },
                        supportingContent = { Text("Day ${r.dayOfMonth} · ${if (r.isIncome) "income" else r.category}") },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text((if (r.isIncome) "+" else "−") + money(r.amount))
                                IconButton(onClick = { Repo.removeRecurring(r.id) }) { Icon(Icons.Default.Delete, "Remove") }
                            }
                        })
                }
                TextButton(onClick = { recDialog = true }) { Text("+ Add recurring entry") }
            }

            Fold("Behaviour", "What counts and what shows") { BehaviourSection() }

            Fold("Cash in hand", "What Home holds back") { AsideSection() }

            Fold("Spread money", "Make a lump sum last") { SpreadSection() }

            Fold("Categories", "Limits and own money") { CategoriesSection() }

            Fold("Look & lock", "Theme, fingerprint") {
                Text("Theme")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("System", "Light", "Dark").forEachIndexed { i, l ->
                        FilterChip(Repo.darkMode == i, { Repo.darkMode = i; Repo.save() }, { Text(l) })
                    }
                }
                SwitchRow("Lock app with fingerprint / PIN", Repo.lockOn) { Repo.lockOn = it; Repo.save(); onLockChanged() }
            }
            Fold("Reminders", "Loan dates, monthly balance") {
                SwitchRow("Loan due-date reminders", Repo.loanRemindersOn) {
                    Repo.loanRemindersOn = it; Repo.save(); LoanDue.schedule(ctx)
                }
                SwitchRow("Monthly balance reminder", Repo.reminderOn) {
                    Repo.reminderOn = it; Repo.save(); Reminders.schedule(ctx)
                }
                if (Repo.reminderOn) {
                    Stepper("Day of month", Repo.reminderDay, 1..28) { Repo.reminderDay = it; Repo.save(); Reminders.schedule(ctx) }
                    Stepper("Hour (24h)", Repo.reminderHour, 0..23) { Repo.reminderHour = it; Repo.save(); Reminders.schedule(ctx) }
                }
            }
            Fold("Payment apps", "Nudge and auto-fill") {
                SwitchRow("Nudge: \"Did you log it?\"", Repo.nudgeOn) {
                    Repo.nudgeOn = it; Repo.save()
                    if (it && !nudgeGranted) ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                if (Repo.nudgeOn) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(Repo.nudgeMode == 0, { Repo.nudgeMode = 0; Repo.save() }, { Text("When I leave the app") })
                        FilterChip(Repo.nudgeMode == 1, { Repo.nudgeMode = 1; Repo.save() }, { Text("When I open it") })
                    }
                    PermNote(nudgeGranted, "Turn on \"Argentum payment nudge\" in Accessibility settings.") {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                }
                SwitchRow("Auto-fill the amount from payment notifications", Repo.autofillOn) {
                    Repo.autofillOn = it; Repo.save()
                    if (it && !listenerGranted) ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                if (Repo.autofillOn) {
                    PermNote(listenerGranted, "Allow notification access for Argentum.") {
                        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
                if ((Repo.nudgeOn && !nudgeGranted) || (Repo.autofillOn && !listenerGranted)) {
                    Text("If Android greys the switch out, open Argentum's app info, tap ⋮ and choose \"Allow restricted settings\", then try again.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 4.dp))
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                    }) { Text("Open app info") }
                }
            }
            Fold("Backup", "Export and import") {
                RowItem("Export backup (JSON)", "") { LockGate.skipNext = true; exportJson.launch("argentum-backup.json") }
                RowItem("Import backup", "") { LockGate.skipNext = true; import.launch(arrayOf("application/json", "*/*")) }
                RowItem("Export ledger (CSV)", "") { LockGate.skipNext = true; exportCsv.launch("argentum-ledger.csv") }
                RowItem("Export month report (Markdown)", "for Obsidian") { LockGate.skipNext = true; exportMd.launch("argentum-${Repo.currentKey()}.md") }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (budgetDialog) BudgetDialog(Repo.currentKey()) { budgetDialog = false }
    if (recDialog) RecurringDialog { recDialog = false }
    if (goalDialog) GoalDialog { goalDialog = false }
    importError?.let {
        AlertDialog(onDismissRequest = { importError = null }, title = { Text("Import failed") }, text = { Text(it) },
            confirmButton = { TextButton(onClick = { importError = null }) { Text("OK") } })
    }
}

/** a settings group that stays closed until tapped */
@Composable fun Fold(title: String, hint: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(hint, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Text(if (open) "▴" else "▾", color = MaterialTheme.colorScheme.primary)
    }
    if (open) Column(Modifier.padding(bottom = 8.dp), content = content)
    HorizontalDivider()
}

@Composable fun Section(t: String) {
    Text(t, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
}

@Composable fun RowItem(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title); Text(value, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}

@Composable fun SwitchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f)); Switch(on, onChange)
    }
}

@Composable fun Stepper(title: String, v: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (v > range.first) onChange(v - 1) }) { Text("−") }
            Text("$v", fontWeight = FontWeight.Bold)
            TextButton(onClick = { if (v < range.last) onChange(v + 1) }) { Text("+") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringDialog(onDone: () -> Unit) {
    var amt by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var day by remember { mutableStateOf(1) }
    var income by remember { mutableStateOf(false) }
    var cat by remember { mutableStateOf("Bills") }
    AlertDialog(
        onDismissRequest = onDone, title = { Text("Recurring entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!income, { income = false }, { Text("Expense") })
                    FilterChip(income, { income = true }, { Text("Income") })
                }
                OutlinedTextField(amt, { amt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(note, { note = it }, label = { Text("Name (e.g. Netflix)") }, singleLine = true)
                Stepper("Day of month", day, 1..28) { day = it }
                if (!income) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Repo.allCategories().forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = (amt.toDoubleOrNull() ?: 0.0) > 0, onClick = {
                Repo.addRecurring(RecurringItem(System.nanoTime(), amt.toDouble(), income, note.trim(), if (income) "Income" else cat, day))
                onDone()
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } })
}

@Composable
private fun GoalDialog(onDone: () -> Unit) {
    var name by remember { mutableStateOf(Repo.goalName) }
    var target by remember { mutableStateOf(if (Repo.goalTarget > 0) "%.0f".format(Repo.goalTarget) else "") }
    var saved by remember { mutableStateOf(if (Repo.goalSaved > 0) "%.0f".format(Repo.goalSaved) else "") }
    AlertDialog(
        onDismissRequest = onDone, title = { Text("Savings jar") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Goal (e.g. New phone)") }, singleLine = true)
                OutlinedTextField(target, { target = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Target") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(saved, { saved = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Saved so far") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Repo.goalName = name.trim(); Repo.goalTarget = target.toDoubleOrNull() ?: 0.0
                Repo.goalSaved = saved.toDoubleOrNull() ?: 0.0; Repo.save(); onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } })
}

@Composable
private fun PermNote(granted: Boolean, todo: String, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (granted) Text("✓ Permission granted", color = IncomeGreen, fontSize = 13.sp)
        else {
            Text(todo, Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onFix) { Text("Fix") }
        }
    }
}
