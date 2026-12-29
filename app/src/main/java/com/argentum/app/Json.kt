package com.argentum.app

import org.json.JSONArray
import org.json.JSONObject

fun txnJson(t: Txn): JSONObject = JSONObject()
    .put("id", t.id).put("a", t.amount).put("in", t.isIncome)
    .put("n", t.note).put("c", t.category).put("t", t.time).put("own", t.own)

fun txnFrom(o: JSONObject) = Txn(
    o.getLong("id"), o.getDouble("a"), o.getBoolean("in"),
    o.optString("n"), o.optString("c", "Other"), o.getLong("t"), o.optBoolean("own", false)
)

fun loansFrom(a: JSONArray): List<Loan> = (0 until a.length()).map { i ->
    a.getJSONObject(i).let { j ->
        val pays = j.optJSONArray("pay")?.let { pa ->
            (0 until pa.length()).map { k ->
                pa.getJSONObject(k).let { Repayment(it.getLong("id"), it.getDouble("a"), it.getLong("t"), it.optLong("tx", 0L)) }
            }
        } ?: emptyList()
        Loan(j.getLong("id"), j.getString("p"), j.getDouble("a"), j.getBoolean("l"),
            j.optString("n"), j.getLong("t"), j.optLong("tx", 0L), j.optBoolean("tr", false), pays, j.optLong("due", 0L))
    }
}

private fun strings(a: JSONArray?): List<String> = a?.let { (0 until it.length()).map { i -> it.getString(i) } } ?: emptyList()

/** settings shared by all profiles, plus the profile list */
fun Repo.globalJson(): JSONObject = JSONObject().apply {
    put("currency", currency); put("dark", darkMode)
    put("remOn", reminderOn); put("remDay", reminderDay); put("remHour", reminderHour)
    put("lock", lockOn); put("nudgeOn", nudgeOn); put("nudgeMode", nudgeMode); put("autofillOn", autofillOn)
    put("spreadDays", spreadDefaultCount); put("spreadUnit", spreadDefaultUnit); put("spreadAmount", spreadDefaultAmount)
    put("customCats", JSONArray(customCats.toList())); put("loanRem", loanRemindersOn)
    put("countLoans", countLoans); put("countSplit", countSplit); put("showSafe", showSafe)
    put("showScene", showScene); put("moodOn", moodOn); put("showLoans", showLoans)
    put("showPeople", showPeople); put("limitWarn", limitWarn); put("autoCat", autoCat)
    put("active", activeId)
    put("profiles", JSONArray().also { a ->
        profiles.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("oneOff", it.oneOff)
                .put("start", it.start).put("end", it.end))
        }
    })
}

fun Repo.loadGlobal(o: JSONObject) {
    currency = o.optString("currency", "₹"); darkMode = o.optInt("dark", 0)
    reminderOn = o.optBoolean("remOn", true); reminderDay = o.optInt("remDay", 1)
    reminderHour = o.optInt("remHour", 9); lockOn = o.optBoolean("lock", false)
    nudgeOn = o.optBoolean("nudgeOn", false); nudgeMode = o.optInt("nudgeMode", 0)
    autofillOn = o.optBoolean("autofillOn", false)
    spreadDefaultCount = o.optInt("spreadDays", 30).coerceAtLeast(1)
    spreadDefaultUnit = o.optInt("spreadUnit", UNIT_DAYS)
    spreadDefaultAmount = o.optDouble("spreadAmount", 0.0)
    customCats.clear(); customCats.addAll(strings(o.optJSONArray("customCats")))
    loanRemindersOn = o.optBoolean("loanRem", true)
    countLoans = o.optBoolean("countLoans", false); countSplit = o.optBoolean("countSplit", true)
    showSafe = o.optBoolean("showSafe", true); showScene = o.optBoolean("showScene", true)
    moodOn = o.optBoolean("moodOn", true); showLoans = o.optBoolean("showLoans", true)
    showPeople = o.optBoolean("showPeople", true); limitWarn = o.optBoolean("limitWarn", true)
    autoCat = o.optBoolean("autoCat", true)
    o.optJSONArray("profiles")?.let { a ->
        profiles.clear()
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            profiles.add(Profile(it.getString("id"), it.optString("name", "Budget"), it.optBoolean("oneOff", false),
                it.optLong("start", 0L), it.optLong("end", 0L)))
        }
    }
    if (o.has("active")) activeId = o.getString("active")
}

