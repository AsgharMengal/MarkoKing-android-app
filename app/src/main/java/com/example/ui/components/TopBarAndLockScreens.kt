package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.AndroidUpdateInfo
import com.example.ui.formatDuration
import com.example.ui.theme.DeepCardBg
import com.example.ui.theme.DeepSpaceBg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StatusChecking
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline

@Composable
fun TopAppBarSection(
    network: String,
    accentColor: Color,
    unreadNotifCount: Int,
    hasUnreadChat: Boolean,
    sleepSecondsRemaining: Int,
    isDarkTheme: Boolean,
    onSwitchNetwork: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenWelcome: () -> Unit,
    onOpenMyAccount: () -> Unit,
    onOpenSupportChat: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleTheme: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onOpenWhatsAppChannel: () -> Unit,
    onShareApp: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_art),
            contentDescription = "MarkoKING TV Logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "MarkoKING Live Tv",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        // Network Pill Button matching Screenshot 1 & 2
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(accentColor.copy(alpha = 0.14f))
                .border(1.4.dp, accentColor, RoundedCornerShape(50))
                .clickable(onClick = onSwitchNetwork)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("network_pill_button"),
        ) {
            Text(
                text = if (network == "jazz_tv") "Jazz TV" else "Zong TV",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        // Notifications Bell with Badge
        Box(contentAlignment = Alignment.Center) {
            IconButton(
                onClick = onOpenNotifications,
                modifier = Modifier.size(48.dp).testTag("notifications_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = "Notifications",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (unreadNotifCount > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(StatusOffline),
                ) {
                    Text(
                        text = unreadNotifCount.coerceAtMost(9).toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // 3-Dots Menu with unread chat dot
        Box(contentAlignment = Alignment.Center) {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(48.dp).testTag("more_menu_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (hasUnreadChat) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 9.dp, end = 10.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(StatusOffline),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Welcome Guide") },
                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                    onClick = { menuExpanded = false; onOpenWelcome() },
                )
                DropdownMenuItem(
                    text = { Text("My Account & Watch Time") },
                    leadingIcon = { Icon(Icons.Rounded.AccountCircle, contentDescription = null) },
                    onClick = { menuExpanded = false; onOpenMyAccount() },
                )
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Support Chat")
                            if (hasUnreadChat) {
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.size(8.dp).clip(CircleShape).background(StatusOffline))
                            }
                        }
                    },
                    leadingIcon = { Icon(Icons.Rounded.SupportAgent, contentDescription = null) },
                    onClick = { menuExpanded = false; onOpenSupportChat() },
                )
                DropdownMenuItem(
                    text = {
                        val suffix = if (sleepSecondsRemaining > 0) " (${formatDuration(sleepSecondsRemaining.toLong())})" else ""
                        Text("Sleep Timer$suffix")
                    },
                    leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                    onClick = { menuExpanded = false; onOpenSleepTimer() },
                )
                DropdownMenuItem(
                    text = { Text(if (isDarkTheme) "Light Theme" else "Dark Theme") },
                    leadingIcon = {
                        Icon(
                            if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = null,
                        )
                    },
                    onClick = { menuExpanded = false; onToggleTheme() },
                )
                DropdownMenuItem(
                    text = { Text("Check for App Update") },
                    leadingIcon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
                    onClick = { menuExpanded = false; onCheckAppUpdate() },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Official WhatsApp Channel") },
                    leadingIcon = { Icon(Icons.Rounded.Campaign, contentDescription = null, tint = StatusOnline) },
                    onClick = { menuExpanded = false; onOpenWhatsAppChannel() },
                )
                DropdownMenuItem(
                    text = { Text("Share App") },
                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                    onClick = { menuExpanded = false; onShareApp() },
                )
            }
        }
    }
}

@Composable
fun WarningBanner(message: String, onAcknowledge: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(StatusChecking.copy(alpha = 0.16f))
            .border(1.dp, StatusChecking.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = "Admin Warning", tint = StatusChecking, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onAcknowledge, modifier = Modifier.testTag("ack_warning_button")) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = StatusChecking, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("OK", color = StatusChecking, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun LiveTickerBanner(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(NeonCyan.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = "LIVE",
            color = Color.Black,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(NeonCyan)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f).basicMarquee(),
        )
    }
}

/**
 * Full-screen mandatory update lock screen triggered from Admin Panel.
 * Blocks playback, navigation, and Back button until a newer version is installed.
 */
@Composable
fun MandatoryForceUpdateScreen(
    updateInfo: AndroidUpdateInfo,
    isChecking: Boolean,
    onInstallUpdate: () -> Unit,
    onRecheck: () -> Unit,
) {
    BackHandler(enabled = true) { /* Mandatory lock: cannot dismiss */ }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepSpaceBg, Color(0xFF0A1428), DeepSpaceBg)
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(DeepCardBg)
                .border(1.5.dp, NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_art),
                contentDescription = "MarkoKING TV Icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(74.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.5.dp, NeonCyan, RoundedCornerShape(18.dp)),
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(StatusOffline.copy(alpha = 0.16f))
                    .border(1.dp, StatusOffline.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 5.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = StatusOffline, modifier = Modifier.size(16.dp))
                    Text("MANDATORY UPDATE", color = StatusOffline, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            Text(
                text = "New Update Required",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF15203B))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Installed: v${BuildConfig.VERSION_NAME}",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                )
                Text("→", color = NeonCyan, fontWeight = FontWeight.Bold)
                Text(
                    text = "Required: v${updateInfo.targetVersion}",
                    color = NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                )
            }

            Text(
                text = updateInfo.message.ifBlank {
                    "Naya MarkoKING TV update release ho gaya hai. Live TV continue dekhne ke liye naya update install karein."
                },
                color = Color(0xFFCBD5E1),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onInstallUpdate,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("install_update_button"),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Install New Update", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onRecheck,
                enabled = !isChecking,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("recheck_update_button"),
            ) {
                if (isChecking) {
                    CircularProgressIndicator(color = NeonCyan, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isChecking) "Checking Server..." else "Check Again",
                    color = NeonCyan,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Full-screen Admin Ban / Block screen with Support Chat access.
 */
@Composable
fun BlockedAccessScreen(
    userId: String,
    reason: String,
    onContactSupport: () -> Unit,
) {
    BackHandler(enabled = true) { /* Blocked users cannot bypass lock */ }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpaceBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(DeepCardBg)
                .border(1.5.dp, StatusOffline.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                .padding(24.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Block,
                contentDescription = "Access Blocked",
                tint = StatusOffline,
                modifier = Modifier.size(56.dp),
            )
            Text(
                text = "Account / IP Restricted",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = reason.ifBlank { "Your access has been restricted by Admin." },
                color = Color(0xFFCBD5E1),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            if (userId.isNotBlank()) {
                Text(
                    text = "ID: $userId",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                )
            }
            Button(
                onClick = onContactSupport,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("blocked_support_button"),
            ) {
                Icon(Icons.Rounded.SupportAgent, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Contact Support", fontWeight = FontWeight.Bold)
            }
        }
    }
}
