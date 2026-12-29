package com.argentum.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Txn(
    val id: Long,
    val amount: Double,
    val isIncome: Boolean,
    val note: String,
    val category: String,
    val time: Long,
    val own: Boolean = false, // paid from my own money: left out of the allowance report
)

/** money lent, borrowed or repaid on a loan: kept in the ledger and on the Loans screen, but not counted in the budget */
fun Txn.isLoanFlow(): Boolean =
    (note == "Lent" || note == "Borrowed" || note == "Repaid") &&
        (category.startsWith("Lent to") || category.startsWith("Borrowed from") ||
            category.startsWith("Repaid by") || category.startsWith("Repaid to"))

data class RecurringItem(
    val id: Long,
    val amount: Double,
    val isIncome: Boolean,
    val note: String,
    val category: String,
    val dayOfMonth: Int,
)

data class Repayment(val id: Long, val amount: Double, val time: Long, val txnId: Long)

/** lent = true: you lent money out (they owe you). lent = false: you borrowed (you owe them). */
data class Loan(
    val id: Long,
    val person: String,
    val amount: Double,
    val lent: Boolean,
    val note: String,
    val time: Long,
    val txnId: Long,
    val tracked: Boolean, // also recorded in the ledger / balance
    val payments: List<Repayment>,
    val due: Long = 0L, // 0 = no due date
) {
    val paid get() = payments.sumOf { it.amount }
    val outstanding get() = (amount - paid).coerceAtLeast(0.0)
    val settled get() = outstanding <= 0.005
    val settledAt get() = payments.maxOfOrNull { it.time } ?: time
    /** whole days past the due date; negative = days still to go; null = no due date */
    fun daysOverdue(now: Long = System.currentTimeMillis()): Int? =
        if (due <= 0L) null else ((startOfDay(now) - startOfDay(due)) / DAY_MS).toInt()
}

const val ME = "@me"

/** one thing held back from cash in hand */
data class AsideItem(val label: String, val date: Long?, val amount: Double)

/** A shared cost in a group split. payer / among use ME for yourself. settle = a payment between two people. */
data class SplitExpense(
    val id: Long,
    val payer: String,
    val amount: Double,
    val note: String,
    val time: Long,
    val among: List<String>,
    val txnId: Long,
    val settle: Boolean,
)

fun who(n: String) = if (n == ME) "You" else n

const val UNIT_DAYS = 0
const val UNIT_WEEKS = 1
const val UNIT_MONTHS = 2

fun unitWord(unit: Int) = when (unit) { UNIT_WEEKS -> "week"; UNIT_MONTHS -> "month"; else -> "day" }

/** e.g. "4 months", "1 week", "30 days" */
fun spanLabel(count: Int, unit: Int) = "$count ${unitWord(unit)}" + if (count == 1) "" else "s"

/** End of a span of [count] units from [start]. Months are calendar months, so 15 Jan + 3 months ends 15 Apr. */
fun spreadEnd(start: Long, count: Int, unit: Int): Long = when (unit) {
    UNIT_WEEKS -> start + count * 7 * DAY_MS
    UNIT_MONTHS -> Calendar.getInstance().apply { timeInMillis = start; add(Calendar.MONTH, count) }.timeInMillis
    else -> start + count * DAY_MS
}

/** the part of [amount], spread evenly over [s, e), that falls inside [ps, pe) */
fun overlapShare(amount: Double, s: Long, e: Long, ps: Long, pe: Long): Double {
    val len = (e - s).toDouble()
    if (len <= 0) return 0.0
    val overlap = (minOf(e, pe) - maxOf(s, ps)).coerceAtLeast(0L)
    return amount * overlap / len
}

/** An amount spread evenly over [count] units (days, weeks or months) from a start day, e.g. an advance meant to last 4 months. */
data class Spread(val id: Long, val amount: Double, val count: Int, val unit: Int, val start: Long, val note: String) {
    val end get() = spreadEnd(start, count, unit)
    /** what each unit (day, week or month) receives */
    val perUnit get() = amount / count
    val label get() = spanLabel(count, unit)
}

/** A treat or shared cost: someone paid for you (theyPaid) or you paid for them. */
data class Favor(
    val id: Long,
    val person: String,
    val amount: Double,
    val theyPaid: Boolean,
    val note: String,
    val time: Long,
    val txnId: Long, // linked spend in the ledger, 0 if none
)

