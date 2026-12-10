package com.argentum.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.util.Calendar

/** Once a day: remind about loans due tomorrow, due today, and every 3 days while overdue. */
object LoanDue {
    private const val CHANNEL = "argentum_loans"

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, 3, Intent(ctx, LoanDueReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
        if (!Repo.loanRemindersOn) return
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
        }
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, c.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
    }

    fun check(ctx: Context) {
        if (!Repo.loanRemindersOn) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Loan due dates", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            ctx, 4, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        Repo.allDueLoans().forEach { (p, l) ->
            val d = l.daysOverdue() ?: return@forEach
            if (!(d == -1 || d == 0 || (d > 0 && d % 3 == 0))) return@forEach
            val amt = money(l.outstanding)
            val title = if (l.lent) "${l.person} owes you $amt" else "You owe ${l.person} $amt"
            val text = (dueLabel(l) ?: "") + if (Repo.profiles.size > 1) " · ${p.name}" else ""
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
                .setContentTitle(title).setContentText(text)
                .setContentIntent(open).setAutoCancel(true).build()
            nm.notify((l.id % 1_000_000_000L).toInt() + 100, n)
        }
    }
}

class LoanDueReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Repo.init(ctx)
        LoanDue.check(ctx)
    }
}
