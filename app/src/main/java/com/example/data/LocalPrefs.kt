package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

class LocalPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("markoking_tv_prefs", Context.MODE_PRIVATE)

    var userId: String
        get() {
            val saved = prefs.getString("user_id", null)
            if (!saved.isNullOrBlank()) return saved
            val generated = Random.nextInt(100000, 999999).toString()
            prefs.edit().putString("user_id", generated).apply()
            return generated
        }
        set(value) = prefs.edit().putString("user_id", value).apply()

    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(value) = prefs.edit().putString("username", value).apply()

    var whatsapp: String
        get() = prefs.getString("whatsapp", "") ?: ""
        set(value) = prefs.edit().putString("whatsapp", value).apply()

    var network: String
        get() = prefs.getString("network", "") ?: ""
        set(value) = prefs.edit().putString("network", value).apply()

    var lastChannelId: String
        get() = prefs.getString("last_channel_id", "") ?: ""
        set(value) = prefs.edit().putString("last_channel_id", value).apply()

    var watchSeconds: Long
        get() = prefs.getLong("watch_seconds", 0L)
        set(value) = prefs.edit().putLong("watch_seconds", value).apply()

    var isDarkTheme: Boolean
        get() = prefs.getBoolean("dark_theme", true)
        set(value) = prefs.edit().putBoolean("dark_theme", value).apply()

    var hideWelcomeOnStartup: Boolean
        get() = prefs.getBoolean("hide_welcome_startup", false)
        set(value) = prefs.edit().putBoolean("hide_welcome_startup", value).apply()

    var lastSeenAdminChatId: Long
        get() = prefs.getLong("last_seen_admin_chat_id", 0L)
        set(value) = prefs.edit().putLong("last_seen_admin_chat_id", value).apply()

    var cachedChannelsJson: String
        get() = prefs.getString("cached_channels_json", "") ?: ""
        set(value) = prefs.edit().putString("cached_channels_json", value).apply()

    var favorites: Set<String>
        get() = prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("favorites", value).apply()

    var recentChannelIds: List<String>
        get() {
            val raw = prefs.getString("recent_channel_ids", "[]") ?: "[]"
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.getString(it) }
            }.getOrDefault(emptyList())
        }
        set(value) {
            val arr = JSONArray()
            value.take(15).forEach { arr.put(it) }
            prefs.edit().putString("recent_channel_ids", arr.toString()).apply()
        }

    var channelHistory: Map<String, Long>
        get() {
            val raw = prefs.getString("channel_history", "{}") ?: "{}"
            return runCatching {
                val obj = JSONObject(raw)
                buildMap {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, obj.optLong(k, 0L))
                    }
                }
            }.getOrDefault(emptyMap())
        }
        set(value) {
            val obj = JSONObject()
            value.forEach { (k, v) -> obj.put(k, v) }
            prefs.edit().putString("channel_history", obj.toString()).apply()
        }

    var notifications: List<AppNotification>
        get() {
            val raw = prefs.getString("notifications_json", "[]") ?: "[]"
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    AppNotification(
                        id = o.optLong("id", 0L),
                        title = o.optString("title", "Notification"),
                        msg = o.optString("msg", ""),
                        type = o.optString("type", "global"),
                        date = o.optString("date", ""),
                        mediaUrl = o.optString("mediaUrl", ""),
                        mediaType = o.optString("mediaType", "none"),
                        link = o.optString("link", ""),
                        isRead = o.optBoolean("isRead", false),
                    )
                }
            }.getOrDefault(emptyList())
        }
        set(value) {
            val arr = JSONArray()
            value.take(30).forEach { n ->
                arr.put(
                    JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        put("msg", n.msg)
                        put("type", n.type)
                        put("date", n.date)
                        put("mediaUrl", n.mediaUrl)
                        put("mediaType", n.mediaType)
                        put("link", n.link)
                        put("isRead", n.isRead)
                    }
                )
            }
            prefs.edit().putString("notifications_json", arr.toString()).apply()
        }
}
