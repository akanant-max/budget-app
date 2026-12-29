package com.argentum.app

import androidx.compose.runtime.Composable

/** split-bill payments marked as settled */
fun Txn.isSplitSettle(): Boolean = category == "Repaid" && note.startsWith("Settled up")

/** whether an entry changes the budget numbers, given the Behaviour switches */
fun Txn.inBudget(): Boolean =
    (Repo.countLoans || !isLoanFlow()) && (Repo.countSplit || !isSplitSettle())

@Composable
fun BehaviourSection() {
    Section("What counts in the budget")
    SwitchRow("Loans: lending, borrowing, repaying", Repo.countLoans) { Repo.countLoans = it; Repo.save() }
    SwitchRow("Split-bill settlements", Repo.countSplit) { Repo.countSplit = it; Repo.save() }
    Section("Home screen")
    SwitchRow("\"Safe today\" line", Repo.showSafe) { Repo.showSafe = it; Repo.save() }
    SwitchRow("Coin animation", Repo.showScene) { Repo.showScene = it; Repo.save() }
    SwitchRow("Colours change with your balance", Repo.moodOn) { Repo.moodOn = it; Repo.save() }
    Section("Features")
    SwitchRow("Loans & split bills", Repo.showLoans) { Repo.showLoans = it; Repo.save() }
    SwitchRow("People (who paid for whom)", Repo.showPeople) { Repo.showPeople = it; Repo.save() }
    SwitchRow("Pick the category from the note", Repo.autoCat) { Repo.autoCat = it; Repo.save() }
    SwitchRow("Category limit warnings", Repo.limitWarn) { Repo.limitWarn = it; Repo.save() }
}
