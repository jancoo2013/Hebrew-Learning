package com.jancoo.hebrewlearning

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.adaptive.ProgressStore
import com.jancoo.hebrewlearning.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val speech by lazy { SpeechAttempt(applicationContext) }
    override fun onStart() { super.onStart(); speech.setForeground(true) }
    override fun onStop() { speech.setForeground(false); super.onStop() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = CatalogRepository(applicationContext.assets::open)
        setContent {
            val preferences = remember { getSharedPreferences("heb_ui", MODE_PRIVATE) }
            var theme by rememberSaveable { mutableIntStateOf(preferences.getInt("theme", 0).coerceIn(0, 2)) }
            val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            val colors = if (dark) darkColorScheme(
                primary = Color(0xFF9EC8FF), onPrimary = Color(0xFF092B54),
                primaryContainer = Color(0xFF1D416E), onPrimaryContainer = Color(0xFFD7E8FF),
                background = Color(0xFF101A2A), onBackground = Color(0xFFE8EFF9),
                surface = Color(0xFF182638), onSurface = Color(0xFFE8EFF9),
                surfaceVariant = Color(0xFF26384D), onSurfaceVariant = Color(0xFFC6D5E9),
                secondary = Color(0xFFA5C7E9), outline = Color(0xFF7589A1))
            else lightColorScheme(
                primary = Color(0xFF2165D4), onPrimary = Color.White,
                primaryContainer = Color(0xFFE4F0FF), onPrimaryContainer = Color(0xFF12458B),
                background = Color(0xFFF3F7FD), onBackground = Color(0xFF152642),
                surface = Color.White, onSurface = Color(0xFF152642),
                surfaceVariant = Color(0xFFE7EFF9), onSurfaceVariant = Color(0xFF425670),
                secondary = Color(0xFF486888), outline = Color(0xFF7B8DA5))
            MaterialTheme(colorScheme = colors) {
                HebrewLearningApp(repository, speech, { lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }, theme) {
                    theme = it; preferences.edit().putInt("theme", it).apply()
                }
            }
        }
    }
}

