package com.example.data

enum class StreamHealth {
    CHECKING,
    ONLINE,
    OFFLINE,
}

enum class ResizeModeOption(val label: String) {
    FIT("Fit Screen"),
    FILL("Stretch Fill"),
    ZOOM("Crop Zoom"),
}

data class QualityOption(
    val label: String,
    val height: Int,
    val bitrateKbps: Int = 0,
    val isAuto: Boolean = false,
)

data class Channel(
    val id: String,
    val name: String,
    val network: String,
    val mainCategory: String,
    val logo: String,
    val baseLink: String,
    val fastLink: String,
    val mainLink: String = "",
    val hidden: Boolean = false,
) {
    val primaryUrl: String
        get() = mainLink.trim().ifEmpty { fastLink.trim().ifEmpty { baseLink.trim() } }

    val backupUrl: String
        get() {
            val primary = primaryUrl
            return listOf(baseLink.trim(), fastLink.trim(), mainLink.trim())
                .firstOrNull { it.isNotEmpty() && it != primary }
                .orEmpty()
        }
}

data class ExistingUser(
    val id: String,
    val name: String,
    val network: String,
    val blocked: Boolean,
    val blockReason: String,
    val warningMsg: String,
    val warningAcked: Boolean,
    val watchSeconds: Long,
    val channelHistory: Map<String, Long>,
    val favorites: List<String>,
    val lastChannelId: String,
    val latestAdminChatId: Long,
)

data class AndroidUpdateInfo(
    val targetVersion: String = "1.0",
    val targetVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val apkUrl: String = "https://markoking.free.nf",
    val message: String = "",
)

data class IpStatusResponse(
    val ipDetected: Boolean,
    val hasAccount: Boolean,
    val existingUser: ExistingUser?,
    val device: String,
    val blocked: Boolean,
    val blockReason: String,
    val webVersion: String,
    val tickerText: String,
    val updateInfo: AndroidUpdateInfo,
)

data class RegisterResponse(
    val userId: String,
    val username: String,
    val network: String,
    val existingAccount: Boolean,
    val totalUsers: Int,
    val blocked: Boolean,
    val blockReason: String,
    val warningMsg: String,
    val warningAcked: Boolean,
    val watchSeconds: Long,
    val favorites: List<String>,
)

data class HeartbeatResponse(
    val blocked: Boolean,
    val blockReason: String,
    val warningMsg: String,
    val warningAcked: Boolean,
    val webVersion: String,
    val tickerText: String,
    val watchSeconds: Long,
    val latestAdminChatId: Long,
    val updateInfo: AndroidUpdateInfo,
)

data class ChatMessage(
    val id: Long,
    val userId: String,
    val user: String,
    val msg: String,
    val fromAdmin: Boolean,
    val date: String,
)

data class AdminPopup(
    val id: Long,
    val target: String,
    val msg: String,
    val mediaUrl: String,
    val mediaType: String,
    val link: String,
)

data class AppNotification(
    val id: Long,
    val title: String,
    val msg: String,
    val type: String,
    val date: String,
    val mediaUrl: String = "",
    val mediaType: String = "none",
    val link: String = "",
    val isRead: Boolean = false,
)
