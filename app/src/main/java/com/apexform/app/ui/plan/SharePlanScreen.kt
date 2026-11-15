package com.apexform.app.ui.plan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.theme.ApexColors

/** Share or export one plan. Nothing here is public or automatic: every action sends to one place the user picks. */
@Composable
fun SharePlanScreen(
    onBack: () -> Unit,
    vm: SharePlanViewModel = viewModel(factory = SharePlanViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val spec = ui.spec
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.saveToFile(context, uri)
    }
    LaunchedEffect(ui.message) {
        ui.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.messageShown()
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Share or export", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        if (spec == null) return@Column

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(spec.name, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Black)
            Text(
                "The plan only: days, exercises, sets, reps, rest and cues. Your notes, history and " +
                    "numbers you logged are not part of it.",
                color = ApexColors.TextDim,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )

            SectionLabel("Share code")
            ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
                Text(
                    ui.code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = ApexColors.TextDim,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Gap(6.dp)
                Text("${ui.code.length} characters", color = ApexColors.TextFaint, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(
                    "Copy code",
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Apex Form plan", ui.code))
                        Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                    height = 56.dp,
                )
                BigButton(
                    "Send…",
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ui.code)
                        context.startActivity(Intent.createChooser(send, "Share plan"))
                    },
                    modifier = Modifier.weight(1f),
                    primary = false,
                    height = 56.dp,
                )
            }

            SectionLabel("File")
            BigButton(
                "Save as JSON file",
                onClick = { saver.launch(spec.name.filter { it.isLetterOrDigit() || it == ' ' || it == '-' }.trim().ifEmpty { "plan" } + ".apexplan.json") },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
                height = 56.dp,
            )

            if (ui.friends.isNotEmpty()) {
                SectionLabel("Send to a friend")
                Text(
                    "Only the friend you tap gets it, as an offer they can accept as a copy.",
                    color = ApexColors.TextDim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
                ui.friends.forEach { friend ->
                    ApexCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(friend.username, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                            BigButton("Send", onClick = { vm.sendTo(friend) }, enabled = !ui.sending, primary = false, height = 44.dp)
                        }
                    }
                }
            }
            Gap(12.dp)
        }
    }
}
