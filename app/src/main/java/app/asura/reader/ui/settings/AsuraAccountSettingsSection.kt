package app.asura.reader.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.Graph
import app.asura.reader.data.local.AccountSession
import app.asura.reader.data.remote.AccountSettingsState
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AsuraAccountManagementSection(
    session: AccountSession,
    onOpenProfile: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var remote by remember(session.username) { mutableStateOf<AccountSettingsState?>(null) }
    var loadingRemote by remember(session.username) { mutableStateOf(true) }

    var editUsername by remember(session.username) { mutableStateOf(session.username) }
    var editBio by remember(session.username) { mutableStateOf("") }
    var savingProfile by remember { mutableStateOf(false) }

    var discordCode by remember { mutableStateOf<String?>(null) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showEmailDialog by remember { mutableStateOf(false) }

    fun loadRemote() {
        scope.launch {
            loadingRemote = true
            remote = runCatching { Graph.repo.fetchAccountSettings() }.getOrNull()
            val profile = runCatching { Graph.repo.publicProfile(session.username) }.getOrNull()
            if (profile != null) {
                editUsername = profile.username
                editBio = profile.description
            }
            loadingRemote = false
        }
    }

    LaunchedEffect(session.username) { loadRemote() }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Card A: Edit Profile & Balances
        AccountSettingsCard(title = "Asura Profile & Balances") {
            val state = remote
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BalanceChip("Tokens", state?.tokenBalance?.toString() ?: "—", Modifier.weight(1f))
                BalanceChip("Shards", state?.shardBalance?.toString() ?: "—", Modifier.weight(1f))
                OutlinedButton(
                    onClick = { onOpenProfile(session.username) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Profile", fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = editUsername,
                onValueChange = { editUsername = it },
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AsuraPurple,
                    unfocusedBorderColor = AsuraOutline,
                    focusedContainerColor = AsuraSurfaceHigh,
                    unfocusedContainerColor = AsuraSurfaceHigh,
                ),
            )
            OutlinedTextField(
                value = editBio,
                onValueChange = { editBio = it },
                label = { Text("Bio / About") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AsuraPurple,
                    unfocusedBorderColor = AsuraOutline,
                    focusedContainerColor = AsuraSurfaceHigh,
                    unfocusedContainerColor = AsuraSurfaceHigh,
                ),
            )
            Button(
                enabled = !savingProfile && editUsername.isNotBlank(),
                onClick = {
                    scope.launch {
                        savingProfile = true
                        val newName = editUsername.trim()
                        if (!newName.equals(session.username, ignoreCase = true)) {
                            val (available, reason) = runCatching { Graph.repo.checkUsernameAvailable(newName) }
                                .getOrDefault(true to null)
                            if (!available) {
                                onMessage(reason ?: "Username is not available.")
                                savingProfile = false
                                return@launch
                            }
                        }
                        runCatching { Graph.repo.updateProfile(username = newName, description = editBio) }
                            .onSuccess { onMessage("Profile updated on asurascans.com.") }
                            .onFailure { onMessage("Update failed: ${it.message ?: "try again"}") }
                        savingProfile = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
            ) {
                if (savingProfile) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Profile", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Card B: Profile Privacy & Website Preferences
        AccountSettingsCard(title = "Privacy & Website Preferences") {
            val state = remote
            if (loadingRemote && state == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AsuraPurple)
                    Text("Loading Asura account settings…", color = AsuraTextMuted, fontSize = 13.sp)
                }
            } else if (state != null) {
                VisibilityPicker(
                    label = "Comments visibility",
                    value = state.commentsVisibility,
                    onSelect = { vis ->
                        remote = state.copy(commentsVisibility = vis)
                        scope.launch {
                            runCatching { Graph.repo.updateProfileVisibility("comments", vis) }
                                .onFailure { onMessage(it.message ?: "Could not update privacy") }
                        }
                    },
                )
                VisibilityPicker(
                    label = "Bookmarks visibility",
                    value = state.bookmarksVisibility,
                    onSelect = { vis ->
                        remote = state.copy(bookmarksVisibility = vis)
                        scope.launch {
                            runCatching { Graph.repo.updateProfileVisibility("bookmarks", vis) }
                                .onFailure { onMessage(it.message ?: "Could not update privacy") }
                        }
                    },
                )
                VisibilityPicker(
                    label = "Reading activity visibility",
                    value = state.activityVisibility,
                    onSelect = { vis ->
                        remote = state.copy(activityVisibility = vis)
                        scope.launch {
                            runCatching { Graph.repo.updateProfileVisibility("activity", vis) }
                                .onFailure { onMessage(it.message ?: "Could not update privacy") }
                        }
                    },
                )

                HorizontalDivider(color = AsuraOutline)

                AccountToggleRow(
                    title = "Cloud Continue Reading",
                    subtitle = "Sync Continue Reading bar on asurascans.com",
                    checked = state.continueReadingEnabled,
                    onCheckedChange = { enabled ->
                        remote = state.copy(continueReadingEnabled = enabled)
                        scope.launch {
                            runCatching { Graph.repo.setContinueReadingEnabled(enabled) }
                                .onFailure { onMessage(it.message ?: "Could not update setting") }
                        }
                    },
                )
                AccountToggleRow(
                    title = "New series release alerts",
                    subtitle = "Website notifications when brand new comics launch",
                    checked = state.newSeriesNotifications,
                    onCheckedChange = { enabled ->
                        remote = state.copy(newSeriesNotifications = enabled)
                        scope.launch {
                            runCatching { Graph.repo.setNewSeriesNotifications(enabled) }
                                .onFailure { onMessage(it.message ?: "Could not update setting") }
                        }
                    },
                )

                if (state.availableTints.isNotEmpty()) {
                    HorizontalDivider(color = AsuraOutline)
                    Text("Comment Name Tint", color = AsuraTextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.availableTints.forEach { tint ->
                            val selected = state.commentTint.equals(tint, ignoreCase = true)
                            Text(
                                text = tint.replaceFirstChar { it.uppercase() },
                                color = if (selected) Color.White else AsuraTextMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) AsuraPurple else AsuraSurfaceHigh)
                                    .border(1.dp, if (selected) AsuraPurple else AsuraOutline, RoundedCornerShape(8.dp))
                                    .clickable {
                                        remote = state.copy(commentTint = tint)
                                        scope.launch {
                                            runCatching { Graph.repo.setCommentTint(tint) }
                                                .onSuccess { onMessage("Comment tint updated.") }
                                                .onFailure { onMessage(it.message ?: "Could not update tint") }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        // Card C: Security, Discord & Blocked Users
        AccountSettingsCard(title = "Security & Connections") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { showPasswordDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Password", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { showEmailDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Default.AlternateEmail, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Email", fontSize = 13.sp)
                }
            }

            val state = remote
            if (state != null) {
                HorizontalDivider(color = AsuraOutline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = AsuraAccent, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Discord Link", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            text = if (state.discordLinked) {
                                "Linked as ${state.discordUsername.ifBlank { "Connected" }}"
                            } else {
                                "Link Discord to sync Mythic/Subscriber roles"
                            },
                            color = AsuraTextSubtle,
                            fontSize = 12.sp,
                        )
                    }
                    if (state.discordLinked) {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { Graph.repo.unlinkDiscord() }
                                    .onSuccess {
                                        remote = state.copy(discordLinked = false, discordUsername = "")
                                        onMessage("Discord unlinked.")
                                    }
                                    .onFailure { onMessage(it.message ?: "Failed to unlink Discord") }
                            }
                        }) {
                            Text("Unlink", color = Color(0xFFF87171))
                        }
                    } else {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { Graph.repo.generateDiscordLinkCode() }
                                    .onSuccess { code -> discordCode = code }
                                    .onFailure { onMessage(it.message ?: "Could not generate link code") }
                            }
                        }) {
                            Text("Get Code", color = AsuraAccent)
                        }
                    }
                }

                if (!discordCode.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(AsuraSurfaceHigh)
                            .border(1.dp, AsuraPurple.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Discord Link Code", discordCode))
                                onMessage("Discord link code copied!")
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Code: $discordCode",
                            color = AsuraGold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = AsuraAccent, modifier = Modifier.size(16.dp))
                    }
                }

                if (state.blockedUsers.isNotEmpty()) {
                    HorizontalDivider(color = AsuraOutline)
                    Text(
                        text = "Blocked Comment Users (${state.blockedUsers.size})",
                        color = AsuraTextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    state.blockedUsers.forEach { blocked ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, tint = AsuraTextSubtle, modifier = Modifier.size(16.dp))
                                Text(blocked.username, color = Color.White, fontSize = 13.sp)
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { Graph.repo.unblockCommentUser(blocked.id) }
                                        .onSuccess {
                                            remote = state.copy(blockedUsers = state.blockedUsers.filterNot { it.id == blocked.id })
                                            onMessage("Unblocked ${blocked.username}.")
                                        }
                                        .onFailure { onMessage(it.message ?: "Failed to unblock") }
                                }
                            }) {
                                Text("Unblock", color = AsuraAccent, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasswordDialog) {
        var currentPw by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            containerColor = AsuraSurface,
            title = { Text("Change Password", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it },
                        label = { Text("Current password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it },
                        label = { Text("New password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && currentPw.isNotBlank() && newPw.length >= 6,
                    onClick = {
                        busy = true
                        scope.launch {
                            runCatching { Graph.repo.updatePassword(currentPw, newPw) }
                                .onSuccess {
                                    showPasswordDialog = false
                                    onMessage("Password updated.")
                                }
                                .onFailure { onMessage(it.message ?: "Could not update password") }
                            busy = false
                        }
                    },
                ) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showEmailDialog) {
        var newEmail by remember { mutableStateOf("") }
        var pw by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            containerColor = AsuraSurface,
            title = { Text("Change Email", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newEmail,
                        onValueChange = { newEmail = it },
                        label = { Text("New email address") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = pw,
                        onValueChange = { pw = it },
                        label = { Text("Current password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && newEmail.contains("@") && pw.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            runCatching { Graph.repo.changeEmail(newEmail, pw) }
                                .onSuccess {
                                    showEmailDialog = false
                                    onMessage("Verification sent to $newEmail.")
                                }
                                .onFailure { onMessage(it.message ?: "Could not change email") }
                            busy = false
                        }
                    },
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showEmailDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AccountSettingsCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = AsuraAccent,
        )
        content()
    }
}

@Composable
private fun BalanceChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurfaceHigh)
            .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = AsuraGold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Text(label, color = AsuraTextSubtle, fontSize = 11.sp)
    }
}

@Composable
private fun VisibilityPicker(label: String, value: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = AsuraTextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        AsuraSegmentedTabs(
            options = listOf(
                "everyone" to "Everyone",
                "friends_guild" to "Friends",
                "only_me" to "Only me",
            ),
            selected = value,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun AccountToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = AsuraTextSubtle, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
