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
fun LoansScreen(onBack: () -> Unit) {
    var tab by remember { mutableStateOf(0) } // 0 = lent to, 1 = borrowed from
    var adding by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf<Long?>(null) }
    val lent = tab == 0
    val list = Repo.loans.filter { it.lent == lent }
        .sortedWith(compareBy<Loan> { it.settled }.thenByDescending { it.time })
    val open = list.filter { !it.settled }
    val total = open.sumOf { it.outstanding }
    val people = open.map { it.person.trim().lowercase() }.distinct().size
    val accent = if (lent) IncomeGreen else Brown
    val df = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Loans") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(if (lent) "I lent" else "I borrowed") }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Lent to") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Borrowed from") })
            }
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(if (lent) "You're owed" else "You owe", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(money(total), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = accent)
                Text(
                    if (open.isEmpty()) "All settled" else "across $people ${if (people == 1) "person" else "people"}",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(if (lent) "Nobody owes you anything yet" else "You haven't borrowed anything",
                        color = Color.Gray)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(list, key = { it.id }) { l -> LoanCard(l, accent, df) { openId = l.id } }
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
private fun LoanCard(l: Loan, accent: Color, df: SimpleDateFormat, onClick: () -> Unit) {
    val dim = if (l.settled) 0.55f else 1f
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(l.person, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim))
                Text(if (l.settled) "Settled ✓" else money(l.outstanding),
                    fontWeight = FontWeight.Bold, fontSize = 17.sp, color = accent.copy(alpha = dim))
            }
            Text(
                buildString {
                    append(if (l.lent) "Lent " else "Borrowed ").append(money(l.amount)).append(" · ").append(df.format(l.time))
                    if (l.note.isNotBlank()) append(" · ").append(l.note)
                },
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f * dim),
                modifier = Modifier.padding(top = 2.dp)
            )
            if (l.paid > 0) {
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
