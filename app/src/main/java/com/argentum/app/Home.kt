package com.argentum.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onLedger: () -> Unit, onReport: () -> Unit, onSettings: () -> Unit,
               prefill: Prefill? = null, onPrefillUsed: () -> Unit = {}, onLoans: () -> Unit = {},
               onPeople: () -> Unit = {}) {
    val key = Repo.currentKey()
    val hasBudget = Repo.budgetFor(key) != null
    val f = if (hasBudget) Repo.handFraction(key) else 0.6f
    val dark = isDarkNow()
    val (top, bottom) = moodBackground(f, dark)
    var sheet by remember { mutableStateOf<Boolean?>(null) } // false = spend, true = add
    var budgetDialog by remember(Repo.activeId) { mutableStateOf(!hasBudget) }
    var lastUndo by remember { mutableStateOf<Txn?>(null) }
    var details by remember(Repo.activeId) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(Repo.activeId) { Repo.applyRecurring() }
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(prefill, hasBudget) {
        if (prefill != null && hasBudget) sheet = false
    }

    LaunchedEffect(lastUndo) {
        val u = lastUndo ?: return@LaunchedEffect
        val over = Repo.limitWarn && !u.isIncome && Repo.limitFor(u.category)?.let { Repo.catSpent(Repo.currentKey(), u.category) > it } == true
        val msg = "Logged ${money(u.amount)}" + if (over) " · ${u.category} is over its limit" else ""
        val r = snack.showSnackbar(msg, "Undo", duration = SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) Repo.remove(u.id)
        lastUndo = null
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileSwitcher(onManage = onSettings, modifier = Modifier.weight(1f))
                IconButton(onClick = onLedger) { Icon(Icons.Default.Receipt, "Ledger") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        listOfNotNull(
                            Triple("Loans & split bills", Icons.Default.SwapHoriz, onLoans).takeIf { Repo.showLoans },
                            Triple("People", Icons.Default.People, onPeople).takeIf { Repo.showPeople },
                            Triple("Month report", Icons.Default.BarChart, onReport),
                            Triple("Settings", Icons.Default.Settings, onSettings),
                        ).forEach { (name, icon, go) ->
                            DropdownMenuItem(text = { Text(name) }, leadingIcon = { Icon(icon, null) },
                                onClick = { menu = false; go() })
                        }
                    }
                }
            }

            Spacer(Modifier.weight(0.6f))
            if (Repo.showScene) WealthScene(f)
            Spacer(Modifier.height(12.dp))

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (hasBudget) money(Repo.inHand(key)) else "—",
                    fontSize = 52.sp, fontWeight = FontWeight.Bold, color = moodColor(f)
                )
                if (hasBudget) {
                    val faint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    if (Repo.showSafe && !Repo.openEnded) {
                        Text("Safe today: ${money(Repo.safeToSpend(key).coerceAtLeast(0.0))} · ${Repo.daysLeft(key)} days left",
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f))
                    }
                    Text(if (details) "Hide details ▴" else "Details ▾", color = faint, fontSize = 14.sp,
                        modifier = Modifier.clickable { details = !details }.padding(12.dp))
                    if (details) {
                        val monthly = key != POT
                        DetailLine(if (monthly) "This month's budget" else "Budget", money(Repo.budgetFor(key) ?: 0.0))
                        val prev = Repo.prevKey(key)
                        if (monthly && Repo.budgetFor(prev) != null) {
                            val month = java.text.SimpleDateFormat("MMM", java.util.Locale.getDefault())
                                .format(java.util.Date(Repo.periodStartMillis(prev)))
                            if (Repo.rollover) {
                                DetailLine("Rolled over from $month", "+ " + money(Repo.opening(key) - (Repo.budgetFor(key) ?: 0.0)))
                            } else {
                                DetailLine("$month leftover (rollover off)", money(Repo.remaining(prev).coerceAtLeast(0.0)))
                            }
                        }
                        DetailLine("Added", "+ " + money(Repo.earned(key)))
                        DetailLine("Spent", "− " + money(Repo.spent(key)))
                        Repo.asideItems(key).forEach { a ->
                            DetailLine(a.label + (a.date?.let { " · ${fmtDate(it)}" } ?: ""), "− " + money(a.amount))
                        }
                        DetailLine("In hand", money(Repo.inHand(key)))
                    }
                }
            }
            Spacer(Modifier.weight(1f))

            Row(Modifier.fillMaxWidth().padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                BigRoundButton(Icons.Default.Remove, Brown, "Spend", enabled = hasBudget) { sheet = false }
                BigRoundButton(Icons.Default.Add, IncomeGreen, "Add money", enabled = hasBudget) { sheet = true }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
    }

    sheet?.let { isIncome ->
        TxnSheet(
            isIncome,
            initialAmount = if (!isIncome) prefill?.amount else null,
            initialNote = if (!isIncome) prefill?.note.orEmpty() else "",
            onDismiss = { sheet = null; onPrefillUsed() }
        ) { t -> Repo.add(t); lastUndo = t; sheet = null; onPrefillUsed() }
    }
    if (budgetDialog) BudgetDialog(key, onDone = { budgetDialog = false })
}

