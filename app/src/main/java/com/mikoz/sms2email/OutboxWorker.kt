package io.github.sms2email.sms2email

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class OutboxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val pending = PendingSmsStore.all(applicationContext)
        if (pending.isEmpty()) return Result.success()
        for (item in pending) {
            try {
                if (!MailSender().sendSync(applicationContext, item.sender, item.body)) {
                    return Result.retry()
                }
                PendingSmsStore.remove(applicationContext, item.id)
            } catch (_: Exception) {
                return Result.retry()
            }
        }
        return Result.success()
    }
}