/** everything that belongs to one profile */
fun Repo.profileJson(): JSONObject = JSONObject().apply {
    put("v", 2)
    put("txns", JSONArray().also { a -> txns.forEach { a.put(txnJson(it)) } })
    put("recurring", JSONArray().also { a ->
        recurring.forEach {
            a.put(JSONObject().put("id", it.id).put("a", it.amount).put("in", it.isIncome)
                .put("n", it.note).put("c", it.category).put("d", it.dayOfMonth))
        }
    })
    put("loans", JSONArray().also { a ->
        loans.forEach { l ->
            a.put(JSONObject().put("id", l.id).put("p", l.person).put("a", l.amount).put("l", l.lent)
                .put("n", l.note).put("t", l.time).put("tx", l.txnId).put("tr", l.tracked).put("due", l.due)
                .put("pay", JSONArray().also { pa ->
                    l.payments.forEach { r ->
                        pa.put(JSONObject().put("id", r.id).put("a", r.amount).put("t", r.time).put("tx", r.txnId))
                    }
                }))
        }
    })
    put("budgets", JSONArray().also { a ->
        budgets.forEach { a.put(JSONObject().put("k", it.first).put("b", it.second)) }
    })
    put("spreads", JSONArray().also { a ->
        spreads.forEach {
            a.put(JSONObject().put("id", it.id).put("a", it.amount).put("c", it.count).put("u", it.unit)
                .put("st", it.start).put("n", it.note))
        }
    })
    put("favors", JSONArray().also { a ->
        favors.forEach {
            a.put(JSONObject().put("id", it.id).put("p", it.person).put("a", it.amount).put("th", it.theyPaid)
                .put("n", it.note).put("t", it.time).put("tx", it.txnId))
        }
    })
    put("ownCats", JSONArray(ownCats.toList()))
    put("limits", JSONArray().also { a -> catLimits.forEach { a.put(JSONObject().put("c", it.first).put("l", it.second)) } })
    put("splitMembers", JSONArray(splitMembers.toList()))
    put("splitExp", JSONArray().also { a ->
        splitExpenses.forEach {
            a.put(JSONObject().put("id", it.id).put("py", it.payer).put("a", it.amount).put("n", it.note)
                .put("t", it.time).put("am", JSONArray(it.among)).put("tx", it.txnId).put("st", it.settle))
        }
    })
    put("startDay", periodStartDay); put("rollover", rollover)
    put("goalName", goalName); put("goalTarget", goalTarget); put("goalSaved", goalSaved)
    put("lastRec", lastRecurringKey)
    put("recPosted", JSONArray(postedRec.toList()))
    put("asRec", asideRecurring); put("asLoans", asideLoans); put("asDue", asideLoansDueOnly)
    put("asSplit", asideSplit); put("asFixed", asideFixed); put("asFixedL", asideFixedLabel)
}

fun Repo.loadProfile(o: JSONObject) {
    txns.clear(); recurring.clear(); budgets.clear(); loans.clear(); spreads.clear(); favors.clear()
    ownCats.clear(); catLimits.clear(); splitMembers.clear(); splitExpenses.clear(); postedRec.clear()
    postedRec.addAll(strings(o.optJSONArray("recPosted")))
    asideRecurring = o.optBoolean("asRec", true); asideLoans = o.optBoolean("asLoans", false)
    asideLoansDueOnly = o.optBoolean("asDue", true); asideSplit = o.optBoolean("asSplit", false)
    asideFixed = o.optDouble("asFixed", 0.0); asideFixedLabel = o.optString("asFixedL")
    ownCats.addAll(strings(o.optJSONArray("ownCats")))
    splitMembers.addAll(strings(o.optJSONArray("splitMembers")))
    o.optJSONArray("limits")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let { catLimits.add(it.getString("c") to it.getDouble("l")) }
    }
    o.optJSONArray("splitExp")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            splitExpenses.add(SplitExpense(it.getLong("id"), it.getString("py"), it.getDouble("a"), it.optString("n"),
                it.getLong("t"), strings(it.optJSONArray("am")), it.optLong("tx", 0L), it.optBoolean("st", false)))
        }
    }
    o.optJSONArray("txns")?.let { a -> for (i in 0 until a.length()) txns.add(txnFrom(a.getJSONObject(i))) }
    o.optJSONArray("recurring")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            recurring.add(RecurringItem(it.getLong("id"), it.getDouble("a"), it.getBoolean("in"),
                it.optString("n"), it.optString("c", "Other"), it.getInt("d")))
        }
    }
    o.optJSONArray("loans")?.let { loans.addAll(loansFrom(it)) }
    o.optJSONArray("budgets")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let { budgets.add(it.getString("k") to it.getDouble("b")) }
    }
    o.optJSONArray("spreads")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            // older saves only have "d" (a number of days)
            val count = it.optInt("c", it.optInt("d", 1)).coerceAtLeast(1)
            spreads.add(Spread(it.getLong("id"), it.getDouble("a"), count, it.optInt("u", UNIT_DAYS),
                it.getLong("st"), it.optString("n")))
        }
    }
    o.optJSONArray("favors")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            favors.add(Favor(it.getLong("id"), it.getString("p"), it.getDouble("a"), it.getBoolean("th"),
                it.optString("n"), it.getLong("t"), it.optLong("tx", 0L)))
        }
    }
    periodStartDay = o.optInt("startDay", 1); rollover = o.optBoolean("rollover", false)
    goalName = o.optString("goalName"); goalTarget = o.optDouble("goalTarget", 0.0)
    goalSaved = o.optDouble("goalSaved", 0.0); lastRecurringKey = o.optString("lastRec")
    txns.sortByDescending { it.time }
}
