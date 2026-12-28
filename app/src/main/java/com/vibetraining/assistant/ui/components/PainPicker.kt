package com.vibetraining.assistant.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.data.PainArea
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.LakeNumber
import kotlin.math.roundToInt

/**
 * Calf, hip and knee, 0 to 10. [scores] is null until something is said, so a session he didn't
 * answer for isn't mistaken for one without pain; touching one area sets the others to 0.
 */
@Composable
fun PainPicker(scores: Map<String, Int>?, onChange: (Map<String, Int>) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Any pain? 0 to 10", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { onChange(PainArea.entries.associate { it.key to 0 }) }) {
                Text(if (scores != null && scores.values.all { it == 0 }) "No pain ✓" else "No pain", color = Lake.Blue)
            }
        }
        PainArea.entries.forEach { area ->
            val v = scores?.get(area.key)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(area.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
                Slider(
                    value = (v ?: 0).toFloat(),
                    onValueChange = { f ->
                        val n = f.roundToInt()
                        if (n != v) onChange(PainArea.entries.associate { it.key to (scores?.get(it.key) ?: 0) } + (area.key to n))
                    },
                    valueRange = 0f..10f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = Lake.Blue, activeTrackColor = Lake.Blue, inactiveTrackColor = Lake.Surface3,
                        activeTickColor = Lake.BlueDeep, inactiveTickColor = Lake.BorderStrong,
                    ),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "${area.label} pain" },
                )
                Text(
                    v?.toString() ?: "–", style = LakeNumber.Small, textAlign = TextAlign.End,
                    modifier = Modifier.width(32.dp),
                )
            }
        }
    }
}

/** "Calf 0 · Hip 2 · Knee 3", or null when he wasn't asked. */
fun painLine(scores: Map<String, Int>?): String? =
    scores?.let { s -> PainArea.entries.joinToString(" · ") { "${it.label} ${s[it.key] ?: 0}" } }
