package io.github.sms2email.sms2email

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.util.Properties
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Session
import javax.mail.search.FlagTerm

/** Checks the configured Gmail inbox. Only mail from the configured SMTP account is trusted.
 * Subject format: SMS to +15551234567 ; message text is the email body.
 */
class InboundMailWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val config = PreferencesManager.getConfig(applicationContext)
        val account = config.smtpUser.trim()
        val password = config.smtpPassword
        if (account.isBlank() || password.isBlank()) return Result.success()
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        var folder: Folder? = null
        return try {
            val props = Properties().apply {
                put("mail.store.protocol", "imaps")
                put("mail.imaps.host", "imap.gmail.com")
                put("mail.imaps.port", "993")
                put("mail.imaps.ssl.enable", "true")
                put("mail.imaps.connectiontimeout", "15000")
                put("mail.imaps.timeout", "15000")
            }
            val session = Session.getInstance(props)
            val store = session.getStore("imaps")
            store.connect("imap.gmail.com", account, password)
            folder = store.getFolder("INBOX")
            folder.open(Folder.READ_WRITE)
            val messages = folder.search(FlagTerm(Flags(Flags.Flag.SEEN), false))
            for (mail in messages) {
                val from = mail.from?.firstOrNull()?.toString().orEmpty()
                val address = Regex("<([^>]+)>").find(from)?.groupValues?.get(1) ?: from
                if (!address.equals(account, ignoreCase = true)) continue
                val match = Regex("(?i)^SMS\\s+to\\s*:?\\s*(\\+?[0-9]{7,15})$").matchEntire(mail.subject?.trim().orEmpty()) ?: continue
                val number = match.groupValues[1]
                val body = extractText(mail).trim()
                if (body.isBlank()) continue
                val smsManager = SmsManager.getDefault()
                val parts = smsManager.divideMessage(body)
                if (parts.size > 1) smsManager.sendMultipartTextMessage(number, null, parts, null, null)
                else smsManager.sendTextMessage(number, null, body, null, null)
                mail.setFlag(Flags.Flag.SEEN, true)
            }
            folder.close(true)
            store.close()
            Result.success()
        } catch (_: Exception) {
            try { if (folder?.isOpen == true) folder.close(false) } catch (_: Exception) {}
            Result.retry()
        }
    }

    private fun extractText(part: javax.mail.Part): String {
        val content = part.content
        if (content is String) return content
        if (content is javax.mail.Multipart) {
            for (i in 0 until content.count) {
                val p = content.getBodyPart(i)
                if (p.isMimeType("text/plain")) return p.content?.toString().orEmpty()
            }
        }
        return ""
    }
}