@Composable
private fun DetailLine(label: String, value: String) {
    val c = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), color = c, fontSize = 14.sp)
        Text(value, color = c, fontSize = 14.sp)
    }
}

@Composable
private fun BigRoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, c: Color, label: String,
                           enabled: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick, enabled = enabled, modifier = Modifier.size(72.dp),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = c, contentColor = Color.White)
    ) { Icon(icon, label, Modifier.size(36.dp)) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TxnSheet(isIncome: Boolean, existing: Txn? = null, onDismiss: () -> Unit,
             onDelete: (() -> Unit)? = null, initialAmount: Double? = null, initialNote: String = "",
             onSave: (Txn) -> Unit) {
    var amountText by remember {
        mutableStateOf((existing?.amount ?: initialAmount)?.let { "%.2f".format(it).removeSuffix(".00") } ?: "")
    }
    var note by remember { mutableStateOf(existing?.note ?: initialNote) }
    var own by remember { mutableStateOf(existing?.own ?: false) }
    var cat by remember { mutableStateOf(existing?.category ?: if (isIncome) "Income" else "Other") }
    // spreading added money over days
    var spread by remember { mutableStateOf(false) }
    var countText by remember { mutableStateOf(Repo.spreadDefaultCount.toString()) }
    var unit by remember { mutableStateOf(Repo.spreadDefaultUnit) }
    var picked by remember { mutableStateOf(false) }
    LaunchedEffect(note) {
        if (Repo.autoCat && !isIncome && existing == null && !picked) cat = suggestCategory(note) ?: "Other"
    }
    // extras stay folded unless the entry already uses one
    var more by remember { mutableStateOf(existing?.own == true) }
    // paying for other people
    var showPeople by remember { mutableStateOf(false) }
    val people = remember { mutableStateListOf<String>() }
    val known = remember { mutableStateListOf<String>().apply { addAll(Repo.knownPeople()) } }
    var newName by remember { mutableStateOf("") }
    var inclMe by remember { mutableStateOf(true) }

    val amt = amountText.toDoubleOrNull() ?: 0.0
    val count = countText.toIntOrNull() ?: 0
    val spreading = isIncome && existing == null && spread
    val effective = if (spreading) spreadShareNow(amt, count, unit, System.currentTimeMillis()) else amt
    val key = Repo.currentKey()
    val bal = Repo.inHand(key) + (existing?.let { if (it.isIncome) -it.amount else it.amount } ?: 0.0)
    val after = if (isIncome) bal + effective else bal - effective
    val total = Repo.total(key) + (if (isIncome) effective else 0.0)
    val afterFrac = if (total > 0) (after / total).toFloat().coerceIn(0f, 1f) else 0f
    val linked = existing?.let { e -> Repo.favors.filter { it.txnId == e.id }.map { it.person } } ?: emptyList()

    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
          Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(if (isIncome) "Add money" else "Spend", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            if (Repo.profiles.size > 1) {
                Text("in ${Repo.active.name}", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount") }, prefix = { Text(Repo.currency) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Text(money(bal), color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(if (isIncome) "+" else "−", fontSize = 18.sp)
                Text(money(effective), color = if (isIncome) IncomeGreen else Brown, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("=", fontSize = 18.sp)
                Text(money(after), color = moodColor(afterFrac), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(note, { note = it }, label = { Text(if (isIncome) "Note (optional)" else "What was it for? (optional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            if (!isIncome) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repo.allCategories().forEach { c ->
                        FilterChip(cat == c, { cat = c; picked = true }, { Text(c) })
                    }
                }
                val extra = amt - (existing?.takeIf { it.category == cat }?.amount ?: 0.0)
                limitLine(cat, extra)?.let { (text, frac) ->
                    Text(text, fontSize = 13.sp, color = if (frac <= 0f) MaterialTheme.colorScheme.error else moodColor(frac),
                        fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
                }
            }
            // editing an income entry has no extras
            if (!isIncome || existing == null) {
                val used = listOfNotNull(
                    "spread".takeIf { spreading },
                    "own money".takeIf { !isIncome && own },
                    "for ${people.size}".takeIf { people.isNotEmpty() },
                )
                TextButton(onClick = { more = !more }) {
                    Text((if (more) "Fewer options ▴" else "More options ▾") +
                        if (used.isEmpty()) "" else " · " + used.joinToString())
                }
            }
            if (more) {
                if (!isIncome) {
                    val catOwn = cat in Repo.ownCats
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Paid from my own money")
                            Text(if (catOwn) "$cat is always your own" else "Left out of the allowance report",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Switch(own || catOwn, { own = it }, enabled = !catOwn)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (existing == null && Repo.showPeople) {
                        TextButton(onClick = { showPeople = !showPeople }) {
                            Text(if (showPeople) "Hide people" else "Paid for someone? (optional)")
                        }
                        if (showPeople) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                known.forEach { n ->
                                    FilterChip(n in people, { if (n in people) people.remove(n) else people.add(n) }, { Text(n) })
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(newName, { newName = it }, label = { Text("Add a name") }, singleLine = true,
                                    modifier = Modifier.weight(1f))
                                TextButton(enabled = newName.isNotBlank(), onClick = {
                                    val n = newName.trim()
                                    if (known.none { it.equals(n, true) }) known.add(0, n)
                                    val real = known.first { it.equals(n, true) }
                                    if (real !in people) people.add(real)
                                    newName = ""
                                }) { Text("Add") }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("I had a share too", Modifier.weight(1f))
                                Switch(inclMe, { inclMe = it })
                            }
                            if (people.isNotEmpty() && amt > 0) {
                                val share = amt / (people.size + if (inclMe) 1 else 0)
                                Text("Counts as ${money(share)} you covered for each of them.", fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else if (linked.isNotEmpty()) {
                        Text("Paid for: ${linked.joinToString()}", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }
                if (isIncome && existing == null) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Spread it over time", Modifier.weight(1f))
                        Switch(spread, { spread = it })
                    }
                    if (spread) {
                        SpanInput(countText, { countText = it }, unit, { unit = it })
                        Text(spreadPreview(amt, count, unit, System.currentTimeMillis()), fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
          }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (spreading) {
                        Repo.addSpread(amt, count, unit, System.currentTimeMillis(), note.trim())
                        onDismiss()
                    } else {
                        val t = Txn(existing?.id ?: System.nanoTime(), amt, isIncome, note.trim(), cat,
                            existing?.time ?: System.currentTimeMillis(), own = own && !isIncome)
                        if (!isIncome && existing == null && people.isNotEmpty()) Repo.tagSpend(t, people.toList(), inclMe)
                        onSave(t)
                    }
                },
                enabled = amt > 0 && (!spreading || count > 0), modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(when {
                    existing != null -> "Save changes"
                    spreading -> "Spread it"
                    isIncome -> "Add"
                    else -> "Log spend"
                })
            }
            if (onDelete != null) {
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete entry", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun BudgetDialog(key: String, onDone: () -> Unit) {
    var text by remember(key) { mutableStateOf(Repo.manualBudget(key)?.let { numText(it) } ?: "") }
    var spreading by remember { mutableStateOf(false) }
    val fromSpreads = Repo.spreadFor(key)
    val value = text.toDoubleOrNull()
    if (spreading) {
        SpreadDialog {
            spreading = false
            if (Repo.budgetFor(key) != null) { Repo.applyRecurring(); onDone() }
        }
        return
    }
    AlertDialog(
        onDismissRequest = { if (Repo.budgetFor(key) != null) onDone() },
        title = { Text(if (key == POT) "Total budget" else "This month's budget") },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it.filter { c -> c.isDigit() || c == '.' } },
                    prefix = { Text(Repo.currency) }, singleLine = true,
                    label = { Text(if (fromSpreads > 0) "Extra on top" else "Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (fromSpreads > 0) {
                    Text("${money(fromSpreads)} already comes from money you spread over time.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                }
                TextButton(onClick = { spreading = true }) { Text("Spread an amount over time instead") }
            }
        },
        confirmButton = {
            TextButton(enabled = value != null && (value > 0 || fromSpreads > 0), onClick = {
                Repo.setBudget(key, value ?: 0.0); Repo.applyRecurring(); onDone()
            }) { Text("Set") }
        },
        dismissButton = { if (Repo.budgetFor(key) != null) TextButton(onClick = onDone) { Text("Cancel") } }
    )
}

data class Prefill(val amount: Double?, val note: String)
