package com.argentum.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Rapport(val gave: Double, val got: Double, val gaveCount: Int, val gotCount: Int)
data class Verdict(val title: String, val line: String, val color: Color)

private fun samePerson(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

fun rapport(person: String, since: Long): Rapport {
    val fs = Repo.favors.filter { samePerson(it.person, person) && it.time >= since }
    val gave = fs.filter { !it.theyPaid }
    val got = fs.filter { it.theyPaid }
    return Rapport(gave.sumOf { it.amount }, got.sumOf { it.amount }, gave.size, got.size)
}

fun lastExchange(person: String): Long? =
    Repo.favors.filter { samePerson(it.person, person) }.maxOfOrNull { it.time }

/** warm = recent and balanced; lopsided either way says who's carrying whom; quiet for 60+ days = cold */
fun verdict(r: Rapport, lastEver: Long?): Verdict {
    val total = r.gave + r.got
    if (total <= 0) return Verdict("Nothing logged", "No treats either way in this period.", Color.Gray)
    val share = r.got / total
    val diff = Math.abs(r.got - r.gave)
    val balance = when {
        share >= 0.65 -> "They've covered ${money(diff)} more than you. Your turn to treat them."
        share <= 0.35 -> "You've covered ${money(diff)} more than they have."
        else -> "You two give about equally."
    }
    val quietDays = lastEver?.let { ((System.currentTimeMillis() - it) / DAY_MS).toInt() } ?: 0
    if (quietDays > 60) return Verdict("Gone cold", "Nothing between you for $quietDays days. $balance", Color(0xFF5B8DB8))
    return when {
        share >= 0.65 -> Verdict("They're generous with you", balance, Color(0xFFE08A1E))
        share <= 0.35 -> Verdict("One-sided: you're covering", balance, Color(0xFF8A8F98))
        else -> Verdict("Warm and even", balance, Color(0xFF2EB872))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(onBack: () -> Unit) {
    var selected by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var logging by remember { mutableStateOf(false) }
    BackHandler(enabled = selected != null) { selected = null }
    val people = Repo.knownPeople().filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(selected ?: "People") },
                navigationIcon = {
                    IconButton(onClick = { if (selected != null) selected = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { logging = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Log a treat") }
            )
        }
    ) { pad ->
        val sel = selected
        if (sel != null) {
            PersonDetail(sel, Modifier.padding(pad))
        } else {
            Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
                OutlinedTextField(query, { query = it }, placeholder = { Text("Search a name") },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Text("Pick someone to see how things stand between you.", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 8.dp))
                if (people.isEmpty()) {
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Text(
                            "When you pay for someone, tag them on the spend (\"Paid for someone?\"). " +
                                "When someone pays for you, tap \"Log a treat\". Then ask here about anyone.",
                            textAlign = TextAlign.Center, color = Color.Gray, modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        items(people, key = { it.lowercase() }) { n ->
                            ListItem(
                                headlineContent = { Text(n) },
                                supportingContent = { lastExchange(n)?.let { Text("Last treat: ${fmtDate(it)}") } },
                                modifier = Modifier.clickable { selected = n }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
    if (logging) ExchangeSheet(selected ?: "") { logging = false }
}

@Composable
private fun PersonDetail(name: String, modifier: Modifier) {
    var window by remember { mutableStateOf(0) } // 0 all time, 1 six months, 2 three months
    val now = System.currentTimeMillis()
    val since = when (window) { 1 -> now - 182 * DAY_MS; 2 -> now - 91 * DAY_MS; else -> 0L }
    val r = rapport(name, since)
    val last = lastExchange(name)
    val v = verdict(r, last)
    val history = Repo.favors.filter { samePerson(it.person, name) && it.time >= since }.sortedByDescending { it.time }
    val open = Repo.loans.filter { !it.settled && samePerson(it.person, name) }
    val owedToMe = open.filter { it.lent }.sumOf { it.outstanding }
    val iOwe = open.filter { !it.lent }.sumOf { it.outstanding }
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    LazyColumn(modifier.padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(window == 0, { window = 0 }, { Text("All time") })
                FilterChip(window == 1, { window = 1 }, { Text("6 months") })
                FilterChip(window == 2, { window = 2 }, { Text("3 months") })
            }
            Text(v.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = v.color,
                modifier = Modifier.padding(top = 10.dp))
            Text(v.line, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(16.dp))
            if (r.gave + r.got > 0) {
                Row(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp))) {
                    if (r.got > 0) Box(Modifier.weight(r.got.toFloat()).fillMaxHeight().background(IncomeGreen))
                    if (r.gave > 0) Box(Modifier.weight(r.gave.toFloat()).fillMaxHeight().background(Brown))
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text("They covered you", Modifier.weight(1f), fontSize = 12.sp, color = IncomeGreen)
                    Text("You covered them", fontSize = 12.sp, color = Brown)
                }
                Spacer(Modifier.height(12.dp))
            }
            Text("They paid for you: ${money(r.got)} · ${r.gotCount} ${if (r.gotCount == 1) "time" else "times"}")
            Text("You paid for them: ${money(r.gave)} · ${r.gaveCount} ${if (r.gaveCount == 1) "time" else "times"}")
            last?.let {
                val d = ((now - it) / DAY_MS).toInt()
                Text("Last treat: ${fmtDate(it)} · " + if (d == 0) "today" else "$d days ago", color = dim, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp))
            }
            if (owedToMe > 0) Text("They also owe you ${money(owedToMe)} in loans.", color = dim, fontSize = 13.sp)
            if (iOwe > 0) Text("You also owe them ${money(iOwe)} in loans.", color = dim, fontSize = 13.sp)
            if (history.isNotEmpty()) {
                Text("History", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
            }
        }
        items(history, key = { it.id }) { f ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text((if (f.theyPaid) "They paid · " else "You paid · ") + money(f.amount),
                        color = if (f.theyPaid) IncomeGreen else Brown, fontWeight = FontWeight.Medium)
                    Text(fmtDate(f.time) + if (f.note.isNotBlank()) " · ${f.note}" else "", fontSize = 12.sp, color = dim)
                }
                IconButton(onClick = { Repo.removeFavor(f.id) }) { Icon(Icons.Default.Delete, "Remove") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExchangeSheet(initialPerson: String, onDismiss: () -> Unit) {
    var person by remember { mutableStateOf(initialPerson) }
    var theyPaid by remember { mutableStateOf(true) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var logSpend by remember { mutableStateOf(true) }
    var cat by remember { mutableStateOf("Other") }
    val known = remember { Repo.knownPeople() }
    val amt = amountText.toDoubleOrNull() ?: 0.0

    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text("Log a treat", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(theyPaid, { theyPaid = true }, { Text("They paid for me") })
                FilterChip(!theyPaid, { theyPaid = false }, { Text("I paid for them") })
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(person, { person = it }, label = { Text("Who") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            if (known.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    known.forEach { n -> FilterChip(samePerson(person, n), { person = n }, { Text(n) }) }
                }
            }
            OutlinedTextField(
                amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text(if (theyPaid) "Roughly how much" else "Amount") },
                prefix = { Text(Repo.currency) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(note, { note = it }, label = { Text("What was it? (optional)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            if (theyPaid) {
                Text("This doesn't touch your balance. It's only so you remember.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Also log it as my spend", Modifier.weight(1f))
                    Switch(logSpend, { logSpend = it })
                }
                if (logSpend) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Repo.allCategories().forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    val who = person.trim()
                    var tx = 0L
                    if (!theyPaid && logSpend) {
                        val t = Txn(System.nanoTime(), amt, false, note.trim().ifBlank { "For $who" }, cat, now)
                        Repo.add(t); tx = t.id
                    }
                    Repo.addFavor(Favor(System.nanoTime() + 1, who, amt, theyPaid, note.trim(), now, tx))
                    onDismiss()
                },
                enabled = person.isNotBlank() && amt > 0,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Save") }
        }
    }
}
