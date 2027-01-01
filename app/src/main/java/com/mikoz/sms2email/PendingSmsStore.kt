package io.github.sms2email.sms2email

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Durable local outbox. Items are removed only after SMTP reports success. */
object PendingSmsStore {
    private const val PREFS = "afshin_forwarder_outbox"
    private const val KEY = "pending"
    data class Item(val id: String, val sender: String, val body: String)

    @Synchronized fun add(context: Context, sender: String, body: String) {
        val items = read(context).toMutableList()
        items.add(Item(UUID.randomUUID().toString(), sender, body))
        write(context, items)
    }

    @Synchronized fun all(context: Context): List<Item> = read(context)

    @Synchronized fun remove(context: Context, id: String) {
        write(context, read(context).filterNot { it.id == id })
    }

    private fun read(context: Context): List<Item> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                Item(o.getString("id"), o.getString("sender"), o.getString("body"))
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun write(context: Context, items: List<Item>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("sender", item.sender).put("body", item.body))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).commit()
    }
}
