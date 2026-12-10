package com.argentum.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoansScreen(onBack: () -> Unit, onSplit: () -> Unit = {}) {
    var tab by remember { mutableStateOf(0) } // 0 = lent to, 1 = borrowed from, 2 = cleared
    var adding by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf<Long?>(null) }
    val df = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val lent = tab == 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Loans") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { TextButton(onClick = onSplit) { Text("Split bills") } }
            )
        },
        floatingActionButton = {
            if (tab != 2) ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(if (lent) "I lent" else "I borrowed") }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Lent to") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Borrowed") })
                Tab(tab == 2, { tab = 2 }, text = { Text("Cleared") })
            }

            if (tab == 2) {
                val cleared = Repo.loans.filter { it.settled }.sortedByDescending { it.settledAt }
                Text(
                    if (cleared.isEmpty()) "Settled loans move here, grouped by the month they were cleared."
                    else "${cleared.size} cleared",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(16.dp)
                )
                val groups = cleared.groupBy { monthFmt.format(it.settledAt) }
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    groups.forEach { (month, ls) ->
                        item(key = "h_$month") {
                            Text(month, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                        items(ls, key = { it.id }) { l ->
                            LoanCard(l, if (l.lent) IncomeGreen else Brown, df, cleared = true) { openId = l.id }
                        }
                    }
                }
            } else {
                val list = Repo.loans.filter { it.lent == lent && !it.settled }.sortedByDescending { it.time }
                val total = list.sumOf { it.outstanding }
                val people = list.map { it.person.trim().lowercase() }.distinct().size
                val accent = if (lent) IncomeGreen else Brown
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(if (lent) "You're owed" else "You owe", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text(money(total), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = accent)
                    Text(
                        if (list.isEmpty()) "All settled" else "across $people ${if (people == 1) "person" else "people"}",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                if (list.isEmpty()) {
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Text(if (lent) "Nobody owes you anything" else "You don't owe anyone", color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(list, key = { it.id }) { l -> LoanCard(l, accent, df, cleared = false) { openId = l.id } }
                    }
                }
            }
        }
    }

    if (adding) LoanSheet(lent) { adding = false }
    openId?.let { id ->
        if (Repo.loans.any { it.id == id }) LoanDetailSheet(id) { openId = null }
    }
}

@Composable
private fun LoanCard(l: Loan, accent: Color, df: SimpleDateFormat, cleared: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(l.person, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(if (cleared) money(l.amount) else money(l.outstanding),
                    fontWeight = FontWeight.Bold, fontSize = 17.sp, color = accent)
            }
            Text(
                buildString {
                    if (cleared) {
                        append(if (l.lent) "Lent to them · " else "Borrowed from them · ")
                        append("cleared ").append(df.format(l.settledAt))
                    } else {
                        append(if (l.lent) "Lent " else "Borrowed ").append(money(l.amount)).append(" · ").append(df.format(l.time))
                    }
                    if (l.note.isNotBlank()) append(" · ").append(l.note)
                },
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 2.dp)
            )
            if (!cleared) dueLabel(l)?.let { label ->
                val d = l.daysOverdue() ?: 0
                Text(label, fontSize = 13.sp, fontWeight = if (d >= 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (d > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 2.dp))
            }
            if (!cleared && l.paid > 0) {
                LinearProgressIndicator(
                    progress = { (l.paid / l.amount).toFloat().coerceIn(0f, 1f) },
                    color = accent, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
                Text("${money(l.paid)} of ${money(l.amount)} ${if (l.lent) "received" else "paid back"}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
