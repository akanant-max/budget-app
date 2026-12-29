package com.argentum.app

import androidx.compose.foundation.horizontalScroll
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
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanSheet(lent: Boolean, onDismiss: () -> Unit) {
    var person by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var tracked by remember { mutableStateOf(true) }
    var due by remember { mutableStateOf(0L) }
    var pickingDue by remember { mutableStateOf(false) }
    val amt = amountText.toDoubleOrNull() ?: 0.0
    val known = remember { Repo.loans.map { it.person.trim() }.filter { it.isNotEmpty() }.distinct().take(10) }

    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text(if (lent) "I lent money" else "I borrowed money", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(person, { person = it }, label = { Text(if (lent) "Lent to" else "Borrowed from") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            if (known.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    known.forEach { n -> FilterChip(person == n, { person = n }, { Text(n) }) }
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount") }, prefix = { Text(Repo.currency) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Update my balance")
                    Text(
                        if (lent) "Logs it as money going out now, and repayments as money coming in."
                        else "Logs it as money coming in now. Paying it back is always logged as an expense.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Switch(tracked, { tracked = it })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (due > 0) "Due ${fmtDate(due)}" else "No due date", Modifier.weight(1f))
                if (due > 0) TextButton(onClick = { due = 0L }) { Text("Clear") }
                TextButton(onClick = { pickingDue = true }) { Text(if (due > 0) "Change" else "Set due date") }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { Repo.addLoan(person.trim(), amt, lent, note.trim(), tracked, due); onDismiss() },
                enabled = person.isNotBlank() && amt > 0,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Save") }
        }
    }
    if (pickingDue) PickDate(if (due > 0) due else System.currentTimeMillis() + 7 * DAY_MS, { due = it }) { pickingDue = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailSheet(id: Long, onDismiss: () -> Unit) {
    val loan = Repo.loans.firstOrNull { it.id == id } ?: return
    var amountText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickingDue by remember { mutableStateOf(false) }
    val df = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val accent = if (loan.lent) IncomeGreen else Brown
    val amt = amountText.toDoubleOrNull() ?: 0.0

    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text(loan.person, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text(
                (if (loan.lent) "Lent " else "Borrowed ") + money(loan.amount) + " on " + df.format(loan.time) +
                    (if (loan.note.isNotBlank()) " · ${loan.note}" else ""),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(10.dp))
            Text(if (loan.settled) "Settled ✓" else money(loan.outstanding) + (if (loan.lent) " still owed to you" else " still to pay"),
                fontSize = 24.sp, fontWeight = FontWeight.Bold, color = accent)
            if (loan.paid > 0) {
                LinearProgressIndicator(
                    progress = { (loan.paid / loan.amount).toFloat().coerceIn(0f, 1f) },
                    color = accent, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                )
            }

            if (!loan.settled) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val d = loan.daysOverdue()
                    Text(
                        dueLabel(loan) ?: "No due date", Modifier.weight(1f),
                        color = if (d != null && d > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    if (loan.due > 0) TextButton(onClick = { Repo.setLoanDue(loan.id, 0L) }) { Text("Clear") }
                    TextButton(onClick = { pickingDue = true }) { Text(if (loan.due > 0) "Change" else "Set due date") }
                }
            }

            if (loan.payments.isNotEmpty()) {
                Text(if (loan.lent) "Received back" else "Paid back", fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp))
                loan.payments.sortedByDescending { it.time }.forEach { p ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(df.format(p.time), Modifier.weight(1f))
                        Text(money(p.amount), fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { Repo.removeRepayment(loan.id, p.id) }) {
                            Icon(Icons.Default.Delete, "Remove payment")
                        }
                    }
                }
            }

            if (!loan.settled) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (loan.lent) "Amount received" else "Amount I paid back") },
                    prefix = { Text(Repo.currency) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { Repo.addRepayment(loan.id, amt); amountText = "" },
                    enabled = amt > 0, modifier = Modifier.fillMaxWidth().height(50.dp)
                ) { Text(if (loan.lent) "Record repayment" else "Record payment") }
                TextButton(
                    onClick = { Repo.addRepayment(loan.id, loan.outstanding) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Settle in full (${money(loan.outstanding)})") }
            }

            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete this loan", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (pickingDue) PickDate(if (loan.due > 0) loan.due else System.currentTimeMillis() + 7 * DAY_MS,
        { Repo.setLoanDue(loan.id, it) }) { pickingDue = false }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this loan?") },
        text = {
            Text(if (loan.tracked) "This also removes its entries from your ledger and balance."
            else "This removes the loan and its repayment history.")
        },
        confirmButton = {
            TextButton(onClick = { Repo.removeLoan(loan.id); confirmDelete = false; onDismiss() }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
}

/** "Due 12 Jan 2027", "Due today", "Overdue by 3 days"; null if no due date */
fun dueLabel(l: Loan): String? {
    val d = l.daysOverdue() ?: return null
    return when {
        d > 0 -> "Overdue by $d day${if (d == 1) "" else "s"}"
        d == 0 -> "Due today"
        d == -1 -> "Due tomorrow"
        else -> "Due ${fmtDate(l.due)}"
    }
}
