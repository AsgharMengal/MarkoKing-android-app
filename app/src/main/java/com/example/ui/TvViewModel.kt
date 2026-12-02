package com.example.ui

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AdminPopup
import com.example.data.AndroidUpdateInfo
import com.example.data.AppNotification
import com.example.data.Channel
import com.example.data.ChatMessage
import com.example.data.LocalPrefs
import com.example.data.MarkoKingApi
import com.example.data.StreamHealth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CategoryTab(
    val key: String,
    val label: String,
    val count: Int,
)

data class TvUiState(
    val userId: String = "",
    val username: String = "",
    val whatsapp: String = "",
    val network: String = "jazz_tv",
    val totalUsers: Int = 1,
    val isDarkTheme: Boolean = true,
    val isFullscreen: Boolean = false,
    val isInPipMode: Boolean = false,
    val tickerText: String = "",
    val allChannels: List<Channel> = emptyList(),
    val filteredChannels: List<Channel> = emptyList(),
    val categoryTabs: List<CategoryTab> = emptyList(),
    val selectedCategory: String = "all",
    val searchQuery: String = "",
    val currentChannel: Channel? = null,
    val favorites: Set<String> = emptySet(),
    val recentIds: List<String> = emptyList(),
    val streamHealthMap: Map<String, StreamHealth> = emptyMap(),
    val watchSeconds: Long = 0L,
    val channelHistory: Map<String, Long> = emptyMap(),
    val sleepSecondsRemaining: Int = 0,
    val isActivelyPlaying: Boolean = false,
    val isBlocked: Boolean = false,
    val blockReason: String = "",
    val warningMessage: String = "",
    val isForceUpdateRequired: Boolean = false,
    val updateInfo: AndroidUpdateInfo = AndroidUpdateInfo(),
    val isCheckingUpdate: Boolean = false,
    val showNetworkDialog: Boolean = false,
    val showCreateAccountDialog: Boolean = false,
    val showWelcomeDialog: Boolean = false,
    val hideWelcomeOnStartup: Boolean = false,
    val showMyAccountDialog: Boolean = false,
    val showSleepTimerDialog: Boolean = false,
    val showNotificationsDialog: Boolean = false,
    val showSupportChatDialog: Boolean = false,
    val chatPrefill: String = "",
    val chatMessages: List<ChatMessage> = emptyList(),
    val hasUnreadChat: Boolean = false,
    val notifications: List<AppNotification> = emptyList(),
    val unreadNotifCount: Int = 0,
    val activeAdminPopup: AdminPopup? = null,
    val toastMessage: String? = null,
    val isRegistering: Boolean = false,
    val networkSpeedTypeLabel: String = "Online",
)

class TvViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = LocalPrefs(application)
    val api = MarkoKingApi(application)

    private val _uiState = MutableStateFlow(TvUiState())
    val uiState: StateFlow<TvUiState> = _uiState.asStateFlow()

    private var pendingWatchDelta: Long = 0L
    private var chatPollingJob: Job? = null
    private var probeJob: Job? = null
    private val probeSemaphore = Semaphore(4)

    companion object {
        private val CATEGORY_ORDER = listOf(
            "all" to "All",
            "favorites" to "Favorites",
            "recent" to "Recent",
            "sports" to "Sports",
            "news" to "News",
            "drama" to "Drama",
            "entertainment" to "Entertainment",
            "movies" to "Movies",
            "islamic" to "Islamic",
            "music" to "Music",
            "others" to "Others",
        )
    }

    init {
        bootstrap()
        startBackgroundLoops()
    }

    private fun bootstrap() {
        val savedNet = prefs.network.ifBlank { "jazz_tv" }
        val needsNetworkPick = prefs.network.isBlank()
        val savedName = prefs.username
        val cachedOrBundled = prefs.cachedChannelsJson
            .takeIf { it.isNotBlank() }
            ?.let { api.parseChannelsJson(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: api.loadBundledChannels()

        val savedNotifs = prefs.notifications
        val lastId = prefs.lastChannelId

        _uiState.update {
            it.copy(
                userId = prefs.userId,
                username = savedName,
                whatsapp = prefs.whatsapp,
                network = savedNet,
                isDarkTheme = prefs.isDarkTheme,
                hideWelcomeOnStartup = prefs.hideWelcomeOnStartup,
                allChannels = cachedOrBundled,
                favorites = prefs.favorites,
                recentIds = prefs.recentChannelIds,
                watchSeconds = prefs.watchSeconds,
                channelHistory = prefs.channelHistory,
                notifications = savedNotifs,
                unreadNotifCount = savedNotifs.count { n -> !n.isRead },
                networkSpeedTypeLabel = detectNetworkTypeLabel(),
            )
        }
        recomputeChannelLists(initialLastId = lastId)

        viewModelScope.launch {
            val ipStatus = api.checkIpStatus()
            if (ipStatus != null) {
                applyUpdateCheck(ipStatus.updateInfo)
                if (ipStatus.tickerText.isNotBlank()) {
                    _uiState.update { it.copy(tickerText = ipStatus.tickerText) }
                }

                if (ipStatus.blocked) {
                    _uiState.update {
                        it.copy(
                            isBlocked = true,
                            blockReason = ipStatus.blockReason.ifBlank { "Your access has been restricted by Admin." },
                            showNetworkDialog = false,
                            showCreateAccountDialog = false,
                            showWelcomeDialog = false,
                        )
                    }
                } else if (ipStatus.hasAccount && ipStatus.existingUser != null) {
                    val ex = ipStatus.existingUser
                    prefs.userId = ex.id
                    prefs.username = ex.name
                    if (prefs.network.isBlank() && ex.network.isNotBlank()) {
                        prefs.network = ex.network
                    }
                    val mergedWatch = maxOf(prefs.watchSeconds, ex.watchSeconds)
                    prefs.watchSeconds = mergedWatch

                    val mergedHistory = prefs.channelHistory.toMutableMap().apply {
                        ex.channelHistory.forEach { (k, v) ->
                            this[k] = maxOf(this[k] ?: 0L, v)
                        }
                    }
                    prefs.channelHistory = mergedHistory

                    val mergedFavs = if (prefs.favorites.isEmpty() && ex.favorites.isNotEmpty()) {
                        ex.favorites.toSet().also { prefs.favorites = it }
                    } else prefs.favorites

                    val hasUnreadChat = ex.latestAdminChatId > prefs.lastSeenAdminChatId

                    _uiState.update {
                        it.copy(
                            userId = ex.id,
                            username = ex.name,
                            network = prefs.network.ifBlank { ex.network },
                            watchSeconds = mergedWatch,
                            channelHistory = mergedHistory,
                            favorites = mergedFavs,
                            warningMessage = if (!ex.warningAcked) ex.warningMsg else "",
                            hasUnreadChat = hasUnreadChat,
                            showCreateAccountDialog = false,
                            showNetworkDialog = false,
                            showWelcomeDialog = !prefs.hideWelcomeOnStartup && !_uiState.value.isForceUpdateRequired,
                        )
                    }
                    recomputeChannelLists(initialLastId = ex.lastChannelId.ifBlank { lastId })
                } else {
                    _uiState.update {
                        it.copy(
                            showNetworkDialog = needsNetworkPick,
                            showCreateAccountDialog = !needsNetworkPick && savedName.isBlank(),
                            showWelcomeDialog = !needsNetworkPick && savedName.isNotBlank() && !prefs.hideWelcomeOnStartup,
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        showNetworkDialog = needsNetworkPick,
                        showCreateAccountDialog = !needsNetworkPick && savedName.isBlank(),
                        showWelcomeDialog = !needsNetworkPick && savedName.isNotBlank() && !prefs.hideWelcomeOnStartup,
                    )
                }
            }

            api.fetchLiveChannels()?.let { liveList ->
                _uiState.update { it.copy(allChannels = liveList) }
                recomputeChannelLists(initialLastId = _uiState.value.currentChannel?.id ?: lastId)
                probeChannelsHealth(liveList.filter { it.network == _uiState.value.network })
            } ?: run {
                probeChannelsHealth(_uiState.value.filteredChannels)
            }

            api.fetchTotalUsers()?.let { count ->
                _uiState.update { it.copy(totalUsers = count) }
            }

            checkPopupsOnce()
        }
    }

    private fun startBackgroundLoops() {
        // 1-second local watch time & sleep timer loop
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val s = _uiState.value
                if (s.isActivelyPlaying && !s.isBlocked && !s.isForceUpdateRequired && s.currentChannel != null) {
                    val newWatch = s.watchSeconds + 1L
                    pendingWatchDelta += 1L
                    val chName = s.currentChannel.name
                    val updatedHistory = s.channelHistory.toMutableMap()
                    updatedHistory[chName] = (updatedHistory[chName] ?: 0L) + 1L
                    _uiState.update {
                        it.copy(watchSeconds = newWatch, channelHistory = updatedHistory)
                    }
                    if (newWatch % 5L == 0L) {
                        prefs.watchSeconds = newWatch
                        prefs.channelHistory = updatedHistory
                    }
                }

                if (s.sleepSecondsRemaining > 0) {
                    val next = s.sleepSecondsRemaining - 1
                    _uiState.update {
                        it.copy(
                            sleepSecondsRemaining = next,
                            toastMessage = if (next == 0) "Sleep Timer finished — playback paused" else it.toastMessage,
                        )
                    }
                }
            }
        }

        // 15-second heartbeat loop (syncs watch time, block status, warning, ticker, force update)
        viewModelScope.launch {
            while (isActive) {
                delay(15_000)
                sendHeartbeatNow()
            }
        }

        // 12-second broadcast popup polling
        viewModelScope.launch {
            while (isActive) {
                delay(12_000)
                checkPopupsOnce()
            }
        }
    }

    private suspend fun sendHeartbeatNow() {
        val s = _uiState.value
        if (s.username.isBlank()) return
        val delta = pendingWatchDelta
        pendingWatchDelta = 0L

        val resp = api.sendHeartbeat(
            userId = s.userId,
            channelId = s.currentChannel?.id ?: "",
            channelName = s.currentChannel?.name ?: "Idle",
            watchDeltaSeconds = delta,
            network = s.network,
            favorites = s.favorites,
        )
        if (resp == null) {
            pendingWatchDelta += delta
            return
        }

        applyUpdateCheck(resp.updateInfo)

        _uiState.update { current ->
            val unreadChat = resp.latestAdminChatId > prefs.lastSeenAdminChatId
            current.copy(
                isBlocked = resp.blocked,
                blockReason = resp.blockReason.ifBlank { current.blockReason },
                warningMessage = if (!resp.warningAcked && resp.warningMsg.isNotBlank()) resp.warningMsg else current.warningMessage,
                tickerText = resp.tickerText.ifBlank { current.tickerText },
                hasUnreadChat = unreadChat || current.hasUnreadChat,
                networkSpeedTypeLabel = detectNetworkTypeLabel(),
            )
        }
    }

    private fun applyUpdateCheck(info: AndroidUpdateInfo) {
        val needsUpdate = info.forceUpdate && (
            info.targetVersionCode > BuildConfig.VERSION_CODE ||
                (info.targetVersion.isNotBlank() && info.targetVersion != BuildConfig.VERSION_NAME)
            )
        _uiState.update {
            it.copy(
                isForceUpdateRequired = needsUpdate,
                updateInfo = info,
            )
        }
    }

    fun checkVersionManually(fromForceScreen: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true) }
            val info = api.checkVersion()
            if (info != null) {
                applyUpdateCheck(info)
                val stillLocked = _uiState.value.isForceUpdateRequired
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        toastMessage = when {
                            stillLocked -> "Update v${info.targetVersion} abhi bhi required hai!"
                            fromForceScreen -> "App verified & unlocked!"
                            else -> "Aap latest version par hain (v${BuildConfig.VERSION_NAME})"
                        },
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        toastMessage = "Server check nahi ho saka. Internet check karein.",
                    )
                }
            }
        }
    }

    private fun probeChannelsHealth(channels: List<Channel>) {
        probeJob?.cancel()
        probeJob = viewModelScope.launch {
            val initialMap = _uiState.value.streamHealthMap.toMutableMap()
            channels.forEach { ch ->
                if (!initialMap.containsKey(ch.id)) {
                    initialMap[ch.id] = StreamHealth.CHECKING
                }
            }
            _uiState.update { it.copy(streamHealthMap = initialMap) }

            channels.take(45).forEach { ch ->
                launch {
                    probeSemaphore.withPermit {
                        val health = api.probeStreamHealth(ch.primaryUrl)
                        _uiState.update { state ->
                            val updated = state.streamHealthMap.toMutableMap()
                            updated[ch.id] = health
                            state.copy(streamHealthMap = updated)
                        }
                    }
                }
            }
        }
    }

    private fun recomputeChannelLists(initialLastId: String = "") {
        val state = _uiState.value
        val networkChannels = state.allChannels.filter { it.network == state.network && !it.hidden }
        val byId = networkChannels.associateBy { it.id }

        val tabs = buildList {
            CATEGORY_ORDER.forEach { (key, label) ->
                val count = when (key) {
                    "all" -> networkChannels.size
                    "favorites" -> networkChannels.count { state.favorites.contains(it.id) }
                    "recent" -> state.recentIds.count { byId.containsKey(it) }
                    else -> networkChannels.count { it.mainCategory == key }
                }
                if (key == "all" || key == "favorites" || count > 0) {
                    add(CategoryTab(key = key, label = label, count = count))
                }
            }
        }

        val catChannels = when (state.selectedCategory) {
            "all" -> networkChannels
            "favorites" -> networkChannels.filter { state.favorites.contains(it.id) }
            "recent" -> state.recentIds.mapNotNull { byId[it] }
            else -> networkChannels.filter { it.mainCategory == state.selectedCategory }
        }

        val q = state.searchQuery.trim().lowercase()
        val finalFiltered = if (q.isBlank()) {
            catChannels
        } else {
            catChannels.filter {
                it.name.lowercase().contains(q) || it.mainCategory.lowercase().contains(q)
            }
        }

        val active = state.currentChannel?.takeIf { byId.containsKey(it.id) }
            ?: initialLastId.takeIf { it.isNotBlank() }?.let { byId[it] }
            ?: networkChannels.firstOrNull()

        _uiState.update {
            it.copy(
                categoryTabs = tabs,
                filteredChannels = finalFiltered,
                currentChannel = active,
            )
        }
    }

    fun selectNetwork(network: String) {
        prefs.network = network
        _uiState.update {
            it.copy(
                network = network,
                selectedCategory = "all",
                showNetworkDialog = false,
                showCreateAccountDialog = prefs.username.isBlank(),
                showWelcomeDialog = prefs.username.isNotBlank() && !prefs.hideWelcomeOnStartup,
                toastMessage = "Switched to ${if (network == "jazz_tv") "Jazz TV" else "Zong TV"}",
            )
        }
        recomputeChannelLists()
        probeChannelsHealth(_uiState.value.filteredChannels)
    }

    fun switchNetworkToggle() {
        val next = if (_uiState.value.network == "jazz_tv") "zong_tv" else "jazz_tv"
        selectNetwork(next)
    }

    fun registerAccount(name: String, wa: String) {
        val trimmed = name.trim()
        if (trimmed.length < 3) {
            _uiState.update { it.copy(toastMessage = "Naam kam az kam 3 huroof ka likhein!") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRegistering = true) }
            val resp = api.registerUser(
                username = trimmed,
                userId = _uiState.value.userId,
                wa = wa.trim(),
                network = _uiState.value.network,
            )
            val finalId = resp?.userId?.ifBlank { _uiState.value.userId } ?: _uiState.value.userId
            val finalName = resp?.username?.ifBlank { trimmed } ?: trimmed
            prefs.userId = finalId
            prefs.username = finalName
            prefs.whatsapp = wa.trim()

            _uiState.update {
                it.copy(
                    userId = finalId,
                    username = finalName,
                    whatsapp = wa.trim(),
                    totalUsers = resp?.totalUsers ?: it.totalUsers,
                    isBlocked = resp?.blocked ?: false,
                    blockReason = resp?.blockReason ?: "",
                    isRegistering = false,
                    showCreateAccountDialog = false,
                    showWelcomeDialog = !(resp?.blocked ?: false) && !prefs.hideWelcomeOnStartup,
                    toastMessage = "Welcome, $finalName!",
                )
            }
        }
    }

    fun selectCategory(categoryKey: String) {
        _uiState.update { it.copy(selectedCategory = categoryKey) }
        recomputeChannelLists()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        recomputeChannelLists()
    }

    fun selectChannel(channel: Channel) {
        prefs.lastChannelId = channel.id
        val updatedRecent = (listOf(channel.id) + _uiState.value.recentIds.filter { it != channel.id }).take(15)
        prefs.recentChannelIds = updatedRecent
        _uiState.update {
            it.copy(
                currentChannel = channel,
                recentIds = updatedRecent,
            )
        }
        recomputeChannelLists()
        viewModelScope.launch { sendHeartbeatNow() }
    }

    fun playNextChannel() {
        val list = _uiState.value.filteredChannels.ifEmpty {
            _uiState.value.allChannels.filter { it.network == _uiState.value.network }
        }
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _uiState.value.currentChannel?.id }
        val next = list[(idx + 1).mod(list.size)]
        selectChannel(next)
    }

    fun playPreviousChannel() {
        val list = _uiState.value.filteredChannels.ifEmpty {
            _uiState.value.allChannels.filter { it.network == _uiState.value.network }
        }
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _uiState.value.currentChannel?.id }
        val prev = list[(idx - 1).mod(list.size)]
        selectChannel(prev)
    }

    fun toggleFavorite(channelId: String) {
        val updated = _uiState.value.favorites.toMutableSet()
        val added = if (updated.contains(channelId)) {
            updated.remove(channelId)
            false
        } else {
            updated.add(channelId)
            true
        }
        prefs.favorites = updated
        _uiState.update {
            it.copy(
                favorites = updated,
                toastMessage = if (added) "Added to Favorites" else "Removed from Favorites",
            )
        }
        recomputeChannelLists()
        viewModelScope.launch { sendHeartbeatNow() }
    }

    fun setPlayingState(playing: Boolean) {
        _uiState.update { it.copy(isActivelyPlaying = playing) }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreen = fullscreen) }
    }

    fun setInPipMode(inPip: Boolean) {
        _uiState.update { it.copy(isInPipMode = inPip) }
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDarkTheme
        prefs.isDarkTheme = next
        _uiState.update { it.copy(isDarkTheme = next) }
    }

    fun setHideWelcomeOnStartup(hide: Boolean) {
        prefs.hideWelcomeOnStartup = hide
        _uiState.update { it.copy(hideWelcomeOnStartup = hide) }
    }

    fun openWelcomeDialog() {
        _uiState.update { it.copy(showWelcomeDialog = true) }
    }

    fun closeWelcomeDialog() {
        _uiState.update { it.copy(showWelcomeDialog = false) }
    }

    fun openMyAccountDialog() {
        _uiState.update { it.copy(showMyAccountDialog = true) }
    }

    fun closeMyAccountDialog() {
        _uiState.update { it.copy(showMyAccountDialog = false) }
    }

    fun openSleepTimerDialog() {
        _uiState.update { it.copy(showSleepTimerDialog = true) }
    }

    fun closeSleepTimerDialog() {
        _uiState.update { it.copy(showSleepTimerDialog = false) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        _uiState.update {
            it.copy(
                sleepSecondsRemaining = minutes * 60,
                showSleepTimerDialog = false,
                toastMessage = if (minutes > 0) "Sleep Timer set for $minutes min" else "Sleep Timer Off",
            )
        }
    }

    fun acknowledgeWarning() {
        _uiState.update { it.copy(warningMessage = "") }
        viewModelScope.launch { api.ackWarning(_uiState.value.userId) }
    }

    private suspend fun checkPopupsOnce() {
        val uid = _uiState.value.userId
        if (uid.isBlank()) return
        val popups = api.checkPopups(uid)
        if (popups.isEmpty()) return

        val dateStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        val currentNotifs = prefs.notifications.toMutableList()
        popups.forEach { p ->
            val exists = currentNotifs.any { it.id == p.id && it.msg == p.msg }
            if (!exists) {
                currentNotifs.add(
                    0,
                    AppNotification(
                        id = p.id,
                        title = if (p.target == "all") "Global Broadcast" else "Admin Message",
                        msg = p.msg,
                        type = if (p.target == "all") "global" else "admin",
                        date = dateStr,
                        mediaUrl = p.mediaUrl,
                        mediaType = p.mediaType,
                        link = p.link,
                        isRead = false,
                    )
                )
            }
        }
        val trimmed = currentNotifs.take(30)
        prefs.notifications = trimmed
        _uiState.update {
            it.copy(
                notifications = trimmed,
                unreadNotifCount = trimmed.count { n -> !n.isRead },
                activeAdminPopup = popups.lastOrNull(),
            )
        }
    }

    fun dismissAdminPopup() {
        val popup = _uiState.value.activeAdminPopup
        _uiState.update { it.copy(activeAdminPopup = null) }
        if (popup != null && popup.id > 0L) {
            viewModelScope.launch { api.markPopupRead(_uiState.value.userId, popup.id) }
        }
    }

    fun sendQuickReply(reply: String) {
        val msg = reply.trim()
        if (msg.isBlank()) {
            _uiState.update { it.copy(toastMessage = "Pehle reply likhein!") }
            return
        }
        viewModelScope.launch {
            val s = _uiState.value
            val ok = api.sendChat(
                username = s.username.ifBlank { "Guest" },
                userId = s.userId,
                wa = s.whatsapp,
                msg = "Reply from Pop-up: $msg",
            )
            dismissAdminPopup()
            _uiState.update {
                it.copy(toastMessage = if (ok) "Reply sent!" else "Reply send nahi ho saka.")
            }
        }
    }

    fun openNotifications() {
        val readList = _uiState.value.notifications.map { it.copy(isRead = true) }
        prefs.notifications = readList
        _uiState.update {
            it.copy(
                notifications = readList,
                unreadNotifCount = 0,
                showNotificationsDialog = true,
            )
        }
    }

    fun openNotificationAsPopup(notif: AppNotification) {
        _uiState.update {
            it.copy(
                showNotificationsDialog = false,
                activeAdminPopup = AdminPopup(
                    id = notif.id,
                    target = notif.type,
                    msg = notif.msg,
                    mediaUrl = notif.mediaUrl,
                    mediaType = notif.mediaType,
                    link = notif.link,
                ),
            )
        }
    }

    fun closeNotifications() {
        _uiState.update { it.copy(showNotificationsDialog = false) }
    }

    fun openSupportChat(prefill: String = "") {
        _uiState.update {
            it.copy(
                showSupportChatDialog = true,
                chatPrefill = prefill,
                hasUnreadChat = false,
            )
        }
        refreshChatHistory()
        chatPollingJob?.cancel()
        chatPollingJob = viewModelScope.launch {
            while (isActive) {
                delay(4000)
                refreshChatHistory()
            }
        }
    }

    fun closeSupportChat() {
        chatPollingJob?.cancel()
        chatPollingJob = null
        _uiState.update { it.copy(showSupportChatDialog = false, chatPrefill = "") }
    }

    private fun refreshChatHistory() {
        viewModelScope.launch {
            val msgs = api.getChatHistory(_uiState.value.userId) ?: return@launch
            val maxAdminId = msgs.filter { it.fromAdmin }.maxOfOrNull { it.id } ?: 0L
            if (maxAdminId > prefs.lastSeenAdminChatId) {
                prefs.lastSeenAdminChatId = maxAdminId
            }
            _uiState.update { it.copy(chatMessages = msgs, hasUnreadChat = false) }
        }
    }

    fun sendChatMessage(wa: String, msg: String) {
        val cleanMsg = msg.trim()
        if (cleanMsg.isBlank()) {
            _uiState.update { it.copy(toastMessage = "Message likhein!") }
            return
        }
        if (wa.isNotBlank()) prefs.whatsapp = wa.trim()
        viewModelScope.launch {
            val s = _uiState.value
            val ok = api.sendChat(
                username = s.username.ifBlank { "Guest" },
                userId = s.userId,
                wa = wa.trim().ifBlank { s.whatsapp },
                msg = cleanMsg,
            )
            if (ok) {
                _uiState.update { it.copy(toastMessage = "Message Sent!", chatPrefill = "") }
                refreshChatHistory()
            } else {
                _uiState.update { it.copy(toastMessage = "Message send karne mein error aaya.") }
            }
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun detectNetworkTypeLabel(): String {
        val cm = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
            ?: return "Online"
        val net = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(net) ?: return "Online"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile 4G/5G"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
    }
}

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val h = s / 3600L
    val m = (s % 3600L) / 60L
    val r = s % 60L
    return when {
        h > 0 -> String.format(Locale.US, "%dh %02dm %02ds", h, m, r)
        m > 0 -> String.format(Locale.US, "%02dm %02ds", m, r)
        else -> String.format(Locale.US, "%02ds", r)
    }
}
