package com.jancoo.hebrewlearning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.jancoo.hebrewlearning.asr.AnswerAssessment
import com.jancoo.hebrewlearning.asr.AnswerAssessment.SpokenOutcome
import com.jancoo.hebrewlearning.asr.Recognition
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.data.VocabularyEntry

@Composable
internal fun AssessmentScreen(
    entries: List<VocabularyEntry>,
    speech: SpeechAttempt,
    canRecord: () -> Boolean,
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var completedAttempts by rememberSaveable { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<SpeechAttempt.State?>(null) }
    var permissionPending by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val entry = entries[index % entries.size]
    val approved = remember(entry) {
        setOfNotNull(entry.hebrew, entry.hebrewWithNiqqud) + entry.validatedSpokenAnswers
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionPending = false
        permissionDenied = !granted
        if (granted && canRecord()) speech.start()
    }
    DisposableEffect(speech) {
        speech.observe { updated ->
            if (updated.phase == SpeechAttempt.Phase.FINISHED && state?.phase != SpeechAttempt.Phase.FINISHED) {
                completedAttempts++
            }
            state = updated
        }
        onDispose { speech.detach() }
    }

    val phase = state?.phase ?: SpeechAttempt.Phase.IDLE
    val result = state?.result
    val outcome = result?.let { AnswerAssessment.spokenOutcome(it, approved) }
    val canAttempt = AnswerAssessment.canAttemptSpoken(completedAttempts, outcome)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Слово ${index + 1} из ${entries.size}", style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.assessment_prompt))
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
            Text(entry.translation, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.headlineMedium)
        }
        val status = when (phase) {
            SpeechAttempt.Phase.LOADING -> R.string.assessment_loading
            SpeechAttempt.Phase.RECORDING -> R.string.assessment_recording
            SpeechAttempt.Phase.RECOGNIZING -> R.string.assessment_recognizing
            SpeechAttempt.Phase.FINISHED -> when (outcome) {
                SpokenOutcome.MATCH -> R.string.assessment_match
                SpokenOutcome.NO_SPEECH -> if (canAttempt) R.string.assessment_no_speech_retry else R.string.assessment_no_speech
                SpokenOutcome.TECHNICAL_FAILURE -> if (result?.status == Recognition.Status.MICROPHONE) {
                    R.string.assessment_mic_error
                } else {
                    R.string.assessment_engine_error
                }
                else -> if (canAttempt) R.string.assessment_retry else R.string.assessment_uncertain
            }
            SpeechAttempt.Phase.IDLE -> when {
                permissionDenied -> R.string.assessment_permission
                !canAttempt -> R.string.assessment_attempts_used
                else -> null
            }
        }
        if (status != null) {
            Text(stringResource(status), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (result?.status == Recognition.Status.TRANSCRIPT && result.text.isNotBlank()) {
            Text(
                text = result.text,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Right,
                style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl),
            )
        }
        when (phase) {
            SpeechAttempt.Phase.LOADING, SpeechAttempt.Phase.RECOGNIZING -> CircularProgressIndicator()
            SpeechAttempt.Phase.RECORDING -> Button(onClick = speech::stop) {
                Text(stringResource(R.string.assessment_stop))
            }
            SpeechAttempt.Phase.IDLE, SpeechAttempt.Phase.FINISHED -> {
                if (canAttempt) {
                    Button(
                        enabled = !permissionPending,
                        onClick = {
                            permissionDenied = false
                            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                if (canRecord()) speech.start()
                            } else {
                                permissionPending = true
                                permission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                    ) {
                        Text(stringResource(if (completedAttempts == 0) R.string.assessment_start else R.string.retry))
                    }
                }
                OutlinedButton(
                    enabled = !permissionPending,
                    onClick = {
                        speech.cancel()
                        completedAttempts = 0
                        index = (index + 1) % entries.size
                    },
                ) {
                    Text(stringResource(R.string.assessment_next))
                }
            }
        }
        RecordingPlayback(speech, state)
        if (phase in activePhases) {
            OutlinedButton(onClick = speech::cancel) { Text(stringResource(R.string.assessment_cancel)) }
        }
    }
}

private val activePhases = setOf(
    SpeechAttempt.Phase.LOADING,
    SpeechAttempt.Phase.RECORDING,
    SpeechAttempt.Phase.RECOGNIZING,
)
