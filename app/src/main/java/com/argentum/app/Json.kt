package com.argentum.app

import org.json.JSONArray
import org.json.JSONObject

fun txnJson(t: Txn): JSONObject = JSONObject()
    .put("id", t.id).put("a", t.amount).put("in", t.isIncome)
    .put("n", t.note).put("c", t.category).put("t", t.time)

fun txnFrom(o: JSONObject) = Txn(
    o.getLong("id"), o.getDouble("a"), o.getBoolean("in"),
    o.optString("n"), o.optString("c", "Other"), o.getLong("t")
)

/** settings shared by all profiles, plus the profile list */
fun Repo.globalJson(): JSONObject = JSONObject().apply {
    put("currency", currency); put("dark", darkMode)
    put("remOn", reminderOn); put("remDay", reminderDay); put("remHour", reminderHour)
    put("lock", lockOn); put("nudgeOn", nudgeOn); put("nudgeMode", nudgeMode); put("autofillOn", autofillOn)
    put("spreadDays", spreadDefaultDays); put("spreadAmount", spreadDefaultAmount)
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
    spreadDefaultDays = o.optInt("spreadDays", 30).coerceAtLeast(1)
    spreadDefaultAmount = o.optDouble("spreadAmount", 0.0)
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
                .put("n", l.note).put("t", l.time).put("tx", l.txnId).put("tr", l.tracked)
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
            a.put(JSONObject().put("id", it.id).put("a", it.amount).put("d", it.days)
                .put("st", it.start).put("n", it.note))
        }
    })
    put("favors", JSONArray().also { a ->
        favors.forEach {
            a.put(JSONObject().put("id", it.id).put("p", it.person).put("a", it.amount).put("th", it.theyPaid)
                .put("n", it.note).put("t", it.time).put("tx", it.txnId))
        }
    })
    put("startDay", periodStartDay); put("rollover", rollover)
    put("goalName", goalName); put("goalTarget", goalTarget); put("goalSaved", goalSaved)
    put("lastRec", lastRecurringKey)
}

fun Repo.loadProfile(o: JSONObject) {
    txns.clear(); recurring.clear(); budgets.clear(); loans.clear(); spreads.clear(); favors.clear()
    o.optJSONArray("txns")?.let { a -> for (i in 0 until a.length()) txns.add(txnFrom(a.getJSONObject(i))) }
    o.optJSONArray("recurring")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            recurring.add(RecurringItem(it.getLong("id"), it.getDouble("a"), it.getBoolean("in"),
                it.optString("n"), it.optString("c", "Other"), it.getInt("d")))
        }
    }
    o.optJSONArray("loans")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let { j ->
            val pays = j.optJSONArray("pay")?.let { pa ->
                (0 until pa.length()).map { k ->
                    pa.getJSONObject(k).let { Repayment(it.getLong("id"), it.getDouble("a"), it.getLong("t"), it.optLong("tx", 0L)) }
                }
            } ?: emptyList()
            loans.add(Loan(j.getLong("id"), j.getString("p"), j.getDouble("a"), j.getBoolean("l"),
                j.optString("n"), j.getLong("t"), j.optLong("tx", 0L), j.optBoolean("tr", false), pays))
        }
    }
    o.optJSONArray("budgets")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let { budgets.add(it.getString("k") to it.getDouble("b")) }
    }
    o.optJSONArray("spreads")?.let { a ->
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            spreads.add(Spread(it.getLong("id"), it.getDouble("a"), it.getInt("d").coerceAtLeast(1),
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
