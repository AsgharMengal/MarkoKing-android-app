package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AdminPopup
import com.example.data.AppNotification
import com.example.data.ChatMessage
import com.example.ui.formatDuration
import com.example.ui.theme.JazzPink
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.ZongLime

@Composable
fun WelcomeDialog(
    username: String,
    totalUsers: Int,
    hideOnStartup: Boolean,
    onToggleHideOnStartup: (Boolean) -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF1F242D))
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_art),
                contentDescription = "MarkoKING TV Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "WELCOME",
                color = NeonCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "MarkoKING Live Tv",
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))

            val displayUser = username.ifBlank { "Guest" }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            ) {
                Text(
                    text = "Hi, $displayUser • $totalUsers Family Members",
                    color = NeonCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF161C26))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Pro Player Controls:", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("• Left Swipe: Screen Brightness", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                Text("• Right Swipe: Audio Volume", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                Text("• Long Press: 2.0x Fast Speed Boost", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                Text("• Auto-Rotate: Automatic Landscape Fullscreen", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                Text("• Auto Quality: Built-in Adaptive HD Streaming", color = Color(0xFFCBD5E1), fontSize = 13.sp)
            }

            Spacer(Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onWhatsApp,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(46.dp).testTag("welcome_whatsapp_button"),
                ) {
                    Text("WhatsApp", color = NeonCyan, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B313C), contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(46.dp).testTag("welcome_share_button"),
                ) {
                    Text("Share App", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onToggleHideOnStartup(!hideOnStartup) }
                    .padding(vertical = 4.dp),
            ) {
                Checkbox(
                    checked = hideOnStartup,
                    onCheckedChange = onToggleHideOnStartup,
                    colors = CheckboxDefaults.colors(checkedColor = NeonCyan, checkmarkColor = Color.Black),
                )
                Text(
                    text = "Don't show welcome screen on startup",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp,
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp).testTag("welcome_start_watching_button"),
                ) {
                    Text("Start Watching", color = NeonCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun NetworkSelectorDialog(
    currentNetwork: String,
    onSelect: (String) -> Unit,
) {
    Dialog(onDismissRequest = {}) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .padding(22.dp),
        ) {
            Icon(Icons.Rounded.Tv, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(36.dp))
            Text("Select Your Network", color = MaterialTheme.colorScheme.onSurface, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(
                "Apna SIM / Internet network select karein:",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
            NetworkChoiceButton(
                title = "Jazz TV",
                subtitle = "Jazz SIM Free & All Pakistani Channels",
                accent = JazzPink,
                selected = currentNetwork == "jazz_tv",
                tag = "select_jazz_tv_button",
                onClick = { onSelect("jazz_tv") },
            )
            NetworkChoiceButton(
                title = "Zong TV",
                subtitle = "Zong Free Live Channels & Sports",
                accent = ZongLime,
                selected = currentNetwork == "zong_tv",
                tag = "select_zong_tv_button",
                onClick = { onSelect("zong_tv") },
            )
        }
    }
}

@Composable
private fun NetworkChoiceButton(
    title: String,
    subtitle: String,
    accent: Color,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = if (selected) 0.18f else 0.08f))
            .border(1.5.dp, accent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(tag),
    ) {
        Text(title, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

@Composable
fun CreateAccountDialog(
    isRegistering: Boolean,
    onRegister: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var wa by remember { mutableStateOf("") }

    Dialog(onDismissRequest = {}) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .padding(22.dp),
        ) {
            Text("Create Free Account", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "Apna naam darj karein taake aapke favorites aur watch history sync rahein.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Your Name (Required)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("register_name_input"),
            )
            OutlinedTextField(
                value = wa,
                onValueChange = { wa = it },
                label = { Text("WhatsApp Number (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("register_whatsapp_input"),
            )
            Button(
                onClick = { onRegister(name, wa) },
                enabled = !isRegistering,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("register_submit_button"),
            ) {
                if (isRegistering) {
                    CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text("Continue to MarkoKING TV", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun MyAccountWatchTimeDialog(
    username: String,
    userId: String,
    network: String,
    watchSeconds: Long,
    channelHistory: Map<String, Long>,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("My Account & Watch Time", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }
            Text("User: ${username.ifBlank { "Guest" }}", fontWeight = FontWeight.SemiBold)
            if (userId.isNotBlank()) {
                Text("Account ID: $userId", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
            }
            Text("Network: ${if (network == "jazz_tv") "Jazz TV" else "Zong TV"}", fontSize = 13.sp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NeonCyan.copy(alpha = 0.12f))
                    .border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Text("Total Watch Time: ${formatDuration(watchSeconds)}", color = NeonCyan, fontWeight = FontWeight.Bold)
            }

            if (channelHistory.isNotEmpty()) {
                Text("Top Watched Channels:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                val sorted = channelHistory.entries.sortedByDescending { it.value }.take(8)
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                ) {
                    sorted.forEach { (ch, sec) ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(ch, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(formatDuration(sec), color = NeonCyan, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SleepTimerDialog(
    remainingSeconds: Int,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .padding(20.dp),
        ) {
            Text("Sleep Timer", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (remainingSeconds > 0) {
                Text("Remaining: ${formatDuration(remainingSeconds.toLong())}", color = NeonCyan, fontWeight = FontWeight.Bold)
            }
            listOf(0 to "Turn Off", 15 to "15 Minutes", 30 to "30 Minutes", 60 to "60 Minutes", 90 to "90 Minutes").forEach { (mins, label) ->
                OutlinedButton(
                    onClick = { onSelectMinutes(mins) },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Text(label)
                }
            }
        }
    }
}

@Composable
fun SupportChatDialog(
    savedWhatsapp: String,
    prefillMessage: String,
    messages: List<ChatMessage>,
    onSendMessage: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var wa by remember(savedWhatsapp) { mutableStateOf(savedWhatsapp) }
    var msgText by remember(prefillMessage) { mutableStateOf(prefillMessage) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .padding(18.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Support & Channel Request Chat", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close chat") }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 270.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(10.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text(
                            "Admin ko message ya channel request bhejein. Reply yahan show hoga.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    items(messages, key = { "${it.id}_${it.date}_${it.msg.hashCode()}" }) { chat ->
                        Column(
                            horizontalAlignment = if (chat.fromAdmin) Alignment.Start else Alignment.End,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (chat.fromAdmin) MaterialTheme.colorScheme.surfaceVariant else NeonCyan.copy(alpha = 0.22f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Column {
                                    Text(
                                        text = if (chat.fromAdmin) "Admin" else chat.user,
                                        color = if (chat.fromAdmin) NeonCyan else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(chat.msg, fontSize = 13.sp)
                                    if (chat.date.isNotBlank()) {
                                        Text(chat.date, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = wa,
                onValueChange = { wa = it },
                label = { Text("WhatsApp (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = msgText,
                    onValueChange = { msgText = it },
                    label = { Text("Message / Channel Name") },
                    modifier = Modifier.weight(1f).testTag("chat_message_input"),
                )
                IconButton(
                    onClick = {
                        onSendMessage(wa, msgText)
                        if (msgText.isNotBlank()) msgText = ""
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(NeonCyan)
                        .testTag("chat_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message", tint = Color.Black)
                }
            }
        }
    }
}

@Composable
fun NotificationsDialog(
    notifications: List<AppNotification>,
    onSelectNotification: (AppNotification) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Notifications", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }
            if (notifications.isEmpty()) {
                Text("Koi notification nahi hai.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 320.dp),
                ) {
                    items(notifications, key = { "${it.id}_${it.date}_${it.msg.hashCode()}" }) { n ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .clickable { onSelectNotification(n) }
                                .padding(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(n.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                if (!n.isRead) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(StatusOffline))
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(n.msg, fontSize = 13.sp)
                            Text(n.date, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPopupDialog(
    popup: AdminPopup,
    onOpenLink: (String) -> Unit,
    onSendReply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var replyText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.5.dp, NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = NeonCyan)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (popup.target == "all") "Global Broadcast" else "Admin Message",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }

            if (popup.mediaType == "image" && popup.mediaUrl.isNotBlank()) {
                AsyncImage(
                    model = popup.mediaUrl,
                    contentDescription = "Broadcast attachment",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            if (popup.msg.isNotBlank()) {
                Text(popup.msg, fontSize = 14.sp, lineHeight = 20.sp)
            }

            if (popup.link.isNotBlank()) {
                Button(
                    onClick = { onOpenLink(popup.link) },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Link", fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    label = { Text("Quick Reply...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onSendReply(replyText) },
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(NeonCyan),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send reply", tint = Color.Black)
                }
            }
        }
    }
}
