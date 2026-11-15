package com.apexform.app.ui.friends

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.friends.FeedEntry
import com.apexform.app.friends.Friend
import com.apexform.app.friends.SharedStats
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.EmptyHint
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.components.ScreenHeader
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.theme.ApexColors

@Composable
fun FriendsScreen(
    onOpenSettings: () -> Unit,
    onPreviewPlan: () -> Unit,
    vm: FriendsViewModel = viewModel(factory = FriendsViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(ui.message) {
        ui.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.messageShown()
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        ScreenHeader(
            title = "Friends",
            action = {
                if (ui.profile != null) {
                    IconButton(onClick = vm::refresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = ApexColors.TextDim)
                    }
                }
            },
        )
        if (ui.loading || ui.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = ApexColors.Accent, trackColor = ApexColors.Card)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                !ui.enabled -> OffCard(onEnable = vm::enable)
                !ui.available -> SetupCard()
                ui.profile == null -> if (!ui.loading) SignUpCard(busy = ui.busy, onSignUp = vm::signUp)
                else -> Content(ui, vm, onPreviewPlan)
            }
            Gap(8.dp)
        }
    }
}

@Composable
private fun OffCard(onEnable: () -> Unit) {
    ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
        Text("Friends is off", fontSize = 26.sp, fontWeight = FontWeight.Black)
        Gap(8.dp)
        Text(
            "Apex Form works fully offline and without an account. If you turn Friends on, you pick " +
                "a username and can compare weekly sessions, total reps and streak with people you accept.",
            color = ApexColors.TextDim,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Gap(8.dp)
        Text(
            "Never shared: notes, body info, your plan. Exact reps only with friends you choose.",
            color = ApexColors.TextDim,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Gap(16.dp)
        BigButton("Turn on Friends", onClick = onEnable, modifier = Modifier.fillMaxWidth(), height = 56.dp)
    }
}

@Composable
private fun SetupCard() {
    ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
        Text("Firebase is not set up", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Gap(8.dp)
        Text(
            "This build has no google-services.json, so the online part is switched off. Everything " +
                "else works normally.",
            color = ApexColors.TextDim,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Gap(12.dp)
        listOf(
            "Create a Firebase project and add an Android app with package com.apexform.app",
            "Put its google-services.json into the app/ folder",
            "Enable Anonymous sign-in and Firestore, publish firestore.rules",
            "Rebuild and reinstall the app",
        ).forEachIndexed { i, step ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("${i + 1}", color = ApexColors.Accent, fontWeight = FontWeight.Black, modifier = Modifier.width(24.dp))
                Text(step, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        Gap(8.dp)
        Text("The README has the full steps.", color = ApexColors.TextFaint, fontSize = 13.sp)
    }
}

@Composable
private fun SignUpCard(busy: Boolean, onSignUp: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
        Text("Pick a username", fontSize = 26.sp, fontWeight = FontWeight.Black)
        Gap(6.dp)
        Text(
            "That is all friends see of you. No real name, e-mail, location or photo.",
            color = ApexColors.TextDim,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Gap(14.dp)
        OutlinedTextField(
            value = name,
            onValueChange = { v -> name = v.filter { it.isLetterOrDigit() || it == '_' }.take(20) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Username") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
        )
        Gap(14.dp)
        BigButton(
            "Create",
            onClick = { onSignUp(name) },
            modifier = Modifier.fillMaxWidth(),
            enabled = name.length >= 3 && !busy,
            height = 56.dp,
        )
    }
}

@Composable
private fun Content(ui: FriendsUi, vm: FriendsViewModel, onPreviewPlan: () -> Unit) {
    // Plans friends sent: shown on top, whatever tab is open. Nothing is imported without a preview.
    ui.planShares.forEach { share ->
        ApexCard(Modifier.fillMaxWidth(), color = ApexColors.AccentDim, padding = 16.dp) {
            Text("${share.fromUsername} sent you a plan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(share.planName, color = ApexColors.TextDim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Preview", onClick = { vm.previewPlan(share, onPreviewPlan) }, modifier = Modifier.weight(1f), height = 48.dp)
                BigButton("Decline", onClick = { vm.declinePlan(share) }, modifier = Modifier.weight(1f), primary = false, height = 48.dp)
            }
        }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Board", "Feed", "Friends" + if (ui.incoming.isNotEmpty()) " (${ui.incoming.size})" else "")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { i, label ->
            SegmentedButton(
                selected = tab == i,
                onClick = { tab = i },
                shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = ApexColors.Accent,
                    activeContentColor = Color.White,
                    inactiveContainerColor = ApexColors.Card,
                    inactiveContentColor = ApexColors.TextDim,
                    activeBorderColor = ApexColors.Accent,
                    inactiveBorderColor = ApexColors.Outline,
                ),
                icon = {},
            ) { Text(label, fontWeight = FontWeight.SemiBold) }
        }
    }
    when (tab) {
        0 -> Board(ui, vm)
        1 -> Feed(ui.feed)
        else -> FriendList(ui, vm)
    }
}

@Composable
private fun Board(ui: FriendsUi, vm: FriendsViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoardSort.entries.forEach { sort ->
            FilterChip(
                selected = ui.sort == sort,
                onClick = { vm.setSort(sort) },
                label = { Text(sort.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ApexColors.AccentDim,
                    selectedLabelColor = ApexColors.Text,
                ),
            )
        }
    }
    Text("This week", color = ApexColors.TextDim, fontSize = 13.sp)
    ui.board.forEachIndexed { i, row -> BoardRow(i + 1, row, ui.sort, isMe = row.uid == ui.profile?.uid) }
    if (ui.friends.isEmpty()) EmptyHint("Add a friend in the Friends tab to fill the board.")
}

@Composable
private fun BoardRow(rank: Int, row: SharedStats, sort: BoardSort, isMe: Boolean) {
    ApexCard(Modifier.fillMaxWidth(), color = if (isMe) ApexColors.AccentDim else ApexColors.Card, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$rank",
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                color = if (rank == 1) ApexColors.Accent else ApexColors.TextDim,
                modifier = Modifier.width(36.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    row.username + if (isMe) " (you)" else "",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${row.weekSessions} sessions · ${row.weekReps} reps · streak ${row.streak}",
                    color = ApexColors.TextDim,
                    fontSize = 13.sp,
                )
            }
            Text(
                when (sort) {
                    BoardSort.SESSIONS -> "${row.weekSessions}"
                    BoardSort.REPS -> "${row.weekReps}"
                    BoardSort.STREAK -> "${row.streak}"
                },
                fontWeight = FontWeight.Black,
                fontSize = 28.sp,
            )
        }
    }
}

