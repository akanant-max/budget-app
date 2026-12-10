package com.argentum.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** "Food: ₹800 of ₹2,000 left" for the spend sheet, coloured by how much is left; null if no limit */
fun limitLine(cat: String, extra: Double, key: String = Repo.currentKey()): Pair<String, Float>? {
    val lim = Repo.limitFor(cat) ?: return null
    val used = Repo.catSpent(key, cat) + extra
    val left = lim - used
    val per = if (key == POT) "" else " this month"
    val text = if (left >= 0) "$cat: ${money(left)} of ${money(lim)} left$per"
        else "$cat: ${money(-left)} over its ${money(lim)} limit$per"
    return text to (left / lim).toFloat().coerceIn(0f, 1f)
}

@Composable
fun CategoriesSection() {
    var editing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val key = Repo.currentKey()

    Section("Categories, limits & own money")
    Repo.allCategories().forEach { c ->
        val lim = Repo.limitFor(c)
        Row(Modifier.fillMaxWidth().clickable { editing = c }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(c, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            if (c in Repo.ownCats) {
                Text("own  ", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                lim?.let { "${money(Repo.catSpent(key, c))} / ${money(it)}" } ?: "no limit",
                fontSize = 13.sp,
                color = lim?.let { moodColor(((it - Repo.catSpent(key, c)) / it).toFloat().coerceIn(0f, 1f)) }
                    ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
    }
    Text("Tap a category to set a limit, or mark it as paid from your own money so it stays out of the allowance report.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    TextButton(onClick = { adding = true }) { Text("+ Add a category") }

    editing?.let { c -> CategoryDialog(c) { editing = null } }
    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New category") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Name (e.g. Protein)") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { Repo.addCustomCat(name); adding = false }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun CategoryDialog(cat: String, onDone: () -> Unit) {
    var limText by remember { mutableStateOf(Repo.limitFor(cat)?.let { numText(it) } ?: "") }
    var own by remember { mutableStateOf(cat in Repo.ownCats) }
    val custom = cat in Repo.customCats
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(cat) },
        text = {
            Column {
                OutlinedTextField(
                    limText, { limText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (Repo.oneOff) "Limit for this budget" else "Monthly limit") },
                    placeholder = { Text("No limit") }, prefix = { Text(Repo.currency) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Paid from my own money")
                        Text("Left out of the allowance report", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                    Switch(own, { own = it })
                }
                if (custom) {
                    TextButton(onClick = { Repo.removeCustomCat(cat); Repo.setLimit(cat, null); Repo.setOwnCat(cat, false); onDone() }) {
                        Text("Delete category", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Repo.setLimit(cat, limText.toDoubleOrNull())
                Repo.setOwnCat(cat, own)
                onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}
