package com.muddledsoul.guitartabs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import com.muddledsoul.guitartabs.core.Tuning
import com.muddledsoul.guitartabs.core.Voicing

/** Slides up when a chord is tapped: a fretboard diagram and a way to step through other voicings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChordSheet(name: String, voicings: List<Voicing>, tuning: Tuning, onDismiss: () -> Unit) {
    var index by remember(name) { mutableIntStateOf(0) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Panel) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(name, color = Accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineMedium)
            Text(tuning.name, color = Muted, style = MaterialTheme.typography.bodySmall)
            if (voicings.isEmpty()) {
                Text("No diagram for this chord yet.", color = Muted, modifier = Modifier.padding(32.dp))
                return@Column
            }
            val voicing = voicings[index.coerceIn(0, voicings.size - 1)]
            ChordDiagram(voicing, Modifier.padding(top = 8.dp).size(width = 220.dp, height = 250.dp))
            Text(
                tuning.letters + "\n" + voicing.frets.joinToString(" ") { if (it < 0) "x" else it.toString() },
                textAlign = TextAlign.Center,
                color = Muted,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(onClick = { index = (index - 1 + voicings.size) % voicings.size }, enabled = voicings.size > 1) {
                    Text("Previous")
                }
                Text("Voicing ${index + 1} of ${voicings.size}")
                FilledTonalButton(onClick = { index = (index + 1) % voicings.size }, enabled = voicings.size > 1) {
                    Text("Next")
                }
            }
        }
    }
}

private const val FRETS_SHOWN = 5

@Composable
fun ChordDiagram(voicing: Voicing, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val line = Color(0xFFBDBDBD)
    val labelStyle = TextStyle(color = Color(0xFFEDEDED), fontSize = 14.sp, fontWeight = FontWeight.Bold)
    val fingerStyle = TextStyle(color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)

    Canvas(modifier) {
        val left = size.width * 0.18f
        val right = size.width * 0.92f
        val top = size.height * 0.16f
        val bottom = size.height * 0.96f
        val stringGap = (right - left) / 5
        val fretGap = (bottom - top) / FRETS_SHOWN
        val base = voicing.baseFret
        val dot = minOf(stringGap, fretGap) * 0.36f

        fun centered(text: String, style: TextStyle, center: Offset) {
            val layout = measurer.measure(text, style)
            drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
        }

        for (s in 0..5) {
            val x = left + s * stringGap
            drawLine(line, Offset(x, top), Offset(x, bottom), strokeWidth = 2f)
        }
        for (f in 0..FRETS_SHOWN) {
            val y = top + f * fretGap
            val nut = f == 0 && base == 1
            drawLine(line, Offset(left, y), Offset(right, y), strokeWidth = if (nut) 10f else 2f)
        }
        if (base > 1) centered("${base}fr", labelStyle, Offset(left * 0.45f, top + fretGap / 2))

        // The barre is drawn as one bar across the strings it covers.
        voicing.barres.forEach { barre ->
            val row = barre.fret - base
            if (row in 0 until FRETS_SHOWN && barre.to > barre.from) {
                val y = top + (row + 0.5f) * fretGap
                drawRoundRect(
                    color = Accent,
                    topLeft = Offset(left + barre.from * stringGap - dot, y - dot),
                    size = Size((barre.to - barre.from) * stringGap + dot * 2, dot * 2),
                    cornerRadius = CornerRadius(dot, dot),
                )
            }
        }

        voicing.frets.forEachIndexed { s, fret ->
            val x = left + s * stringGap
            val above = Offset(x, top - fretGap * 0.38f)
            when {
                fret < 0 -> centered("×", labelStyle.copy(fontSize = 18.sp), above)
                fret == 0 -> drawCircle(line, radius = dot * 0.6f, center = above, style = Stroke(width = 3f))
                else -> {
                    val row = fret - base
                    if (row in 0 until FRETS_SHOWN) {
                        val center = Offset(x, top + (row + 0.5f) * fretGap)
                        drawCircle(Accent, radius = dot, center = center)
                        val finger = voicing.fingers[s]
                        if (finger > 0) centered(finger.toString(), fingerStyle, center)
                    }
                }
            }
        }
    }
}
