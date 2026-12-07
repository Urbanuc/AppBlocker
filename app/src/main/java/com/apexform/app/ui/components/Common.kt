package com.apexform.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexform.app.domain.Suggestion
import com.apexform.app.domain.SuggestionOption
import com.apexform.app.ui.theme.ApexColors

@Composable
fun ApexCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = ApexColors.Card,
    border: BorderStroke? = null,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(padding), content = content)
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

/** Tall, thumb-sized button used at the bottom of screens. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    danger: Boolean = false,
    height: Dp = 68.dp,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) ApexColors.Accent else ApexColors.CardHigh,
            contentColor = when {
                danger -> ApexColors.Danger
                primary -> Color.White
                else -> ApexColors.Text
            },
            disabledContainerColor = ApexColors.CardHigh,
            disabledContentColor = ApexColors.TextFaint,
        ),
    ) {
        Text(
            text,
            fontSize = if (height >= 64.dp) 20.sp else 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (highlighted) ApexColors.AccentDim else ApexColors.CardHigh,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) ApexColors.Accent else ApexColors.TextDim,
            maxLines = 1,
        )
    }
}

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (subtitle != null) {
                Text(subtitle, color = ApexColors.TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Text(title, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black, color = ApexColors.Text)
        }
        action()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
        color = ApexColors.TextDim,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
    )
}

@Composable
fun StatBlock(value: String, label: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    ApexCard(modifier = modifier, padding = 16.dp) {
        Text(
            value,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            color = if (accent) ApexColors.Accent else ApexColors.Text,
            maxLines = 1,
        )
        Text(
            label,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            color = ApexColors.TextDim,
            maxLines = 1,
        )
    }
}

/** A plan suggestion with its one-tap options. */
@Composable
fun SuggestionCard(
    suggestion: Suggestion,
    onApply: (SuggestionOption) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ApexCard(modifier = modifier.fillMaxWidth(), border = BorderStroke(1.dp, ApexColors.AccentDim), padding = 16.dp) {
        Text(suggestion.exerciseName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ApexColors.Accent)
        Spacer(Modifier.height(4.dp))
        Text(suggestion.message, color = ApexColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestion.options.forEach { option ->
                BigButton(option.label, onClick = { onApply(option) }, height = 48.dp)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Not now", color = ApexColors.TextDim)
            }
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = ApexColors.TextDim, textAlign = TextAlign.Center, fontSize = 14.sp)
    }
}

@Composable
fun Gap(height: Dp) = Spacer(Modifier.size(height))