@Composable
private fun Feed(feed: List<FeedEntry>) {
    if (feed.isEmpty()) {
        EmptyHint("Nothing yet. Finished workouts of you and your friends show up here.")
        return
    }
    val now = System.currentTimeMillis()
    feed.forEach { entry ->
        ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Text("${entry.username} finished ${entry.dayName} day", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(ago(now - entry.finishedAt), color = ApexColors.TextDim, fontSize = 13.sp)
            if (entry.details.isNotEmpty()) {
                Gap(6.dp)
                entry.details.forEach { Text(it, color = ApexColors.TextDim, fontSize = 13.sp) }
            }
        }
    }
}

private fun ago(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 60 * 24 -> "${minutes / 60} h ago"
        else -> "${minutes / (60 * 24)} d ago"
    }
}

@Composable
private fun FriendList(ui: FriendsUi, vm: FriendsViewModel) {
    val context = LocalContext.current
    val profile = ui.profile ?: return
    var input by rememberSaveable { mutableStateOf("") }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }

    ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Text(profile.username, fontWeight = FontWeight.Black, fontSize = 22.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Friend code  ", color = ApexColors.TextDim, fontSize = 14.sp)
            Text(profile.friendCode, fontWeight = FontWeight.Black, fontSize = 22.sp, color = ApexColors.Accent, letterSpacing = 3.sp)
            Box(Modifier.weight(1f))
            TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Apex Form friend code", profile.friendCode))
            }) { Text("Copy") }
        }
    }

    ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Text("Add a friend", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Gap(8.dp)
        OutlinedTextField(
            value = input,
            onValueChange = { input = it.trim().take(20) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Friend code or username") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
        )
        Gap(10.dp)
        BigButton(
            "Send request",
            onClick = {
                vm.sendRequest(input)
                input = ""
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = input.length >= 3 && !ui.busy,
            height = 52.dp,
        )
    }

    if (ui.incoming.isNotEmpty()) {
        SectionLabel("Requests")
        ui.incoming.forEach { request ->
            ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
                Text("${request.fromUsername} wants to be friends", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Nothing is shared until you accept.", color = ApexColors.TextDim, fontSize = 13.sp)
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Accept", onClick = { vm.accept(request) }, modifier = Modifier.weight(1f), height = 48.dp)
                    BigButton("Decline", onClick = { vm.decline(request) }, modifier = Modifier.weight(1f), primary = false, height = 48.dp)
                    BigButton(
                        "Block",
                        onClick = { vm.block(request.fromUid, request.fromUsername) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        danger = true,
                        height = 48.dp,
                    )
                }
            }
        }
    }

    if (ui.outgoing.isNotEmpty()) {
        SectionLabel("Waiting for an answer")
        ui.outgoing.forEach { request ->
            ApexCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(request.toUsername, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    TextButton(onClick = { vm.decline(request) }) { Text("Cancel") }
                }
            }
        }
    }

    SectionLabel("Friends")
    if (ui.friends.isEmpty()) EmptyHint("No friends yet. Share your code or enter theirs.")
    ui.friends.forEach { friend -> FriendRow(friend, vm) }

    if (ui.blocked.isNotEmpty()) {
        SectionLabel("Blocked")
        ui.blocked.forEach { user ->
            ApexCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(user.username, color = ApexColors.TextDim, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    TextButton(onClick = { vm.unblock(user) }) { Text("Unblock") }
                }
            }
        }
    }

    Gap(8.dp)
    BigButton(
        "Leave Friends and delete my online data",
        onClick = { confirmLeave = true },
        modifier = Modifier.fillMaxWidth(),
        primary = false,
        danger = true,
        height = 52.dp,
    )

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            containerColor = ApexColors.Card,
            title = { Text("Leave Friends?") },
            text = {
                Text(
                    "Your username, friend list, requests and shared numbers are deleted from the server " +
                        "and Friends is switched off. Your workouts on this phone are not touched.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; vm.leave() }) {
                    Text("Delete and leave", color = ApexColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FriendRow(friend: Friend, vm: FriendsViewModel) {
    var menu by remember { mutableStateOf(false) }
    ApexCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                friend.username,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (friend.shareDetails) Pill("sees exact reps", highlighted = true)
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Friend options", tint = ApexColors.TextDim)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = ApexColors.CardHigh) {
                    DropdownMenuItem(
                        text = { Text("Remove friend") },
                        onClick = { menu = false; vm.remove(friend) },
                    )
                    DropdownMenuItem(
                        text = { Text("Block", color = ApexColors.Danger) },
                        onClick = { menu = false; vm.block(friend.uid, friend.username) },
                    )
                }
            }
        }
        Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Share my exact reps with ${friend.username}", color = ApexColors.TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(checked = friend.shareDetails, onCheckedChange = { vm.setShareDetails(friend, it) })
        }
    }
}
