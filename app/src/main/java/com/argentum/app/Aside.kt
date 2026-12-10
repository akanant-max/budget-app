package com.argentum.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Settings: what Home's "cash in hand" holds back */
@Composable
fun AsideSection() {
    var fixedText by remember(Repo.activeId) { mutableStateOf(numText(Repo.asideFixed)) }
    var fixedLabel by remember(Repo.activeId) { mutableStateOf(Repo.asideFixedLabel) }
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    Section("Cash in hand")
    Text("Home shows your money minus what you tick here.", fontSize = 12.sp, color = dim)
    if (!Repo.oneOff) {
        SwitchRow("Upcoming recurring bills", Repo.asideRecurring) { Repo.asideRecurring = it; Repo.save() }
    }
    SwitchRow("Loans I owe", Repo.asideLoans) { Repo.asideLoans = it; Repo.save() }
    if (Repo.asideLoans) {
        Row(Modifier.padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(Repo.asideLoansDueOnly, { Repo.asideLoansDueOnly = true; Repo.save() },
                { Text(if (Repo.oneOff) "Only ones with a due date" else "Only ones due this month") })
            FilterChip(!Repo.asideLoansDueOnly, { Repo.asideLoansDueOnly = false; Repo.save() }, { Text("All of them") })
        }
    }
    SwitchRow("What I owe in split bills", Repo.asideSplit) { Repo.asideSplit = it; Repo.save() }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        OutlinedTextField(
            fixedText, {
                fixedText = it.filter { c -> c.isDigit() || c == '.' }
                Repo.asideFixed = fixedText.toDoubleOrNull() ?: 0.0; Repo.save()
            },
            label = { Text("Keep aside") }, prefix = { Text(Repo.currency) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            fixedLabel, { fixedLabel = it; Repo.asideFixedLabel = it.trim(); Repo.save() },
            label = { Text("For (e.g. guitar)") }, singleLine = true, modifier = Modifier.weight(1f)
        )
    }
    Text("A fixed amount you don't want to touch this ${if (Repo.oneOff) "budget" else "month"}, like savings.",
        fontSize = 12.sp, color = dim)
}
