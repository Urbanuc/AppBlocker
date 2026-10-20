package com.lockin.app.ui.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockin.app.social.FriendKind
import com.lockin.app.social.FriendsState
import com.lockin.app.social.FriendsViewModel
import com.lockin.app.social.LeaderRow
import com.lockin.app.social.SearchResult
import com.lockin.app.social.Stage
import com.lockin.app.social.UserProfile
import com.lockin.app.ui.common.CategoryDot
import com.lockin.app.ui.common.GoldButton
import com.lockin.app.ui.common.SectionCard
import com.lockin.app.ui.common.findActivity
import com.lockin.app.ui.common.formatHours
import com.lockin.app.ui.session.fieldColors
import com.lockin.app.ui.theme.BigNumberStyle
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Danger
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface2
import com.lockin.app.ui.theme.Surface3

@Composable
fun FriendsScreen(vm: FriendsViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var showAdd by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<UserProfile?>(null) }

    // Opening the tab pulls fresh numbers (the first load already happens when the app starts).
    LaunchedEffect(Unit) {
        if (state.stage == Stage.Ready && !state.busy) vm.refresh()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Friends", style = MaterialTheme.typography.displaySmall, color = Bone)
                Text(
                    text = state.me?.let { "Signed in as @${it.username}" } ?: "Study together, compete weekly.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Mist,
                )
            }
            if (state.stage == Stage.Ready) {
                IconButton(onClick = vm::refresh, enabled = !state.busy) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Mist)
                }
                IconButton(onClick = { showAdd = true }) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Add friend", tint = Gold)
                }
            }
        }

        if (state.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold, trackColor = Surface3)
        }

        when (state.stage) {
            Stage.NotConfigured -> NotConfiguredCard()
            Stage.Loading -> Unit
            Stage.SignedOut -> SignedOutCard(state.busy) { activity?.let(vm::signIn) }
            Stage.NeedsUsername -> UsernameCard(state.busy, vm::claimUsername)
            Stage.Ready -> ReadyContent(state, vm, onRemove = { removeTarget = it })
        }

        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Danger)
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showAdd) {
        AddFriendDialog(state, vm, onDismiss = { showAdd = false; vm.clearSearch() })
    }

    removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            containerColor = Surface2,
            titleContentColor = Bone,
            textContentColor = Mist,
            title = { Text("Remove ${target.displayName}?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("You'll stop seeing each other's sessions and leaderboard rank.") },
            confirmButton = {
                TextButton(onClick = { vm.remove(target); removeTarget = null }) { Text("Remove", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Keep", color = Mist) } },
        )
    }
}

// ---- states before you're in ---------------------------------------------------------------

@Composable
private fun NotConfiguredCard() {
    SectionCard("Friends isn't set up yet", "It needs a free Firebase project - about 10 minutes") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                "1. Create a Firebase project and turn on Google sign-in.",
                "2. Register the Android app (com.lockin.app) with the debug SHA-1 from the README.",
                "3. Create a Firestore database and publish firestore.rules.",
                "4. Add google-services.json as the GitHub secret GOOGLE_SERVICES_JSON.",
                "5. Push (or re-run the workflow) and install the new APK.",
            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Mist) }
            Text(
                "The full walkthrough is in the README, under \"Firebase setup\".",
                style = MaterialTheme.typography.bodyMedium,
                color = Bone,
            )
        }
    }
}

@Composable
private fun SignedOutCard(busy: Boolean, onSignIn: () -> Unit) {
    SectionCard("Lock in together", "Sign in to share your focus time with friends") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                "Friends see your category, duration, caption and a small thumbnail of each session - never your videos. " +
                    "Add people by username and compete on a weekly leaderboard.",
                style = MaterialTheme.typography.bodyMedium,
                color = Mist,
            )
            GoldButton("Continue with Google", Modifier.fillMaxWidth(), enabled = !busy, onClick = onSignIn)
        }
    }
}

@Composable
private fun UsernameCard(busy: Boolean, onClaim: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val valid = name.length in 3..20
    SectionCard("Pick a username", "Friends will find you by it. You can't change it later.") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { input -> name = input.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                prefix = { Text("@") },
                placeholder = { Text("username") },
                supportingText = { Text("3-20 letters, numbers or underscores") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                colors = fieldColors(),
            )
            GoldButton("Claim @$name", Modifier.fillMaxWidth(), enabled = valid && !busy) { onClaim(name) }
        }
    }
}

// ---- signed in -----------------------------------------------------------------------------

