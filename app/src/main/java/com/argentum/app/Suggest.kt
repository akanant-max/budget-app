package com.argentum.app

/** words that point to a category before there is any history to learn from */
private val KEYWORDS = mapOf(
    "Travel" to "metro train bus auto cab uber ola rapido rickshaw toto ticket flight petrol fuel",
    "Bills" to "airtel jio vi recharge wifi internet electricity bijli rent laundry bill",
    "Food" to "pepsi coke chai tea coffee dosa pizza burger momo biryani roll maggi samosa sandwich panipuri pakoda dinner lunch breakfast snack canteen mess cafe",
    "Fun" to "spotify netflix hotstar youtube movie game steam perfume",
    "Health" to "medicine pharmacy chemist doctor clinic",
    "Books" to "book books notebook xerox photocopy stationery pen",
).mapValues { it.value.split(" ").toSet() }

private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }.toSet()

/**
 * The category a note most likely belongs to, or null if nothing matches.
 * Other is the preselected chip and Food used to be, so past entries under either are weak evidence:
 * any other past choice wins, then the keyword list, then past entries.
 */
fun suggestCategory(note: String): String? {
    val w = words(note)
    if (w.isEmpty()) return null
    val cats = Repo.allCategories()
    val past = Repo.txns.filter { !it.isIncome && it.category in cats }.sortedByDescending { it.time }
    val text = note.trim()
    val same = past.filter { it.note.trim().equals(text, ignoreCase = true) }
    val similar = same.ifEmpty { past.filter { words(it.note).any { x -> x in w } } }
    similar.firstOrNull { it.category != "Food" && it.category != "Other" }?.let { return it.category }
    KEYWORDS.entries.firstOrNull { (cat, keys) -> cat in cats && keys.any { it in w } }?.let { return it.key }
    return similar.firstOrNull()?.category
}
