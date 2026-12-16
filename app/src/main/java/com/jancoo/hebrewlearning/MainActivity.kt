package com.jancoo.hebrewlearning

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.data.CatalogRepository
import com.jancoo.hebrewlearning.data.CatalogState
import com.jancoo.hebrewlearning.data.VocabularyCategory
import com.jancoo.hebrewlearning.data.VocabularyEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val speech by lazy { SpeechAttempt(applicationContext) }

    override fun onStart() {
        super.onStart()
        speech.setForeground(true)
    }

    override fun onStop() {
        speech.setForeground(false)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = CatalogRepository(applicationContext.assets::open)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                HebrewLearningApp(repository, speech) {
                    lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                }
            }
        }
    }
}

private enum class Destination(val label: Int, val icon: Int) {
    Study(R.string.tab_study, R.drawable.ic_study),
    Assessment(R.string.tab_assessment, R.drawable.ic_assessment),
    Dictionary(R.string.tab_dictionary, R.drawable.ic_dictionary),
    Settings(R.string.tab_settings, R.drawable.ic_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HebrewLearningApp(
    repository: CatalogRepository,
    speech: SpeechAttempt,
    canRecord: () -> Boolean,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.Study) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    var loadAttempt by rememberSaveable { mutableIntStateOf(0) }
    val destinationState = rememberSaveableStateHolder()
    val state by produceState<CatalogState>(CatalogState.Loading, repository, loadAttempt) {
        value = CatalogState.Loading
        value = withContext(Dispatchers.IO) { repository.load() }
    }

    BackHandler(enabled = destination != Destination.Study) {
        speech.cancel()
        if (diagnosticsOpen) diagnosticsOpen = false else destination = Destination.Study
    }
    Scaffold(
        topBar = {
            val title = if (diagnosticsOpen) R.string.speech_diagnostics_title else destination.label
            TopAppBar(title = { Text(stringResource(title)) })
        },
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = destination == tab,
                        onClick = {
                            if (destination != tab || diagnosticsOpen) {
                                speech.cancel()
                                diagnosticsOpen = false
                                destination = tab
                            }
                        },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                        label = { Text(stringResource(tab.label)) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            destinationState.SaveableStateProvider(destination.name) {
                if (diagnosticsOpen) {
                    SpeechDiagnosticScreen(speech, canRecord) { diagnosticsOpen = false }
                } else if (destination == Destination.Settings) {
                    Column {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.theme_setting)) },
                            supportingContent = { Text(stringResource(R.string.theme_system)) },
                        )
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.speech_diagnostics_title)) },
                            modifier = Modifier.clickable { diagnosticsOpen = true },
                        )
                    }
                } else {
                    when (val current = state) {
                        CatalogState.Loading -> CatalogStatus(R.string.catalog_loading)
                        CatalogState.Unavailable -> CatalogStatus(R.string.catalog_unavailable) {
                            loadAttempt++
                        }
                        CatalogState.Invalid -> CatalogStatus(R.string.catalog_invalid) {
                            loadAttempt++
                        }
                        is CatalogState.Ready -> when (destination) {
                            Destination.Study -> CategoryList(current.catalog.categories)
                            Destination.Assessment -> AssessmentScreen(current.catalog.entries, speech, canRecord)
                            Destination.Dictionary -> DictionaryList(current.catalog.entries)
                            Destination.Settings -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogStatus(message: Int, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).semantics {
            liveRegion = LiveRegionMode.Polite
        },
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (onRetry == null) CircularProgressIndicator()
        Text(stringResource(message), textAlign = TextAlign.Center)
        if (onRetry != null) {
            Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        }
    }
}

@Composable
private fun CategoryList(categories: List<VocabularyCategory>) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(categories, key = VocabularyCategory::id) { category ->
            ListItem(
                headlineContent = { Text(category.title) },
                supportingContent = {
                    Text(pluralStringResource(R.plurals.word_count, category.wordCount, category.wordCount))
                },
                leadingContent = {
                    Box(
                        Modifier.size(24.dp)
                            .background(Color(category.backgroundColor), CircleShape)
                            .border(1.dp, Color(category.borderColor), CircleShape),
                    )
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun DictionaryList(entries: List<VocabularyEntry>) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(entries, key = VocabularyEntry::id) { entry ->
            ListItem(
                headlineContent = {
                    Text(
                        text = entry.hebrewWithNiqqud ?: entry.hebrew,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right,
                        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl),
                    )
                },
                supportingContent = {
                    Column {
                        Text(entry.pronunciation)
                        Text(entry.translation)
                    }
                },
            )
            HorizontalDivider()
        }
    }
}