@Composable
private fun ReadyContent(state: FriendsState, vm: FriendsViewModel, onRemove: (UserProfile) -> Unit) {
    if (state.incoming.isNotEmpty()) {
        SectionCard("Friend requests", "${state.incoming.size} waiting") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                state.incoming.forEach { person ->
                    PersonRow(person) {
                        TextButton(onClick = { vm.remove(person) }) { Text("Decline", color = Mist) }
                        TextButton(onClick = { vm.accept(person) }) { Text("Accept", color = Gold) }
                    }
                }
            }
        }
    }

    SectionCard("Leaderboard", "This week · Monday to Sunday") {
        Leaderboard(state.leaderboard)
    }

    SectionCard(
        "Your friends",
        if (state.friends.isEmpty()) "Tap the + at the top to add someone by username" else "${state.friends.size} on your leaderboard",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            state.friends.forEach { person ->
                PersonRow(person) {
                    TextButton(onClick = { onRemove(person) }) { Text("Remove", color = Mist) }
                }
            }
            state.outgoing.forEach { person ->
                PersonRow(person) {
                    Text("Pending", style = MaterialTheme.typography.labelMedium, color = Mist)
                    TextButton(onClick = { vm.remove(person) }) { Text("Cancel", color = Mist) }
                }
            }
        }
    }

    TextButton(onClick = vm::signOut, modifier = Modifier.fillMaxWidth()) {
        Text("Sign out", color = Mist)
    }
}

@Composable
private fun PersonRow(person: UserProfile, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PersonAvatar(person, 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(person.displayName, style = MaterialTheme.typography.titleMedium, color = Bone, maxLines = 1)
            Text("@${person.username}", style = MaterialTheme.typography.bodySmall, color = Mist, maxLines = 1)
        }
        trailing()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Leaderboard(rows: List<LeaderRow>) {
    val top = rows.maxOfOrNull { it.totalMs } ?: 0L
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (top <= 0L) {
            Text(
                "Nobody has logged focus time this week yet. Be the first.",
                style = MaterialTheme.typography.bodyMedium,
                color = Mist,
            )
        }
        rows.forEachIndexed { index, row -> LeaderboardRow(index + 1, row, top) }

        val legend = rows.flatMap { it.slices }.distinctBy { it.name }
        if (legend.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                legend.forEach { slice ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryDot(Color(slice.color), size = 8.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(slice.name, style = MaterialTheme.typography.labelSmall, color = Mist)
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRow(rank: Int, row: LeaderRow, top: Long) {
    val leader = rank == 1 && row.totalMs > 0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = if (leader) GoldBright else Mist,
                modifier = Modifier.width(26.dp),
            )
            PersonAvatar(row.profile, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (row.isMe) "${row.profile.displayName} (you)" else row.profile.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Bone,
                    maxLines = 1,
                )
                Text("@${row.profile.username}", style = MaterialTheme.typography.bodySmall, color = Mist, maxLines = 1)
            }
            Text(
                text = formatHours(row.totalMs),
                style = BigNumberStyle.copy(fontSize = 26.sp, lineHeight = 30.sp),
                color = if (leader) GoldBright else Bone,
            )
        }
        // The bar is as long as this person's total is next to the leader's, split by category.
        Box(
            Modifier
                .padding(start = 26.dp)
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Surface3),
        ) {
            if (row.totalMs > 0 && top > 0) {
                Row(
                    Modifier
                        .fillMaxWidth((row.totalMs.toFloat() / top).coerceIn(0.03f, 1f))
                        .fillMaxHeight(),
                ) {
                    row.slices.forEach { slice ->
                        Box(
                            Modifier
                                .weight(slice.ms.toFloat().coerceAtLeast(1f))
                                .fillMaxHeight()
                                .background(Color(slice.color)),
                        )
                    }
                }
            }
        }
    }
}

// ---- add friend ----------------------------------------------------------------------------

@Composable
private fun AddFriendDialog(state: FriendsState, vm: FriendsViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        titleContentColor = Bone,
        title = { Text("Add a friend", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { input ->
                        name = input.lowercase().removePrefix("@").filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20)
                    },
                    singleLine = true,
                    prefix = { Text("@") },
                    placeholder = { Text("their username") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                when (val result = state.searchResult) {
                    null -> Unit
                    SearchResult.NotFound -> Text("Nobody has that username.", color = Danger, style = MaterialTheme.typography.bodyMedium)
                    SearchResult.IsMe -> Text("That's you!", color = Mist, style = MaterialTheme.typography.bodyMedium)
                    is SearchResult.Found -> PersonRow(result.profile) {
                        when (result.relation) {
                            FriendKind.Friend -> Text("Friends", style = MaterialTheme.typography.labelMedium, color = Mist)
                            FriendKind.Outgoing -> Text("Pending", style = MaterialTheme.typography.labelMedium, color = Mist)
                            FriendKind.Incoming, null -> TextButton(onClick = {
                                vm.sendRequest(result.profile)
                                onDismiss()
                            }) { Text(if (result.relation == FriendKind.Incoming) "Accept" else "Add", color = Gold) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.length >= 3 && !state.busy, onClick = { vm.search(name) }) {
                Text("Search", color = if (name.length >= 3) Gold else Mist)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = Mist) } },
    )
}
