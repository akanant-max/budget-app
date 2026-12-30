package com.argentum.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SplitScreen(onBack: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var newMember by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<String?>(null) }
    var clearing by remember { mutableStateOf(false) }
    val settle = Repo.settlements()
    val bal = Repo.splitBalances()
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Split · ${Repo.active.name}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            if (Repo.splitMembers.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add expense") }
            )
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Text("Group", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text("You") })
                    Repo.splitMembers.forEach { m -> AssistChip(onClick = { removing = m }, label = { Text(m) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newMember, { newMember = it }, label = { Text("Add a person") }, singleLine = true,
                        modifier = Modifier.weight(1f))
                    TextButton(enabled = newMember.isNotBlank(), onClick = { Repo.addSplitMember(newMember); newMember = "" }) {
                        Text("Add")
                    }
                }
                if (Repo.splitMembers.isEmpty()) {
                    Text("Add the people you're sharing costs with, then log who paid for what. " +
                        "Argentum works out who owes whom.", fontSize = 13.sp, color = dim, modifier = Modifier.padding(top = 8.dp))
                }

                if (Repo.splitExpenses.isNotEmpty()) {
                    Text("Who owes whom", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                    if (settle.isEmpty()) Text("Everyone's square ✓", color = IncomeGreen, fontWeight = FontWeight.Medium)
                    settle.forEach { (from, to, amt) ->
                        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${who(from)} → ${who(to)}  ${money(amt)}", fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                                    color = when { to == ME -> IncomeGreen; from == ME -> Brown; else -> MaterialTheme.colorScheme.onSurface })
                                Row {
                                    TextButton(onClick = { Repo.settleSplit(from, to, amt, toLoans = false) }) { Text("Mark paid") }
                                    if (from == ME || to == ME) {
                                        TextButton(onClick = { Repo.settleSplit(from, to, amt, toLoans = true) }) { Text("Move to Loans") }
                                    }
                                }
                            }
                        }
                    }
                    val mine = bal[ME] ?: 0.0
                    Text(
                        when {
                            mine > 0.5 -> "Overall you're owed ${money(mine)}."
                            mine < -0.5 -> "Overall you owe ${money(-mine)}."
                            else -> "You're even."
                        },
                        fontSize = 13.sp, color = dim, modifier = Modifier.padding(top = 4.dp)
                    )
                    Text("Expenses", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                }
            }
            items(Repo.splitExpenses, key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        if (e.settle) {
                            Text("${who(e.payer)} paid ${who(e.among.first())} ${money(e.amount)}", fontWeight = FontWeight.Medium,
                                color = IncomeGreen)
                            Text("Settled up · ${fmtDate(e.time)}", fontSize = 12.sp, color = dim)
                        } else {
                            Text("${e.note.ifBlank { "Expense" }} · ${money(e.amount)}", fontWeight = FontWeight.Medium)
                            Text("Paid by ${who(e.payer)} · split ${e.among.size} ways (${money(e.amount / e.among.size)} each) · ${fmtDate(e.time)}",
                                fontSize = 12.sp, color = dim)
                        }
                    }
                    IconButton(onClick = { Repo.removeSplitExpense(e.id) }) { Icon(Icons.Default.Delete, "Remove") }
                }
                HorizontalDivider()
            }
            if (Repo.splitExpenses.isNotEmpty()) item {
                TextButton(onClick = { clearing = true }, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Clear this split", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (adding) SplitExpenseSheet { adding = false }
    removing?.let { m ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove $m from the group?") },
            text = { Text("Expenses already logged with them stay as they are.") },
            confirmButton = { TextButton(onClick = { Repo.removeSplitMember(m); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } }
        )
    }
    if (clearing) AlertDialog(
        onDismissRequest = { clearing = false },
        title = { Text("Clear this split?") },
        text = { Text("Removes every group expense and settlement here. Your own ledger entries and any loans stay.") },
        confirmButton = { TextButton(onClick = { Repo.clearSplit(); clearing = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SplitExpenseSheet(onDismiss: () -> Unit) {
    val everyone = listOf(ME) + Repo.splitMembers
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var payer by remember { mutableStateOf(ME) }
    val among = remember { mutableStateListOf<String>().apply { addAll(everyone) } }
    var logIt by remember { mutableStateOf(true) }
    var cat by remember { mutableStateOf("Other") }
    val amt = amountText.toDoubleOrNull() ?: 0.0

    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text("Group expense", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount") }, prefix = { Text(Repo.currency) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(note, { note = it }, label = { Text("What for (e.g. pizza)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("Paid by", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                everyone.forEach { m -> FilterChip(payer == m, { payer = m }, { Text(who(m)) }) }
            }
            Text("Split between", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                everyone.forEach { m ->
                    FilterChip(m in among, { if (m in among) among.remove(m) else among.add(m) }, { Text(who(m)) })
                }
            }
            if (among.isNotEmpty() && amt > 0) {
                Text("${money(amt / among.size)} each", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            }
            if (payer == ME) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Also log it as my spend", Modifier.weight(1f))
                    Switch(logIt, { logIt = it })
                }
                if (logIt) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repo.allCategories().forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
                }
            }
            Button(
                onClick = { Repo.addSplitExpense(payer, amt, note.trim(), among.toList(), payer == ME && logIt, cat); onDismiss() },
                enabled = amt > 0 && among.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(52.dp)
            ) { Text("Save") }
        }
    }
}
