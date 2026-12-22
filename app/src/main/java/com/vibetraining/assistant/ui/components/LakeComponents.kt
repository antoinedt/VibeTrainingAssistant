package com.vibetraining.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetraining.assistant.ui.theme.Barlow
import com.vibetraining.assistant.ui.theme.Lake

/**
 * The shared Lakefront building blocks. Every section uses these for its main action,
 * secondary actions, cards, chips and empty states, so they look the same everywhere.
 */

/** The one big red action on a screen: Start, New session, Save. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tall: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(if (tall) 56.dp else 48.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = Lake.Red, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 18.dp),
    ) { ButtonContent(text, icon) }
}

/** Any other action next to it: Edit, Select, Reload. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, Lake.BorderStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Lake.Text),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { ButtonContent(text, icon) }
}

@Composable
private fun RowScope.ButtonContent(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
    }
    FitText(text.uppercase(), fontFamily = Barlow, fontWeight = FontWeight.Bold, maxFontSize = 18.sp, letterSpacing = 0.5.sp)
}

/**
 * One line of text that never wraps: when it would not fit, the font shrinks (down to
 * [minFontSize]) and only then is the end cut with an ellipsis.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    maxFontSize: TextUnit = 18.sp,
    minFontSize: TextUnit = 12.sp,
    fontFamily: FontFamily? = null,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
) {
    var size by remember(text, maxFontSize) { mutableStateOf(maxFontSize) }
    var ready by remember(text, maxFontSize) { mutableStateOf(false) }
    Text(
        text = text,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        style = style,
        color = color,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = size,
        letterSpacing = letterSpacing,
        maxLines = 1,
        softWrap = false,
        overflow = if (ready) TextOverflow.Ellipsis else TextOverflow.Clip,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && size.value > minFontSize.value) {
                size = (size.value * 0.92f).coerceAtLeast(minFontSize.value).sp
            } else {
                ready = true
            }
        },
    )
}

/**
 * A square icon-only action (Edit, Reset, Calendar...). Its label is read out by TalkBack
 * and shown on a long press, so the icon can stand alone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: androidx.compose.ui.graphics.Color = Lake.Text,
    filled: Boolean = false,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.size(48.dp),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, if (filled) Lake.Red else Lake.BorderStrong),
            colors = if (filled) ButtonDefaults.outlinedButtonColors(containerColor = Lake.Red, contentColor = Color.White)
                     else ButtonDefaults.outlinedButtonColors(contentColor = tint),
            contentPadding = PaddingValues(0.dp),
        ) { Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp)) }
    }
}

/** The standard card: navy surface, thin border, 14 dp corners. */
@Composable
fun LakeCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = if (highlighted) Lake.RedDeep else Lake.Surface)
    val border = BorderStroke(1.dp, if (highlighted) Lake.Red.copy(alpha = 0.6f) else Lake.Border)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, colors = colors, border = border) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, colors = colors, border = border) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/** The standard chip for filters and toggles: blue when on. */
@Composable
fun LakeChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        shape = MaterialTheme.shapes.small,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Lake.Surface,
            labelColor = Lake.Muted,
            selectedContainerColor = Lake.BlueDeep,
            selectedLabelColor = Lake.BlueSoft,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Lake.Border,
            selectedBorderColor = Lake.Blue.copy(alpha = 0.5f),
        ),
    )
}

/** What a screen shows when there is nothing to list yet. */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    LakeCard(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = Lake.Blue, modifier = Modifier.size(36.dp))
            Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = Lake.Muted, textAlign = TextAlign.Center)
            action?.invoke()
        }
    }
}

private typealias Color = androidx.compose.ui.graphics.Color
