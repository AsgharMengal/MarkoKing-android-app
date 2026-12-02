package com.example.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MarkoKingApi(private val context: Context) {

    companion object {
        const val SITE_URL = "https://markoking.free.nf"
        const val API_BASE = "$SITE_URL/api.php"
        const val WHATSAPP_CHANNEL_URL = "https://whatsapp.com/channel/0029VbBJZvC5Ui2OhMKedO3m"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val deviceLabel: String
        get() = "Android ${Build.MODEL}".trim()

    private fun getRequest(url: String): Request {
        return Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; MarkoKING TV) AppleWebKit/537.36")
            .header("Accept", "application/json")
            .build()
    }

    private fun parseUpdateInfo(obj: JSONObject): AndroidUpdateInfo {
        return AndroidUpdateInfo(
            targetVersion = obj.optString("android_version", "1.0"),
            targetVersionCode = obj.optInt("android_version_code", 1),
            forceUpdate = obj.optBoolean("android_force_update", false),
            apkUrl = obj.optString("android_apk_url", SITE_URL).ifBlank { SITE_URL },
            message = obj.optString(
                "android_update_msg",
                "Naya MarkoKING TV Android update aa gaya hai! Continue dekhne ke liye naya update install karein."
            ),
        )
    }

    suspend fun checkIpStatus(): IpStatusResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val encodedDevice = URLEncoder.encode(deviceLabel, "UTF-8")
            val url = "$API_BASE?action=get_ip&device=$encodedDevice&_t=${System.currentTimeMillis()}"
            val body = client.newCall(getRequest(url)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext null

            val json = JSONObject(body)
            val existingObj = json.optJSONObject("existing_user")
            val existingUser = existingObj?.let { ex ->
                val historyMap = buildMap<String, Long> {
                    val histObj = ex.optJSONObject("channel_history")
                    if (histObj != null) {
                        val keys = histObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            put(k, histObj.optLong(k, 0L))
                        }
                    }
                }
                val favs = buildList {
                    val arr = ex.optJSONArray("favorites")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            add(arr.optString(i))
                        }
                    }
                }
                ExistingUser(
                    id = ex.optString("id", ""),
                    name = ex.optString("name", "Guest"),
                    network = ex.optString("network", "jazz_tv"),
                    blocked = ex.optBoolean("blocked", false),
                    blockReason = ex.optString("block_reason", ""),
                    warningMsg = ex.optString("warning_msg", ""),
                    warningAcked = ex.optBoolean("warning_acked", true),
                    watchSeconds = ex.optLong("watch_seconds", 0L),
                    channelHistory = historyMap,
                    favorites = favs,
                    lastChannelId = ex.optString("last_channel_id", ""),
                    latestAdminChatId = ex.optLong("latest_admin_chat_id", 0L),
                )
            }

            IpStatusResponse(
                ipDetected = json.optBoolean("ip_detected", false),
                hasAccount = json.optBoolean("has_account", false),
                existingUser = existingUser,
                device = json.optString("device", deviceLabel),
                blocked = json.optBoolean("blocked", false),
                blockReason = json.optString("block_reason", ""),
                webVersion = json.optString("version", "7.2"),
                tickerText = json.optString("ticker_text", ""),
                updateInfo = parseUpdateInfo(json),
            )
        }.getOrNull()
    }

    suspend fun fetchLiveChannels(): List<Channel>? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$API_BASE?action=get_channels&_t=${System.currentTimeMillis()}"
            val body = client.newCall(getRequest(url)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext null

            parseChannelsJson(body).takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun loadBundledChannels(): List<Channel> {
        return runCatching {
            val raw = context.assets.open("web/channels.json").bufferedReader().use { it.readText() }
            parseChannelsJson(raw)
        }.getOrDefault(emptyList())
    }

    fun parseChannelsJson(raw: String): List<Channel> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val ch = Channel(
                        id = o.optString("id", "ch_$i"),
                        name = o.optString("name", "Channel"),
                        network = o.optString("network", "jazz_tv"),
                        mainCategory = o.optString("main_category", "others").lowercase(),
                        logo = o.optString("logo", ""),
                        baseLink = o.optString("base_link", ""),
                        fastLink = o.optString("fast_link", ""),
                        mainLink = o.optString("main_link", ""),
                        hidden = o.optBoolean("hidden", false),
                    )
                    if (!ch.hidden) add(ch)
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun registerUser(
        username: String,
        userId: String,
        wa: String,
        network: String,
    ): RegisterResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("action", "register_user")
                .add("username", username)
                .add("userid", userId)
                .add("wa", wa)
                .add("device", deviceLabel)
                .add("network", network)
                .build()

            val req = Request.Builder()
                .url(API_BASE)
                .post(form)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; MarkoKING TV)")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext null

            val json = JSONObject(body)
            val favs = buildList {
                val arr = json.optJSONArray("favorites")
                if (arr != null) {
                    for (i in 0 until arr.length()) add(arr.optString(i))
                }
            }

            RegisterResponse(
                userId = json.optString("userid", userId),
                username = json.optString("username", username),
                network = json.optString("network", network),
                existingAccount = json.optBoolean("existing_account", false),
                totalUsers = json.optInt("total_users", 1),
                blocked = json.optBoolean("blocked", false),
                blockReason = json.optString("block_reason", ""),
                warningMsg = json.optString("warning_msg", ""),
                warningAcked = json.optBoolean("warning_acked", true),
                watchSeconds = json.optLong("watch_seconds", 0L),
                favorites = favs,
            )
        }.getOrNull()
    }

    suspend fun sendHeartbeat(
        userId: String,
        channelId: String,
        channelName: String,
        watchDeltaSeconds: Long,
        network: String,
        favorites: Set<String>,
    ): HeartbeatResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val favArray = JSONArray().apply { favorites.forEach { put(it) } }
            val form = FormBody.Builder()
                .add("action", "heartbeat")
                .add("userid", userId)
                .add("channel_id", channelId)
                .add("channel_name", channelName)
                .add("watch_seconds", watchDeltaSeconds.toString())
                .add("network", network)
                .add("device", deviceLabel)
                .add("favorites", favArray.toString())
                .build()

            val req = Request.Builder()
                .url("$API_BASE?_t=${System.currentTimeMillis()}")
                .post(form)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; MarkoKING TV)")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext null

            val json = JSONObject(body)
            HeartbeatResponse(
                blocked = json.optBoolean("blocked", false),
                blockReason = json.optString("block_reason", ""),
                warningMsg = json.optString("warning_msg", ""),
                warningAcked = json.optBoolean("warning_acked", true),
                webVersion = json.optString("version", "7.2"),
                tickerText = json.optString("ticker_text", ""),
                watchSeconds = json.optLong("watch_seconds", 0L),
                latestAdminChatId = json.optLong("latest_admin_chat_id", 0L),
                updateInfo = parseUpdateInfo(json),
            )
        }.getOrNull()
    }

    suspend fun checkVersion(): AndroidUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$API_BASE?action=check_version&_t=${System.currentTimeMillis()}"
            val body = client.newCall(getRequest(url)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext null

            parseUpdateInfo(JSONObject(body))
        }.getOrNull()
    }

    suspend fun ackWarning(userId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("action", "ack_warning")
                .add("userid", userId)
                .build()
            val req = Request.Builder().url(API_BASE).post(form).build()
            client.newCall(req).execute().close()
        }
    }

    suspend fun sendChat(username: String, userId: String, wa: String, msg: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val form = FormBody.Builder()
                    .add("action", "send_chat")
                    .add("username", username)
                    .add("userid", userId)
                    .add("wa", wa)
                    .add("msg", msg)
                    .build()
                val req = Request.Builder().url(API_BASE).post(form).build()
                client.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    suspend fun getChatHistory(userId: String): List<ChatMessage>? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$API_BASE?action=get_chat&userid=${URLEncoder.encode(userId, "UTF-8")}&_t=${System.currentTimeMillis()}"
            val body = client.newCall(getRequest(url)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext null

            val arr = JSONObject(body).optJSONArray("chats") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ChatMessage(
                            id = o.optLong("id", 0L),
                            userId = o.optString("userid", userId),
                            user = o.optString("user", "User"),
                            msg = o.optString("msg", ""),
                            fromAdmin = o.optBoolean("from_admin", false),
                            date = o.optString("date", ""),
                        )
                    )
                }
            }
        }.getOrNull()
    }

    suspend fun checkPopups(userId: String): List<AdminPopup> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$API_BASE?action=check_popups&userid=${URLEncoder.encode(userId, "UTF-8")}&_t=${System.currentTimeMillis()}"
            val body = client.newCall(getRequest(url)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext emptyList()

            val arr = JSONObject(body).optJSONArray("popups") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val rawMedia = o.optString("media_url", "")
                    val fullMedia = if (rawMedia.isNotBlank() && !rawMedia.startsWith("http")) {
                        "$SITE_URL/$rawMedia"
                    } else rawMedia
                    add(
                        AdminPopup(
                            id = o.optLong("id", 0L),
                            target = o.optString("target", "all"),
                            msg = o.optString("msg", ""),
                            mediaUrl = fullMedia,
                            mediaType = o.optString("media_type", "none"),
                            link = o.optString("link", ""),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun markPopupRead(userId: String, popupId: Long) = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$API_BASE?action=mark_read&userid=${URLEncoder.encode(userId, "UTF-8")}&id=$popupId"
            client.newCall(getRequest(url)).execute().close()
        }
    }

    suspend fun fetchTotalUsers(): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val body = client.newCall(getRequest(API_BASE)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            } ?: return@withContext null
            JSONObject(body).optInt("total_users", 0).takeIf { it > 0 }
        }.getOrNull()
    }

    suspend fun probeStreamHealth(streamUrl: String): StreamHealth = withContext(Dispatchers.IO) {
        if (streamUrl.isBlank()) return@withContext StreamHealth.OFFLINE
        runCatching {
            val req = Request.Builder()
                .url(streamUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; MarkoKING TV)")
                .header("Range", "bytes=0-128")
                .get()
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 206 || resp.code in 300..399) {
                    StreamHealth.ONLINE
                } else {
                    StreamHealth.OFFLINE
                }
            }
        }.getOrDefault(StreamHealth.OFFLINE)
    }
}
