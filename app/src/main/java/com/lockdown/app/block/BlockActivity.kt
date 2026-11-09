package com.lockdown.app.block

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.AppInfoCache
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.engine.BlockDecision
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.BlockKind
import com.lockdown.app.engine.formatClock
import com.lockdown.app.pushup.PushupActivity
import com.lockdown.app.ui.components.AppIcon
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.components.ExtraTimeButton
import com.lockdown.app.ui.theme.LockdownColors
import com.lockdown.app.ui.theme.LockdownTheme
import kotlinx.coroutines.delay

/** Full-screen block screen shown on top of a blocked app. */
class BlockActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_UNTIL = "until"
        private const val EXTRA_DETAIL = "detail"

        fun intent(context: Context, decision: BlockDecision): Intent =
            Intent(context, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_PKG, decision.packageName)
                .putExtra(EXTRA_KIND, decision.kind.name)
                .putExtra(EXTRA_UNTIL, decision.until)
                .putExtra(EXTRA_DETAIL, decision.detail)
    }

    private var target by mutableStateOf<BlockDecision?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readIntent(intent)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        setContent {
            LockdownTheme {
                val t = target
                if (t != null) {
                    BlockScreen(
                        initial = t,
                        onHome = ::goHome,
                        onPushups = { startActivity(PushupActivity.intent(this)) },
                        onReleased = ::finish,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent) {
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: return finish()
        val kind = runCatching { BlockKind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: "") }.getOrNull() ?: return finish()
        target = BlockDecision(
            kind = kind,
            packageName = pkg,
            until = intent.getLongExtra(EXTRA_UNTIL, 0L),
            detail = intent.getStringExtra(EXTRA_DETAIL).orEmpty(),
        )
    }

    private fun goHome() {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        finish()
    }
}

@Composable
private fun BlockScreen(
    initial: BlockDecision,
    onHome: () -> Unit,
    onPushups: () -> Unit,
    onReleased: () -> Unit,
) {
    val context = LocalContext.current
    val state by LockdownStore.state.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500L)
        }
    }

    // Re-check every tick: a break, earned unlock time or midnight can lift the block.
    val live: BlockDecision? = if (initial.kind == BlockKind.PROTECTED) {
        if (BlockEngine.strictActive(state, now)) initial.copy(until = BlockEngine.strictUntil(state, now)) else null
    } else {
        BlockEngine.decide(state, initial.packageName, now)
    }
    LaunchedEffect(live == null) {
        if (live == null) onReleased()
    }
    val decision = live ?: initial

    val accent = if (decision.kind == BlockKind.PROTECTED) LockdownColors.Warning else LockdownColors.Danger
    val title = when (decision.kind) {
        BlockKind.STUDY -> "Study time"
        BlockKind.LIMIT -> "Daily limit reached"
        BlockKind.PROTECTED -> "Locked while a block runs"
    }
    val appName = remember(decision.packageName) { AppInfoCache.label(context, decision.packageName) }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.22f), MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background),
                ),
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(112.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (decision.kind == BlockKind.PROTECTED) Icons.Rounded.Shield else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(56.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            if (decision.kind != BlockKind.PROTECTED) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(decision.packageName, size = 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(appName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                }
                Spacer(Modifier.height(12.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                decision.detail,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))
            Text(
                if (decision.kind == BlockKind.LIMIT) "Unlocks at midnight in" else "Time left",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatClock(decision.until - now),
                style = MaterialTheme.typography.displayLarge,
                fontFamily = FontFamily.Monospace,
                color = accent,
            )
            Spacer(Modifier.weight(1.2f))
            BlockActions(decision, onHome, onPushups)
        }
    }
}

@Composable
private fun BlockActions(decision: BlockDecision, onHome: () -> Unit, onPushups: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (decision.kind != BlockKind.PROTECTED) {
            val state by LockdownStore.state.collectAsState()
            ExtraTimeButton(state, System.currentTimeMillis())
            BigButton(
                text = "Do push-ups to unlock",
                onClick = onPushups,
                icon = Icons.Rounded.FitnessCenter,
                container = LockdownColors.Unlock,
                content = androidx.compose.ui.graphics.Color(0xFF00281A),
            )
            Text(
                "${com.lockdown.app.data.LockdownStore.PUSHUPS_PER_MINUTE} push-ups = 1 minute of all apps",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BigButton(
            text = "Go to home screen",
            onClick = onHome,
            icon = Icons.Rounded.Home,
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurface,
        )
    }
}
