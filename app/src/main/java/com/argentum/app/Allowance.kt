package com.argentum.app

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/** not spending, so never in the allowance report */
private val NOT_SPENDING = setOf("Lent", "Transfer")

class AllowanceReport(
    val title: String,
    val budget: Double,
    val items: List<Txn>,
    val byCat: List<Pair<String, Double>>,
) {
    val spent get() = items.sumOf { it.amount }
    val left get() = budget - spent
}

fun allowanceReport(key: String): AllowanceReport {
    val items = Repo.txns.filter {
        !it.isIncome && Repo.periodKey(it.time) == key && !Repo.isOwn(it) && it.category !in NOT_SPENDING
    }.sortedBy { it.time }
    val byCat = items.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        .toList().sortedByDescending { it.second }
    val title = if (key == POT) "Spending report · ${Repo.active.name}" else "Spending report · ${monthLabel(key)}"
    return AllowanceReport(title, Repo.opening(key), items, byCat)
}

private val dayFmt = SimpleDateFormat("dd MMM", Locale.getDefault())

fun allowanceText(r: AllowanceReport, itemised: Boolean): String {
    val sb = StringBuilder(r.title).append("\n\n")
    sb.append("Allowance: ${money(r.budget)}\n")
    sb.append("Spent on essentials: ${money(r.spent)}\n")
    sb.append("Left: ${money(r.left)}\n")
    if (r.byCat.isNotEmpty()) {
        sb.append("\nBy category\n")
        r.byCat.forEach { (c, v) -> sb.append("• $c: ${money(v)}\n") }
    }
    if (itemised && r.items.isNotEmpty()) {
        sb.append("\nItemised\n")
        r.items.forEach { t ->
            sb.append("${dayFmt.format(t.time)} · ${t.category}")
            if (t.note.isNotBlank()) sb.append(" · ${t.note}")
            sb.append(" · ${money(t.amount)}\n")
        }
    }
    return sb.toString()
}

/** draws the report onto A4 pages and returns the file */
fun allowancePdf(ctx: Context, r: AllowanceReport, itemised: Boolean, key: String): File {
    val doc = PdfDocument()
    val w = 595; val h = 842; val left = 40f; val right = 555f
    val title = Paint().apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
    val head = Paint().apply { textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
    val body = Paint().apply { textSize = 11f; isAntiAlias = true }
    val grey = Paint().apply { textSize = 9.5f; color = 0xFF777777.toInt(); isAntiAlias = true }
    val rule = Paint().apply { color = 0xFFCCCCCC.toInt(); strokeWidth = 0.8f }
    var pageNo = 0
    var page: PdfDocument.Page? = null
    var y = 0f

    fun newPage() {
        page?.let { doc.finishPage(it) }
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
        y = 56f
    }
    fun ensure(space: Float) { if (y + space > h - 50) newPage() }
    fun canvas() = page!!.canvas
    fun rightText(t: String, p: Paint) = canvas().drawText(t, right - p.measureText(t), y, p)
    fun clip(t: String, p: Paint, max: Float): String {
        if (p.measureText(t) <= max) return t
        var s = t
        while (s.isNotEmpty() && p.measureText("$s…") > max) s = s.dropLast(1)
        return "$s…"
    }

    newPage()
    canvas().drawText(r.title, left, y, title); y += 26
    canvas().drawText("Prepared with Argentum", left, y, grey); y += 26
    listOf("Allowance" to r.budget, "Spent on essentials" to r.spent, "Left" to r.left).forEach { (k, v) ->
        canvas().drawText(k, left, y, body); rightText(money(v), if (k == "Left") head else body); y += 18
    }
    y += 10
    if (r.byCat.isNotEmpty()) {
        canvas().drawText("By category", left, y, head); y += 8
        canvas().drawLine(left, y, right, y, rule); y += 16
        r.byCat.forEach { (c, v) ->
            ensure(18f); canvas().drawText(c, left, y, body); rightText(money(v), body); y += 17
        }
        y += 12
    }
    if (itemised && r.items.isNotEmpty()) {
        ensure(40f)
        canvas().drawText("Itemised", left, y, head); y += 8
        canvas().drawLine(left, y, right, y, rule); y += 16
        r.items.forEach { t ->
            ensure(18f)
            canvas().drawText(dayFmt.format(t.time), left, y, body)
            canvas().drawText(clip(t.category, body, 80f), left + 60, y, body)
            canvas().drawText(clip(t.note, body, 230f), left + 150, y, body)
            rightText(money(t.amount), body)
            y += 17
        }
    }
    page?.let { doc.finishPage(it) }

    val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
    val f = File(dir, "Argentum-report-${if (key == POT) "budget" else key}.pdf")
    f.outputStream().use { doc.writeTo(it) }
    doc.close()
    return f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllowanceSheet(key: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var itemised by remember { mutableStateOf(true) }
    val r = allowanceReport(key)
    val text = allowanceText(r, itemised)

    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Allowance report", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Only essentials. Entries paid from your own money, money lent out and transfers are left out.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Include itemised list", Modifier.weight(1f))
                Switch(itemised, { itemised = it })
            }
            Surface(tonalElevation = 2.dp, shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                Text(text, fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp))
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                runCatching {
                    val f = allowancePdf(ctx, r, itemised, key)
                    val uri = FileProvider.getUriForFile(ctx, "com.argentum.app.files", f)
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(i, "Share report"))
                }
            }, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Share as PDF") }
            OutlinedButton(onClick = {
                val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                ctx.startActivity(Intent.createChooser(i, "Share report"))
            }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(50.dp)) { Text("Share as text") }
        }
    }
}