private enum class Destination(val label: Int, val icon: Int) {
    Study(R.string.tab_study, R.drawable.ic_study), Assessment(R.string.tab_assessment, R.drawable.ic_assessment),
    Dictionary(R.string.tab_dictionary, R.drawable.ic_dictionary), Settings(R.string.tab_settings, R.drawable.ic_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HebrewLearningApp(repository: CatalogRepository, speech: SpeechAttempt, canRecord: () -> Boolean,
                              theme: Int, setTheme: (Int) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE) }
    // Completion in SQLite is authoritative for new placements. Existing completed
    // installations retain their original level and history, without invented answers.
    var placed by rememberSaveable { mutableStateOf(prefs.getBoolean("placement_complete", false)) }
    val progressStore = remember(context.applicationContext) { ProgressStore(context.applicationContext) }
    var placementChecked by remember { mutableStateOf(false) }
    var placementError by remember { mutableStateOf(false) }
    var placementRetry by rememberSaveable { mutableIntStateOf(0) }
    var placementPending by rememberSaveable { mutableStateOf<IntArray?>(null) }
    var placementAt by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(placed, placementPending, placementRetry) {
        if (placed) return@LaunchedEffect
        val pending = placementPending
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val result = if (pending == null) progressStore.readPlacementResult()
                else progressStore.completePlacement(
                    PlacementSubmission.fromResults(pending[0],
                        pending.copyOfRange(1, 1 + (pending.size - 1) / 2),
                        pending.copyOfRange(1 + (pending.size - 1) / 2, pending.size), placementAt)
                )
                if (result != null) {
                    check(prefs.edit().putInt("placement_level", result.selectedLevel)
                        .putInt("placement_score", result.correct)
                        .putInt("placement_band", result.suggestedBand)
                        .putBoolean("placement_complete", true).commit()) { "Placement cache write failed" }
                }
                result
            }
        }
        if (saved.isSuccess) {
            if (saved.getOrNull() != null) placed = true
            else placementChecked = true
        } else placementError = true
    }
    var destination by rememberSaveable { mutableStateOf(Destination.Study) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var dictionaryId by rememberSaveable { mutableStateOf<String?>(null) }
    var loadAttempt by rememberSaveable { mutableIntStateOf(0) }
    val destinationState = rememberSaveableStateHolder()
    val state by produceState<CatalogState>(CatalogState.Loading, repository, loadAttempt) {
        value = withContext(Dispatchers.IO) { repository.load() }
    }
    fun back() {
        speech.cancel()
        when { diagnosticsOpen -> diagnosticsOpen = false; dictionaryId != null -> dictionaryId = null
            categoryId != null -> categoryId = null; else -> destination = Destination.Study }
    }
    BackHandler(enabled = placed && (diagnosticsOpen || dictionaryId != null || categoryId != null || destination != Destination.Study)) { back() }
    if (!placed) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                when {
                    placementError -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Не удалось сохранить или восстановить результаты начальной проверки.")
                        Button(onClick = { placementError = false; placementRetry++ }) { Text("Повторить") }
                    }
                    !placementChecked || placementPending != null -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator()
                        Text(if (placementPending != null) "Сохраняем результаты…" else "Проверяем сохранённые данные…")
                    }
                    else -> when (val current = state) {
                        is CatalogState.Ready -> PlacementScreen(current.catalog.entries, current.catalog.difficultyBands) { level, wordNumbers, results ->
                            if (placementPending == null) {
                                placementAt = System.currentTimeMillis()
                                placementPending = intArrayOf(level) + wordNumbers + results
                            }
                        }
                        CatalogState.Loading -> CatalogStatus(R.string.catalog_loading)
                        CatalogState.Unavailable -> CatalogStatus(R.string.catalog_unavailable) { loadAttempt++ }
                        CatalogState.Invalid -> CatalogStatus(R.string.catalog_invalid) { loadAttempt++ }
                    }
                }
            }
        }
        return
    }
    val learningHome = destination == Destination.Study && categoryId == null && !diagnosticsOpen
    Scaffold(containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (!learningHome) TopAppBar(title = { Text(stringResource(destination.label)) }, navigationIcon = {
                if (categoryId != null || dictionaryId != null || diagnosticsOpen) TextButton(onClick = { back() }) { Text("Назад") }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.shadow(10.dp, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), clip = false),
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                Destination.entries.forEach { tab ->
                    val selected = destination == tab
                    NavigationBarItem(selected = selected,
                        onClick = { if (destination != tab || diagnosticsOpen) { speech.cancel(); diagnosticsOpen = false; dictionaryId = null; categoryId = null; destination = tab } },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null, modifier = Modifier.size(25.dp)) },
                        label = { Text(stringResource(tab.label), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            destinationState.SaveableStateProvider(destination.name) {
                when {
                    diagnosticsOpen -> SpeechDiagnosticScreen(speech, canRecord) { back() }
                    destination == Destination.Settings -> SettingsContent(theme, setTheme) { diagnosticsOpen = true }
                    else -> when (val current = state) {
                        CatalogState.Loading -> CatalogStatus(R.string.catalog_loading)
                        CatalogState.Unavailable -> CatalogStatus(R.string.catalog_unavailable) { loadAttempt++ }
                        CatalogState.Invalid -> CatalogStatus(R.string.catalog_invalid) { loadAttempt++ }
                        is CatalogState.Ready -> {
                            val catalog = current.catalog
                            when (destination) {
                                Destination.Study -> {
                                    val category = catalog.categories.firstOrNull { it.id == categoryId }
                                    if (category == null) LearningHome(
                                        catalog = catalog,
                                        onOpen = { categoryId = it },
                                        onAssessment = { speech.cancel(); destination = Destination.Assessment },
                                        onSettings = { speech.cancel(); destination = Destination.Settings },
                                    )
                                    else key(category.id) {
                                        StudySession(
                                            category, catalog.entries.filter { it.categoryId == category.id },
                                            speech, canRecord, catalog.difficultyBands,
                                        ) { categoryId = null }
                                    }
                                }
                                Destination.Assessment -> AssessmentScreen(catalog.entries, speech, canRecord, catalog.difficultyBands)
                                Destination.Dictionary -> {
                                    val entry = catalog.entries.firstOrNull { it.id == dictionaryId }
                                    val category = catalog.categories.firstOrNull { it.id == entry?.categoryId }
                                    if (entry != null && category != null) DictionaryDetail(entry, category)
                                    else DictionaryList(catalog) { dictionaryId = it }
                                }
                                Destination.Settings -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogStatus(message: Int, onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (onRetry == null) CircularProgressIndicator()
        Text(stringResource(message))
        if (onRetry != null) Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

@Composable
private fun CategoryDot(category: VocabularyCategory) {
    Box(Modifier.size(20.dp).background(Color(category.backgroundColor), CircleShape).border(1.dp, Color(category.borderColor), CircleShape))
}

@Composable
private fun DictionaryList(catalog: Catalog, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    val filtered = remember(query, selected, catalog) {
        catalog.entries.filter { (selected.isEmpty() || it.categoryId == selected) && (it.hebrew.contains(query.trim(), true) || it.hebrewWithNiqqud.orEmpty().contains(query.trim(), true) || it.translation.contains(query.trim(), true)) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Слово на иврите или русском") })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { expanded = true }) { Text(catalog.categories.firstOrNull { it.id == selected }?.title ?: "Все категории") }
                DropdownMenu(expanded, { expanded = false }) {
                    DropdownMenuItem(text = { Text("Все категории") }, onClick = { selected = ""; expanded = false })
                    catalog.categories.forEach { c -> DropdownMenuItem(text = { Text(c.title) }, onClick = { selected = c.id; expanded = false }) }
                }
            }
            Text("${filtered.size} слов", style = MaterialTheme.typography.bodySmall)
        }
        if (filtered.isEmpty()) { Text("Слова не найдены"); TextButton(onClick = { query = ""; selected = "" }) { Text("Очистить поиск") } }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(filtered, key = VocabularyEntry::id) { entry ->
                val category = catalog.categories.firstOrNull { it.id == entry.categoryId }
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().clickable { onOpen(entry.id) }) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (category != null) { CategoryDot(category); Spacer(Modifier.width(8.dp)) }
                        Column(Modifier.weight(1f)) { Text(entry.translation); if (category != null) Text(category.title, style = MaterialTheme.typography.bodySmall) }
                        HebrewText(entry.hebrew, Modifier.widthIn(max = 130.dp), 22)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsContent(theme: Int, setTheme: (Int) -> Unit, openDiagnostics: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Оформление", style = MaterialTheme.typography.titleLarge)
        Surface(shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(8.dp)) {
                listOf("Системная", "Светлая", "Тёмная").forEachIndexed { index, label ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { setTheme(index) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = theme == index, onClick = null, modifier = Modifier.padding(horizontal = 12.dp)); Text(label)
                    }
                }
            }
        }
        Text("Речь", style = MaterialTheme.typography.titleLarge)
        Surface(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = openDiagnostics)) {
            Column(Modifier.padding(12.dp)) { Text("Свободное распознавание речи"); Text("Запись, текст и диагностика", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
