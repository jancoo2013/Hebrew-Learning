package com.jancoo.hebrewlearning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.jancoo.hebrewlearning.asr.Recognition
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.asr.SpeechAttempt.Phase

@Composable
internal fun SpeechDiagnosticScreen(speech: SpeechAttempt, canRecord: () -> Boolean, onBack: () -> Unit) {
    var state by remember { mutableStateOf<SpeechAttempt.State?>(null) }
    var autoEnd by rememberSaveable { mutableStateOf(true) }
    var permissionPending by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var showMeasurements by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionPending = false
        permissionDenied = !granted
        if (granted && canRecord()) speech.startFree(autoEnd)
    }
    DisposableEffect(speech) {
        speech.observe { state = it }
        onDispose { speech.detach() }
    }

    val phase = state?.phase ?: Phase.IDLE
    val result = state?.result
    val ready = phase == Phase.IDLE || phase == Phase.FINISHED
    val status = when (phase) {
        Phase.LOADING -> R.string.assessment_loading
        Phase.RECORDING -> R.string.assessment_recording
        Phase.RECOGNIZING -> R.string.assessment_recognizing
        Phase.IDLE -> if (permissionDenied) R.string.assessment_permission else null
        Phase.FINISHED -> when {
            result?.status == Recognition.Status.MICROPHONE -> R.string.assessment_mic_error
            result?.status == Recognition.Status.TIMEOUT -> R.string.speech_diagnostics_timeout
            result?.status == Recognition.Status.MICROPHONE_SILENCE ||
                result?.status == Recognition.Status.EMPTY_DECODER_OUTPUT -> R.string.speech_diagnostics_empty
            result?.text.isNullOrBlank() -> R.string.assessment_engine_error
            else -> null
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack) { UiText(stringResource(R.string.speech_diagnostics_back)) }
        Row(
            modifier = Modifier.toggleable(
                value = autoEnd,
                enabled = ready && !permissionPending,
                role = Role.Checkbox,
                onValueChange = { autoEnd = it },
            ).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = autoEnd, onCheckedChange = null, enabled = ready && !permissionPending)
            UiText(stringResource(R.string.speech_diagnostics_auto))
        }
        if (status != null) {
            UiText(stringResource(status), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        val transcript = result?.text.orEmpty()
        if (transcript.isNotBlank()) {
            UiText(
                text = transcript,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Right,
                style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl),
            )
        }
        if (ready) {
            ReferenceMic(label = stringResource(R.string.assessment_start),
                enabled = !permissionPending,
                onClick = {
                    permissionDenied = false
                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        if (canRecord()) speech.startFree(autoEnd)
                    } else {
                        permissionPending = true
                        permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            )
        } else if (phase == Phase.RECORDING) {
            ReferenceMic(stringResource(R.string.assessment_stop), recording = true, onClick = speech::stop)
        }
        RecordingPlayback(speech, state, alwaysVisible = true)
        val measurements = state?.measurements.orEmpty()
        if (measurements.isNotEmpty()) {
            TextButton(onClick = { showMeasurements = !showMeasurements }) {
                UiText(stringResource(if (showMeasurements) R.string.speech_diagnostics_hide else R.string.speech_diagnostics_show))
            }
            if (showMeasurements) {
                UiText(measurements.replace(" | ", "\n"), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun RecordingPlayback(speech: SpeechAttempt, state: SpeechAttempt.State?, alwaysVisible: Boolean = false) {
    val available = state?.hasRecording == true
    val playing = state?.playing == true
    if (!available && !alwaysVisible) return
    ReferenceButton(enabled = available, onClick = if (playing) speech::stopPlayback else speech::play, modifier = Modifier.fillMaxWidth()) {
        UiText(stringResource(if (playing) R.string.speech_playback_stop else R.string.speech_playback_start))
    }
    if (state?.playbackFailed == true) {
        UiText(stringResource(R.string.speech_playback_error))
    }
}