/** An independent budget. oneOff = a single pot (party, project) instead of monthly budgets. */
data class Profile(val id: String, val name: String, val oneOff: Boolean, val start: Long, val end: Long)

val CATEGORIES = listOf("Food", "Travel", "Books", "Bills", "Fun", "Health", "Other")
const val POT = "pot"
const val DAY_MS = 86_400_000L

fun startOfDay(t: Long): Long = Calendar.getInstance().apply {
    timeInMillis = t
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

object Repo {
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var appCtx: Context

    // ---------- shared across profiles ----------
    val profiles = mutableStateListOf<Profile>()
    var activeId by mutableStateOf("main")
    var currency by mutableStateOf("₹")
    var darkMode by mutableStateOf(0) // 0 system, 1 light, 2 dark
    var reminderOn by mutableStateOf(true)
    var reminderDay by mutableStateOf(1)
    var reminderHour by mutableStateOf(9)
    var lockOn by mutableStateOf(false)
    var nudgeOn by mutableStateOf(false)
    var nudgeMode by mutableStateOf(0) // 0 when I leave, 1 when I open
    var autofillOn by mutableStateOf(false)
    var spreadDefaultCount by mutableStateOf(30)
    var spreadDefaultUnit by mutableStateOf(UNIT_DAYS)
    var spreadDefaultAmount by mutableStateOf(0.0) // 0 = no default amount
    val customCats = mutableStateListOf<String>()
    var loanRemindersOn by mutableStateOf(true)
    // Behaviour switches
    var countLoans by mutableStateOf(false)
    var countSplit by mutableStateOf(true)
    var showSafe by mutableStateOf(true)
    var showScene by mutableStateOf(true)
    var moodOn by mutableStateOf(true)
    var showLoans by mutableStateOf(true)
    var showPeople by mutableStateOf(true)
    var limitWarn by mutableStateOf(true)
    var autoCat by mutableStateOf(true)

    // ---------- the active profile's data ----------
    val txns = mutableStateListOf<Txn>()
    val recurring = mutableStateListOf<RecurringItem>()
    val loans = mutableStateListOf<Loan>()
    /** period key ("yyyy-MM") -> budget entered for that period */
    val budgets = mutableStateListOf<Pair<String, Double>>()
    val spreads = mutableStateListOf<Spread>()
    val favors = mutableStateListOf<Favor>()
    /** categories that are always "my own money" (kept out of the allowance report) */
    val ownCats = mutableStateListOf<String>()
    /** category -> spending limit per period */
    val catLimits = mutableStateListOf<Pair<String, Double>>()
    val splitMembers = mutableStateListOf<String>()
    val splitExpenses = mutableStateListOf<SplitExpense>()
    var periodStartDay by mutableStateOf(1)
    var rollover by mutableStateOf(false)
    var goalName by mutableStateOf("")
    var goalTarget by mutableStateOf(0.0)
    var goalSaved by mutableStateOf(0.0)
    var lastRecurringKey by mutableStateOf("")

    val active: Profile get() = profiles.firstOrNull { it.id == activeId } ?: Profile("main", "Personal", false, 0L, 0L)
    val oneOff: Boolean get() = active.oneOff
    /** a one-off budget with no end date has no per-day maths */
    val openEnded: Boolean get() = active.oneOff && active.end == 0L

    fun init(ctx: Context) {
        if (this::prefs.isInitialized) return
        appCtx = ctx.applicationContext
        prefs = ctx.applicationContext.getSharedPreferences("argentum", Context.MODE_PRIVATE)
        load()
    }

    // ---------- periods ----------
    fun periodKey(time: Long): String {
        if (oneOff) return POT
        val c = Calendar.getInstance().apply { timeInMillis = time }
        var y = c.get(Calendar.YEAR)
        var m = c.get(Calendar.MONTH)
        if (c.get(Calendar.DAY_OF_MONTH) < periodStartDay) {
            m -= 1
            if (m < 0) { m = 11; y -= 1 }
        }
        return "%04d-%02d".format(y, m + 1)
    }

    fun currentKey() = periodKey(System.currentTimeMillis())

    fun keyIndex(key: String) = key.substring(0, 4).toInt() * 12 + key.substring(5, 7).toInt() - 1
    fun keyFromIndex(i: Int) = "%04d-%02d".format(i / 12, i % 12 + 1)

    fun prevKey(key: String): String = if (key == POT) POT else keyFromIndex(keyIndex(key) - 1)

    fun periodStartMillis(key: String): Long {
        if (key == POT) return startOfDay(if (active.start > 0) active.start else System.currentTimeMillis())
        val y = key.substring(0, 4).toInt()
        val m = key.substring(5, 7).toInt() - 1
        return Calendar.getInstance().apply {
            clear(); set(y, m, minOf(periodStartDay, getActualMaximum(Calendar.DAY_OF_MONTH)), 0, 0, 0)
        }.timeInMillis
    }

    fun periodEndMillis(key: String): Long {
        if (key == POT) {
            return if (active.end > 0) startOfDay(active.end) + DAY_MS
            else startOfDay(System.currentTimeMillis()) + DAY_MS
        }
        val y = key.substring(0, 4).toInt()
        val m = key.substring(5, 7).toInt() - 1
        val c = Calendar.getInstance().apply { clear(); set(y, m, 1, 0, 0, 0); add(Calendar.MONTH, 1) }
        c.set(Calendar.DAY_OF_MONTH, minOf(periodStartDay, c.getActualMaximum(Calendar.DAY_OF_MONTH)))
        return c.timeInMillis
    }

    fun daysLeft(key: String = currentKey()): Int {
        val ms = periodEndMillis(key) - System.currentTimeMillis()
        return maxOf(1, Math.ceil(ms / DAY_MS.toDouble()).toInt())
    }

    // ---------- money maths ----------
    fun manualBudget(key: String): Double? = budgets.firstOrNull { it.first == key }?.second

    /** the part of each spread whose days fall inside this period (a one-off budget gets all of it) */
    fun spreadFor(key: String): Double {
        if (key == POT) return spreads.sumOf { it.amount }
        val ps = periodStartMillis(key)
        val pe = periodEndMillis(key)
        return spreads.sumOf { sp -> overlapShare(sp.amount, sp.start, sp.end, ps, pe) }
    }

    fun budgetFor(key: String): Double? {
        val m = manualBudget(key)
        val s = spreadFor(key)
        return if (m == null && s <= 0.0) null else (m ?: 0.0) + s
    }

    fun spent(key: String) = txns.filter { !it.isIncome && it.inBudget() && periodKey(it.time) == key }.sumOf { it.amount }
    fun earned(key: String) = txns.filter { it.isIncome && it.inBudget() && periodKey(it.time) == key }.sumOf { it.amount }

    /** money available at the start of a period (budget + advance share + optional rollover) */
    fun opening(key: String, depth: Int = 0): Double {
        val b = budgetFor(key) ?: 0.0
        if (!rollover || key == POT || depth > 24) return b
        val pk = prevKey(key)
        if (budgetFor(pk) == null) return b
        return b + remaining(pk, depth + 1).coerceAtLeast(0.0)
    }

    fun total(key: String) = opening(key) + earned(key)
    fun remaining(key: String, depth: Int = 0) = opening(key, depth) + earned(key) - spent(key)
    fun fraction(key: String): Float {
        val t = total(key)
        if (t <= 0) return 0f
        return (remaining(key) / t).toFloat().coerceIn(0f, 1f)
    }
    fun safeToSpend(key: String = currentKey()) = inHand(key) / daysLeft(key)

    // ---------- ledger ----------
    fun setBudget(key: String, amount: Double) {
        budgets.removeAll { it.first == key }
        budgets.add(key to amount)
        save()
    }

    fun add(t: Txn) { txns.add(0, t); txns.sortByDescending { it.time }; save() }

    fun remove(id: Long) {
        txns.removeAll { it.id == id }
        favors.removeAll { it.txnId == id }
        save()
    }

    fun replace(t: Txn) {
        val i = txns.indexOfFirst { it.id == t.id }
        if (i < 0) return
        val old = txns[i]
        txns[i] = t
        if (old.amount > 0 && old.amount != t.amount) {
            val k = t.amount / old.amount
            for (j in favors.indices) if (favors[j].txnId == t.id) favors[j] = favors[j].copy(amount = favors[j].amount * k)
        }
        txns.sortByDescending { it.time }
        save()
    }

    // ---------- categories ----------
    fun allCategories(): List<String> = (CATEGORIES + customCats).distinct()
    fun isOwn(t: Txn) = t.own || t.category in ownCats
    fun limitFor(cat: String): Double? = catLimits.firstOrNull { it.first == cat }?.second
    fun catSpent(key: String, cat: String) =
        txns.filter { !it.isIncome && it.category == cat && periodKey(it.time) == key }.sumOf { it.amount }

    fun setLimit(cat: String, v: Double?) {
        catLimits.removeAll { it.first == cat }
        if (v != null && v > 0) catLimits.add(cat to v)
        save()
    }

    fun setOwnCat(cat: String, own: Boolean) {
        ownCats.remove(cat)
        if (own) ownCats.add(cat)
        save()
    }

    fun addCustomCat(name: String) {
        val n = name.trim()
        if (n.isEmpty() || allCategories().any { it.equals(n, true) }) return
        customCats.add(n); save()
    }

    fun removeCustomCat(name: String) { customCats.remove(name); save() }

    // ---------- amounts spread over days ----------
    fun addSpread(amount: Double, count: Int, unit: Int, start: Long, note: String) {
        if (amount <= 0 || count <= 0) return
        spreads.add(Spread(System.nanoTime(), amount, count, unit, startOfDay(start), note))
        save()
    }

    fun removeSpread(id: Long) { spreads.removeAll { it.id == id }; save() }

    // ---------- loans ----------
    fun addLoan(person: String, amount: Double, lent: Boolean, note: String, tracked: Boolean,
                due: Long = 0L, logPrincipal: Boolean = tracked) {
        val now = System.currentTimeMillis()
        var tx = 0L
        if (logPrincipal) {
            tx = System.nanoTime()
            val label = (if (lent) "Lent to " else "Borrowed from ") + person + (if (note.isNotBlank()) " · $note" else "")
            txns.add(Txn(tx, amount, !lent, if (lent) "Lent" else "Borrowed", label, now))
            txns.sortByDescending { it.time }
        }
        loans.add(0, Loan(System.nanoTime() + 1, person, amount, lent, note, now, tx, tracked, emptyList(), due))
        save()
    }

    fun setLoanDue(loanId: Long, due: Long) {
        val i = loans.indexOfFirst { it.id == loanId }
        if (i >= 0) { loans[i] = loans[i].copy(due = due); save() }
    }

    /** open loans with a due date across every budget (for reminders) */
    fun allDueLoans(): List<Pair<Profile, Loan>> = profiles.flatMap { p ->
        val ls = if (p.id == activeId) loans.toList()
            else readProfile(p.id).optJSONArray("loans")?.let { loansFrom(it) } ?: emptyList()
        ls.filter { !it.settled && it.due > 0 }.map { p to it }
    }

    // ---------- split bills ----------
    fun addSplitMember(name: String) {
        val n = name.trim()
        if (n.isEmpty() || n == ME || splitMembers.any { it.equals(n, true) }) return
        splitMembers.add(n); save()
    }

    fun removeSplitMember(name: String) { splitMembers.remove(name); save() }

    /** if you paid and logInLedger is on, it is also logged as your spend */
    fun addSplitExpense(payer: String, amount: Double, note: String, among: List<String>, logInLedger: Boolean, cat: String) {
        if (amount <= 0 || among.isEmpty()) return
        val now = System.currentTimeMillis()
        var tx = 0L
        if (payer == ME && logInLedger) {
            tx = System.nanoTime()
            txns.add(Txn(tx, amount, false, note.ifBlank { "Group: ${active.name}" }, cat, now))
            txns.sortByDescending { it.time }
        }
        splitExpenses.add(0, SplitExpense(System.nanoTime() + 1, payer, amount, note, now, among, tx, false))
        save()
    }

    fun removeSplitExpense(id: Long) {
        val e = splitExpenses.firstOrNull { it.id == id } ?: return
        if (e.txnId != 0L) txns.removeAll { it.id == e.txnId }
        splitExpenses.removeAll { it.id == id }
        save()
    }

    fun clearSplit() { splitExpenses.clear(); save() }

    /** person -> (paid - share); positive = is owed money */
    fun splitBalances(): Map<String, Double> {
        val b = mutableMapOf<String, Double>()
        splitExpenses.forEach { e ->
            b[e.payer] = (b[e.payer] ?: 0.0) + e.amount
            val share = e.amount / e.among.size
            e.among.forEach { m -> b[m] = (b[m] ?: 0.0) - share }
        }
        return b
    }

    /** fewest payments that settle everyone: (from, to, amount) */
    fun settlements(): List<Triple<String, String, Double>> {
        val bal = splitBalances()
        val debtors = bal.filter { it.value < -0.5 }.map { it.key to -it.value }.sortedByDescending { it.second }.toMutableList()
        val creditors = bal.filter { it.value > 0.5 }.map { it.key to it.value }.sortedByDescending { it.second }.toMutableList()
        val out = mutableListOf<Triple<String, String, Double>>()
        var i = 0; var j = 0
        while (i < debtors.size && j < creditors.size) {
            val pay = minOf(debtors[i].second, creditors[j].second)
            out.add(Triple(debtors[i].first, creditors[j].first, pay))
            debtors[i] = debtors[i].first to debtors[i].second - pay
            creditors[j] = creditors[j].first to creditors[j].second - pay
            if (debtors[i].second < 0.5) i++
            if (creditors[j].second < 0.5) j++
        }
        return out
    }

    /** record a payment that settles (part of) a debt; money you pay or receive goes in the ledger */
    fun settleSplit(from: String, to: String, amount: Double, toLoans: Boolean) {
        val now = System.currentTimeMillis()
        val group = active.name
        if (toLoans) {
            if (to == ME) addLoan(from, amount, lent = true, note = "Split · $group", tracked = true, logPrincipal = false)
            if (from == ME) addLoan(to, amount, lent = false, note = "Split · $group", tracked = false)
        } else {
            if (to == ME) txns.add(Txn(System.nanoTime(), amount, true, "Settled up by $from", "Repaid", now))
            if (from == ME) txns.add(Txn(System.nanoTime(), amount, false, "Settled up with $to", "Repaid", now))
            txns.sortByDescending { it.time }
        }
        splitExpenses.add(0, SplitExpense(System.nanoTime() + 3, from, amount, "Settled up", now, listOf(to), 0L, true))
        save()
    }

    /** Paying back money you borrowed is always logged as an expense. */
    fun addRepayment(loanId: Long, amount: Double) {
        val i = loans.indexOfFirst { it.id == loanId }
        if (i < 0) return
        val l = loans[i]
        val amt = minOf(amount, l.outstanding)
        if (amt <= 0) return
        val now = System.currentTimeMillis()
        var tx = 0L
        if (l.tracked || !l.lent) {
            tx = System.nanoTime()
            txns.add(Txn(tx, amt, l.lent, "Repaid", (if (l.lent) "Repaid by " else "Repaid to ") + l.person, now))
            txns.sortByDescending { it.time }
        }
        loans[i] = l.copy(payments = l.payments + Repayment(System.nanoTime() + 2, amt, now, tx))
        save()
    }

    fun removeRepayment(loanId: Long, payId: Long) {
        val i = loans.indexOfFirst { it.id == loanId }
        if (i < 0) return
        val l = loans[i]
        val p = l.payments.firstOrNull { it.id == payId } ?: return
        if (p.txnId != 0L) txns.removeAll { it.id == p.txnId }
        loans[i] = l.copy(payments = l.payments.filter { it.id != payId })
        save()
    }

    fun removeLoan(loanId: Long) {
        val l = loans.firstOrNull { it.id == loanId } ?: return
        val ids = (listOf(l.txnId) + l.payments.map { it.txnId }).filter { it != 0L }.toSet()
        txns.removeAll { it.id in ids }
        loans.removeAll { it.id == loanId }
        save()
    }

    // ---------- people ----------
    fun knownPeople(): List<String> =
        (favors.sortedByDescending { it.time }.map { it.person } + loans.sortedByDescending { it.time }.map { it.person })
            .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    fun addFavor(f: Favor) { favors.add(0, f); save() }
    fun removeFavor(id: Long) { favors.removeAll { it.id == id }; save() }

    /** split a spend between the people you paid for (and yourself, if you had a share) */
    fun tagSpend(t: Txn, people: List<String>, inclMe: Boolean) {
        if (people.isEmpty() || t.amount <= 0) return
        val share = t.amount / (people.size + if (inclMe) 1 else 0)
        people.forEachIndexed { k, p ->
            favors.add(0, Favor(System.nanoTime() + k, p, share, false, t.note.ifBlank { t.category }, t.time, t.id))
        }
        save()
    }

    // ---------- recurring ----------
    /** "itemId|periodKey" for each recurring entry already posted to the ledger */
    val postedRec = mutableStateListOf<String>()

    // what "cash in hand" holds back (per budget)
    var asideRecurring by mutableStateOf(true)
    var asideLoans by mutableStateOf(false)
    var asideLoansDueOnly by mutableStateOf(true)
    var asideSplit by mutableStateOf(false)
    var asideFixed by mutableStateOf(0.0)
    var asideFixedLabel by mutableStateOf("")

    private fun recTag(r: RecurringItem, key: String) = "${r.id}|$key"

    /** the date this item falls on inside a monthly period */
    fun recurringDate(r: RecurringItem, key: String): Long {
        val start = periodStartMillis(key)
        val c = Calendar.getInstance().apply { timeInMillis = start }
        c.set(Calendar.DAY_OF_MONTH, minOf(r.dayOfMonth, c.getActualMaximum(Calendar.DAY_OF_MONTH)))
        if (c.timeInMillis < start) {
            c.set(Calendar.DAY_OF_MONTH, 1); c.add(Calendar.MONTH, 1)
            c.set(Calendar.DAY_OF_MONTH, minOf(r.dayOfMonth, c.getActualMaximum(Calendar.DAY_OF_MONTH)))
        }
        return c.timeInMillis
    }

    /** a new item starts from its next due date, so nothing is back-posted */
    fun addRecurring(r: RecurringItem) {
        recurring.add(r)
        if (!oneOff) {
            val key = currentKey()
            if (recurringDate(r, key) <= System.currentTimeMillis()) postedRec.add(recTag(r, key))
        }
        save()
    }

    fun removeRecurring(id: Long) { recurring.removeAll { it.id == id }; save() }

    /** post each recurring entry on its own due day (once per period) */
    fun applyRecurring() {
        if (oneOff) return
        val key = currentKey()
        if (budgetFor(key) == null) return
        var changed = false
        if (lastRecurringKey == key) {
            // older versions posted the whole month up front: don't post this month's again
            recurring.forEach { r -> if (recTag(r, key) !in postedRec) postedRec.add(recTag(r, key)) }
            lastRecurringKey = ""
            changed = true
        }
        val now = System.currentTimeMillis()
        recurring.forEach { r ->
            val tag = recTag(r, key)
            val date = recurringDate(r, key)
            if (tag !in postedRec && date <= now) {
                txns.add(Txn(System.nanoTime(), r.amount, r.isIncome, r.note.ifBlank { r.category }, r.category, date))
                postedRec.add(tag)
                changed = true
            }
        }
        val prev = prevKey(key)
        if (postedRec.removeAll { !it.endsWith("|$key") && !it.endsWith("|$prev") }) changed = true
        if (changed) { txns.sortByDescending { it.time }; save() }
    }

    /** recurring expenses still to come this period, with their dates */
    fun upcomingRecurring(key: String = currentKey()): List<Pair<RecurringItem, Long>> {
        if (oneOff || key != currentKey()) return emptyList()
        return recurring.filter { !it.isIncome && recTag(it, key) !in postedRec }
            .map { it to recurringDate(it, key) }.sortedBy { it.second }
    }

    /** everything held back from cash in hand this period, per the Cash in hand settings */
    fun asideItems(key: String = currentKey()): List<AsideItem> {
        if (key != currentKey()) return emptyList()
        val out = mutableListOf<AsideItem>()
        if (asideFixed > 0) out.add(AsideItem(asideFixedLabel.ifBlank { "Kept aside" }, null, asideFixed))
        if (asideRecurring) upcomingRecurring(key).forEach { (r, d) -> out.add(AsideItem(r.note.ifBlank { r.category }, d, r.amount)) }
        if (asideLoans) {
            val end = periodEndMillis(key)
            loans.filter { !it.lent && !it.settled && (!asideLoansDueOnly || (it.due > 0 && it.due < end)) }
                .sortedBy { if (it.due > 0) it.due else Long.MAX_VALUE }
                .forEach { out.add(AsideItem("Owe ${it.person}", it.due.takeIf { d -> d > 0 }, it.outstanding)) }
        }
        if (asideSplit) {
            val owe = -(splitBalances()[ME] ?: 0.0)
            if (owe > 0.5) out.add(AsideItem("Split bills you owe", null, owe))
        }
        return out
    }

    fun setAside(key: String = currentKey()) = asideItems(key).sumOf { it.amount }

    /** what you can actually spend: balance minus recurring bills still due this period */
    fun inHand(key: String = currentKey()) = remaining(key) - setAside(key)

    fun handFraction(key: String = currentKey()): Float {
        val t = total(key)
        if (t <= 0) return 0f
        return (inHand(key) / t).toFloat().coerceIn(0f, 1f)
    }

    // ---------- profiles ----------
    fun readProfile(id: String): JSONObject =
        prefs.getString("p_$id", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()

    fun switchProfile(id: String) {
        if (id == activeId || profiles.none { it.id == id }) return
        save()
        activeId = id
        loadProfile(readProfile(id))
        save()
    }

    fun createProfile(name: String, oneOff: Boolean, end: Long) {
        val id = "p" + System.currentTimeMillis()
        profiles.add(Profile(id, name, oneOff, startOfDay(System.currentTimeMillis()), end))
        switchProfile(id)
    }

    fun renameProfile(id: String, name: String) {
        val i = profiles.indexOfFirst { it.id == id }
        if (i >= 0) { profiles[i] = profiles[i].copy(name = name); save() }
    }

    fun setProfileEnd(id: String, end: Long) {
        val i = profiles.indexOfFirst { it.id == id }
        if (i >= 0) { profiles[i] = profiles[i].copy(end = end); save() }
    }

    fun deleteProfile(id: String) {
        if (id == activeId || profiles.size <= 1) return
        profiles.removeAll { it.id == id }
        prefs.edit().remove("p_$id").apply()
        save()
    }

    /** the only link between profiles: an expense here and matching income there */
    fun transferTo(toId: String, amount: Double, note: String) {
        val target = profiles.firstOrNull { it.id == toId } ?: return
        if (toId == activeId || amount <= 0) return
        val now = System.currentTimeMillis()
        val extra = if (note.isNotBlank()) " · $note" else ""
        add(Txn(System.nanoTime(), amount, false, "To ${target.name}$extra", "Transfer", now))
        val o = readProfile(toId)
        val arr = o.optJSONArray("txns") ?: JSONArray().also { o.put("txns", it) }
        arr.put(txnJson(Txn(System.nanoTime() + 1, amount, true, "From ${active.name}$extra", "Transfer", now)))
        prefs.edit().putString("p_$toId", o.toString()).apply()
    }

    private fun ensureProfiles() {
        if (profiles.isEmpty()) profiles.add(Profile("main", "Personal", false, 0L, 0L))
        if (profiles.none { it.id == activeId }) activeId = profiles.first().id
    }

    // ---------- persistence ----------
    fun save() {
        prefs.edit()
            .putString("global", globalJson().toString())
            .putString("p_$activeId", profileJson().toString())
            .apply()
        runCatching { ArgentumWidget.refresh(appCtx) }
    }

    private fun load() {
        val g = prefs.getString("global", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (g != null) {
            loadGlobal(g)
            ensureProfiles()
            loadProfile(readProfile(activeId))
        } else {
            // first run after the profiles update: old single-budget data becomes the "Personal" profile
            val old = prefs.getString("data", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
            loadGlobal(old)
            ensureProfiles()
            loadProfile(old)
            save()
        }
    }

    /** full backup: settings plus every profile */
    fun toJson(): JSONObject {
        save()
        val ps = JSONObject()
        profiles.forEach { ps.put(it.id, readProfile(it.id)) }
        return JSONObject().put("v", 2).put("global", globalJson()).put("profiles", ps)
    }

    fun fromJson(o: JSONObject) {
        if (o.has("global")) {
            loadGlobal(o.getJSONObject("global"))
            val ps = o.optJSONObject("profiles") ?: JSONObject()
            val ed = prefs.edit()
            ps.keys().forEach { k -> ed.putString("p_$k", ps.getJSONObject(k).toString()) }
            ed.apply()
            ensureProfiles()
            loadProfile(readProfile(activeId))
        } else {
            // older single-budget backup: settings + data go into the current profile
            loadGlobal(o)
            ensureProfiles()
            loadProfile(o)
        }
    }

    fun csv(): String {
        val sb = StringBuilder("date,type,amount,category,note\n")
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        txns.sortedBy { it.time }.forEach {
            sb.append(f.format(it.time)).append(',').append(if (it.isIncome) "income" else "expense").append(',')
                .append(it.amount).append(',').append(it.category).append(',')
                .append('"').append(it.note.replace("\"", "\"\"")).append("\"\n")
        }
        return sb.toString()
    }
}

fun money(v: Double): String {
    val neg = v < 0
    val s = "%,.2f".format(Math.abs(v)).removeSuffix(".00")
    return (if (neg) "-" else "") + Repo.currency + s
}
