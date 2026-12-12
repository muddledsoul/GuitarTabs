package com.muddledsoul.guitartabs.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muddledsoul.guitartabs.core.Pitch
import com.muddledsoul.guitartabs.core.PitchDetector
import com.muddledsoul.guitartabs.core.Tuning
import com.muddledsoul.guitartabs.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val SAMPLE_RATE = 44100
private const val WINDOW = 4096
private const val HOP = 1024
private const val IN_TUNE_CENTS = 5.0
private val InTune = Color(0xFF4CAF50)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TunerScreen(repository: Repository, onBack: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askPermission.launch(Manifest.permission.RECORD_AUDIO) }

    val tuning = repository.myTuning
    var lockedString by remember(tuning) { mutableStateOf<Int?>(null) } // null means pick the nearest string
    var frequency by remember { mutableStateOf<Double?>(null) }
    var micFailed by remember { mutableStateOf(false) }

    if (granted) {
        LaunchedEffect(Unit) {
            withContext(Dispatchers.Default) {
                listen(onPitch = { frequency = it }, onError = { micFailed = true })
            }
        }
    }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tuner") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TuningPicker(tuning) { repository.chooseTuning(it) }
            Text("Songs in this tuning are listed first, and chord shapes are drawn for it.", color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))

            if (!granted) {
                Text(
                    "The tuner needs the microphone to hear your guitar. Nothing is recorded or saved.",
                    color = Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                Button(onClick = { askPermission.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Allow microphone") }
                return@Column
            }
            if (micFailed) {
                Text("The microphone could not be started.", color = Muted, modifier = Modifier.padding(vertical = 24.dp))
                return@Column
            }

            val heard = frequency
            val string = heard?.let { lockedString ?: Pitch.nearestString(it, tuning) } ?: lockedString
            val target = string?.let { tuning.notes[it] }
            val cents = if (heard != null && target != null) Pitch.cents(heard, target) else null
            val inTune = cents != null && abs(cents) <= IN_TUNE_CENTS

            Text(
                target?.let { Pitch.name(it).dropLast(1) } ?: "–",
                fontSize = 96.sp,
                fontWeight = FontWeight.Bold,
                color = if (inTune) InTune else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                when {
                    cents == null -> "Pluck a string"
                    inTune -> "In tune"
                    cents < 0 -> "Too low, tighten the string"
                    else -> "Too high, loosen the string"
                },
                color = if (inTune) InTune else Accent,
                fontWeight = FontWeight.Bold,
            )
            CentsMeter(cents, inTune, Modifier.padding(vertical = 20.dp).fillMaxWidth().height(64.dp))
            Text(
                if (heard != null && cents != null) "${"%.1f".format(heard)} Hz   ${if (cents >= 0) "+" else ""}${cents.roundToInt()} cents" else " ",
                color = Muted,
            )

            Row(
                Modifier.fillMaxWidth().padding(top = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                tuning.notes.forEachIndexed { index, note ->
                    val active = index == string
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (active) (if (inTune) InTune else Accent) else Panel)
                            .border(2.dp, if (lockedString == index) Color.White else Color.Transparent, CircleShape)
                            .clickable { lockedString = if (lockedString == index) null else index },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            Pitch.name(note).dropLast(1),
                            color = if (active) Color.Black else MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Text(
                if (lockedString == null) "Picks the closest string by itself. Tap a string to lock onto it."
                else "Locked to one string. Tap it again to go back to automatic.",
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
fun TuningPicker(selected: Tuning, label: String = "", onSelect: (Tuning) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            label + selected.name + "  ▾",
            color = Accent,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Panel)
                .clickable { open = true }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Tuning.ALL.forEach { tuning ->
                DropdownMenuItem(
                    text = { Text(tuning.name) },
                    onClick = {
                        open = false
                        onSelect(tuning)
                    },
                )
            }
        }
    }
}

/** A bar from 50 cents flat to 50 cents sharp, with a marker for the note being played. */
@Composable
private fun CentsMeter(cents: Double?, inTune: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val mid = size.width / 2
        val y = size.height / 2
        drawRoundRect(Panel, topLeft = Offset(0f, y - 6f), size = Size(size.width, 12f), cornerRadius = CornerRadius(6f, 6f))
        for (tick in -50..50 step 10) {
            val x = mid + tick / 50f * mid * 0.96f
            val half = if (tick == 0) size.height / 2 else size.height / 5
            drawLine(if (tick == 0) InTune else Muted, Offset(x, y - half), Offset(x, y + half), strokeWidth = if (tick == 0) 6f else 2f)
        }
        if (cents != null) {
            val clamped = cents.coerceIn(-50.0, 50.0).toFloat()
            drawCircle(if (inTune) InTune else Accent, radius = size.height * 0.32f, center = Offset(mid + clamped / 50f * mid * 0.96f, y))
        }
    }
}

/** Reads the microphone until the coroutine is cancelled and reports a steadied pitch, or null for silence. */
@SuppressLint("MissingPermission")
private suspend fun listen(onPitch: (Double?) -> Unit, onError: () -> Unit) = withContext(Dispatchers.Default) {
    val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val recorder = try {
        AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, WINDOW * 4),
        )
    } catch (e: Exception) {
        null
    }
    if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
        recorder?.release()
        onError()
        return@withContext
    }
    try {
        recorder.startRecording()
        val chunk = ShortArray(HOP)
        val window = FloatArray(WINDOW)
        val recent = ArrayDeque<Double>()
        var quiet = 0
        while (isActive) {
            val read = recorder.read(chunk, 0, HOP)
            if (read <= 0) continue
            System.arraycopy(window, read, window, 0, WINDOW - read)
            for (i in 0 until read) window[WINDOW - read + i] = chunk[i] / 32768f
            val pitch = PitchDetector.detect(window, SAMPLE_RATE)
            if (pitch == null) {
                // Hold the last reading briefly so the display does not flicker as a note fades.
                if (++quiet > 12) {
                    recent.clear()
                    onPitch(null)
                }
            } else {
                quiet = 0
                recent.addLast(pitch)
                if (recent.size > 5) recent.removeFirst()
                onPitch(recent.sorted()[recent.size / 2])
            }
        }
    } finally {
        try {
            recorder.stop()
        } catch (e: Exception) {
            // Already stopped.
        }
        recorder.release()
    }
}
