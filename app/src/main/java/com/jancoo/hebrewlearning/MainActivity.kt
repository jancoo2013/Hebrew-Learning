package com.jancoo.hebrewlearning

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        // Migrate previous system/light preferences without touching learning history.
        getSharedPreferences("heb_ui", MODE_PRIVATE).edit().putInt("theme", 2).apply()
        val repository = CatalogRepository(applicationContext.assets::open, expanded = true)
        setContent {
            MaterialTheme(colorScheme = appColorScheme(true), typography = appTypography()) {
                HebrewLearningApp(repository, speech, { lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }, 2) {}
            }
        }
    }
}

/** Shared production palette for the activity and screenshot harness. */
internal fun appColorScheme(dark: Boolean): ColorScheme = if (dark) darkColorScheme(
        primary = Color(0xFF55B2FA), onPrimary = Color(0xFF10243F),
        primaryContainer = Color(0xFF223D63), onPrimaryContainer = Color(0xFFE0EEFF),
        background = Color(0xFF23272C), onBackground = Color(0xFFE9E9E9),
        surface = Color(0xFF292A2C), onSurface = Color(0xFFE9E9E9),
        surfaceVariant = Color(0xFF37383A), onSurfaceVariant = Color(0xFFD0D0D0),
        secondary = Color(0xFFDEC46E), outline = Color(0xFF77797C))
    else lightColorScheme(
        primary = Color(0xFF2165D4), onPrimary = Color.White,
        primaryContainer = Color(0xFFE4F0FF), onPrimaryContainer = Color(0xFF12458B),
        background = Color(0xFFF3F7FD), onBackground = Color(0xFF152642),
        surface = Color.White, onSurface = Color(0xFF152642),
        surfaceVariant = Color(0xFFE7EFF9), onSurfaceVariant = Color(0xFF425670),
        secondary = Color(0xFF486888), outline = Color(0xFF7B8DA5))

private enum class Destination(val label: Int, val icon: Int, val accent: Long) {
    Study(R.string.tab_home, R.drawable.heb_nav_study, 0xFF55B2FA),
    Lessons(R.string.tab_lessons, R.drawable.heb_nav_lessons_new, 0xFF55B2FA),
    Assessment(R.string.tab_assessment, R.drawable.heb_nav_assessment, 0xFFFFD45B),
    // Retain the serialized enum name for compatibility with saved navigation state.
    Dictionary(R.string.tab_dictionary, R.drawable.heb_nav_dictionary_new, 0xFFD8C28D),
    Settings(R.string.tab_settings, R.drawable.heb_nav_settings, 0xFFB5C4D2),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HebrewLearningApp(repository: CatalogRepository, speech: SpeechAttempt, canRecord: () -> Boolean,
                              theme: Int, setTheme: (Int) -> Unit) {
    GradientEnvironment { HebrewLearningAppContent(repository, speech, canRecord, theme, setTheme) }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HebrewLearningAppContent(repository: CatalogRepository, speech: SpeechAttempt, canRecord: () -> Boolean,
                              theme: Int, setTheme: (Int) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE) }
    // Completion in SQLite is authoritative for new placements. Existing completed
    // installations retain their original level and history, without invented answers.
    var placed by rememberSaveable { mutableStateOf(prefs.getBoolean("placement_complete", false)) }
    var welcomeDone by rememberSaveable { mutableStateOf(prefs.getBoolean("welcome_complete", false)) }
    val progressStore = remember(context.applicationContext) { ProgressStore(context.applicationContext) }
    var placementSummaryPending by rememberSaveable { mutableStateOf(prefs.getBoolean("placement_summary_pending_v3", false)) }
    var placementChecked by remember { mutableStateOf(false) }
    var placementError by remember { mutableStateOf(false) }
    var placementRetry by rememberSaveable { mutableIntStateOf(0) }
    var placementPending by rememberSaveable { mutableStateOf<IntArray?>(null) }
    var placementAt by rememberSaveable { mutableLongStateOf(0L) }
    var retakingPlacement by rememberSaveable { mutableStateOf(false) }
    var loadAttempt by rememberSaveable { mutableIntStateOf(0) }
    val state by produceState<CatalogState>(CatalogState.Loading, repository, loadAttempt) {
        value = withContext(Dispatchers.IO) { repository.load() }
    }
    var destination by rememberSaveable { mutableStateOf(Destination.Study) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var personalOpen by rememberSaveable { mutableStateOf(prefs.getBoolean("course_auto_open_pending", false)) }
    var dictionaryId by rememberSaveable { mutableStateOf<String?>(null) }
    var lessonMapScope by rememberSaveable { mutableStateOf<String?>(null) }
    var quizReturnMap by rememberSaveable { mutableStateOf(false) }
    var quizReturnMapScope by rememberSaveable { mutableStateOf<String?>(null) }
    var quizReturnCategory by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(placed, placementPending, placementRetry, state) {
        if (placed) return@LaunchedEffect
        val pending = placementPending
        val currentCatalog = (state as? CatalogState.Ready)?.catalog
        if (pending != null && currentCatalog == null) return@LaunchedEffect
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val result = if (pending == null) progressStore.readCalibratedPlacement()
                else {
                    val catalog = requireNotNull(currentCatalog)
                    progressStore.completeCalibratedPlacement(
                        AdaptivePlacementSubmission.calibrated(pending[0],
                            pending.copyOfRange(1, 1 + (pending.size - 1) / 2),
                            pending.copyOfRange(1 + (pending.size - 1) / 2, pending.size),
                            catalog.difficultyBands, (placementQuestions(catalog.entries, catalog.rootRuntime).keys +
                                RecognitionBank.questions(catalog.entries).keys), placementAt))
                }
                if (result != null) {
                    val editor = prefs.edit().putInt("placement_level", result.selectedLevel)
                        .putInt("placement_score", result.correct)
                        .putInt("placement_band", result.suggestedBand)
                        .putInt("placement_confirmed_band", result.confirmedBand ?: 0)
                        .putInt("placement_answered", result.answered)
                        .putInt("placement_unknown", result.unknown)
                        .putBoolean("placement_v2_complete", true)
                        .putBoolean("placement_v3_complete", true)
                        .putBoolean("placement_complete", true)
                        .putBoolean("placement_summary_pending_v3", result.selectedLevel != 0)
                        .putBoolean("course_auto_open_pending", result.selectedLevel == 0)
                        .putInt("difficulty_current", result.suggestedBand)
                    // An explicit new assessment replaces the starting difficulty, not the learning history.
                    editor.putInt("difficulty_since", progressStore.read().size).putInt("difficulty_catalog_version", 2)
                    check(editor.commit()) { "Placement cache write failed" }
                }
                result
            }
        }
        if (saved.isSuccess) {
            val completed = saved.getOrNull()
            if (completed != null) {
                placementPending = null; retakingPlacement = false
                placementSummaryPending = completed.selectedLevel != 0
                if (completed.selectedLevel == 0) {
                    destination = Destination.Study
                    categoryId = null
                    personalOpen = true
                }
                placed = true
            }
            else placementChecked = true
        } else placementError = true
    }
    val destinationState = rememberSaveableStateHolder()
    // Recover installations that already skipped placement but were left on its summary.
    val skippedPending = placed && placementSummaryPending &&
        prefs.getInt("placement_level", -1) == 0 && prefs.getInt("placement_answered", -1) == 0
    LaunchedEffect(skippedPending) {
        if (skippedPending && prefs.edit().putBoolean("placement_summary_pending_v3", false)
                .putBoolean("course_auto_open_pending", true).commit()) {
            placementSummaryPending = false
            destination = Destination.Study
            categoryId = null
            personalOpen = true
        }
    }
    LaunchedEffect(placed, personalOpen) {
        if (placed && personalOpen && prefs.getBoolean("course_auto_open_pending", false))
            prefs.edit().remove("course_auto_open_pending").commit()
    }
    fun openCourseCheck() {
        speech.cancel()
        quizReturnCategory = categoryId
        quizReturnMap = destination == Destination.Lessons
        quizReturnMapScope = lessonMapScope
        personalOpen = false
        categoryId = null
        destination = Destination.Assessment
    }
    fun returnToCourse() {
        if (quizReturnMap) {
            destination = Destination.Lessons
            lessonMapScope = quizReturnMapScope
            personalOpen = false
            categoryId = null
        } else {
            destination = Destination.Study
            categoryId = quizReturnCategory
            personalOpen = categoryId == null
        }
        quizReturnCategory = null
        quizReturnMap = false
        quizReturnMapScope = null
    }
    fun back() {
        speech.cancel()
        when {
            diagnosticsOpen -> diagnosticsOpen = false
            destination == Destination.Dictionary && dictionaryId != null -> dictionaryId = null
            destination == Destination.Lessons && lessonMapScope != null -> lessonMapScope = null
            personalOpen -> personalOpen = false
            categoryId != null -> categoryId = null
            destination == Destination.Assessment && quizReturnMap -> returnToCourse()
            else -> { destination = Destination.Study; lessonMapScope = null; quizReturnMap = false; quizReturnMapScope = null }
        }
    }
    BackHandler(enabled = placed && (diagnosticsOpen || dictionaryId != null || lessonMapScope != null || categoryId != null || personalOpen || destination != Destination.Study)) { back() }
    fun cancelRetest() {
        if (retakingPlacement && placementPending == null) {
            retakingPlacement = false
            placementError = false
            placed = true
            destination = Destination.Settings
        }
    }
    BackHandler(enabled = !placed && retakingPlacement && placementPending == null) { cancelRetest() }
    if (placementSummaryPending && placed && !skippedPending) {
        val result = AdaptivePlacementResult(
            prefs.getInt("placement_level", 0), prefs.getInt("placement_score", 0),
            prefs.getInt("placement_band", 1), prefs.getInt("placement_confirmed_band", 0).takeIf { it != 0 },
            prefs.getInt("placement_answered", 0), prefs.getInt("placement_unknown", 0))
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                JerusalemBackdrop(Modifier.matchParentSize())
                PlacementResultScreen(result) {
                    if (prefs.edit().putBoolean("placement_summary_pending_v3", false).commit()) {
                        placementSummaryPending = false
                        destination = Destination.Study
                        categoryId = null
                        personalOpen = true
                    }
                }
            }
        }
        return
    }
    if (!placed) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                JerusalemBackdrop(Modifier.matchParentSize())
                when {
                    placementError -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        UiText("Не удалось сохранить или восстановить результаты начальной проверки.")
                        ReferenceButton(onClick = { placementError = false; placementRetry++ }) { UiText("Повторить") }
                    }
                    !placementChecked || placementPending != null -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator()
                        UiText(if (placementPending != null) "Сохраняем результаты…" else "Проверяем сохранённые данные…")
                    }
                    else -> when (val current = state) {
                        is CatalogState.Ready -> if (!welcomeDone) WelcomeScreen {
                            if (prefs.edit().putBoolean("welcome_complete", true).commit()) welcomeDone = true
                        } else PlacementScreen(current.catalog.entries, current.catalog.difficultyBands,
                            runtime = current.catalog.rootRuntime,
                            onCancel = if (retakingPlacement) ({ cancelRetest() }) else null) { level, wordNumbers, results ->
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
    val learningHome = destination == Destination.Study && categoryId == null && !personalOpen && !diagnosticsOpen
    Box(Modifier.fillMaxSize()) {
    if (learningHome) HomeLayeredBackdrop(Modifier.matchParentSize())
    else JerusalemBackdrop(Modifier.matchParentSize(), showFoliage = false)
    Scaffold(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            if (!learningHome) TopAppBar(title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(painterResource(destination.icon), null, tint = Color.Unspecified, modifier = Modifier.size(30.dp))
                    UiText(when {
                        diagnosticsOpen -> "Свободное распознавание речи"
                        destination == Destination.Study || (destination == Destination.Lessons && lessonMapScope != null) -> "Обучение"
                        else -> stringResource(destination.label)
                    }, fontWeight = FontWeight.Normal)
                }
            }, navigationIcon = {
                if (personalOpen || categoryId != null || dictionaryId != null || diagnosticsOpen || destination == Destination.Settings || (destination == Destination.Lessons && lessonMapScope != null)) TextButton(onClick = { back() }) { UiText("Назад") }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent))
        },
        bottomBar = {
            OnGradientSurface(if (learningHome) homeGraphite else gradientStops.last().second) { SquareNavigation(destination) { tab ->
                if (destination != tab || personalOpen || diagnosticsOpen || dictionaryId != null || lessonMapScope != null || categoryId != null) {
                    speech.cancel()
                    diagnosticsOpen = false
                    dictionaryId = null
                    lessonMapScope = null
                    categoryId = null
                    personalOpen = false
                    quizReturnCategory = null
                    quizReturnMap = false
                    quizReturnMapScope = null
                    destination = tab
                }
            } }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            destinationState.SaveableStateProvider(destination.name) {
                when {
                    diagnosticsOpen -> SpeechDiagnosticScreen(speech, canRecord) { back() }
                    destination == Destination.Settings -> SettingsContent(
                        openDiagnostics = { diagnosticsOpen = true },
                        onRetest = if (!prefs.getBoolean("placement_v3_complete", false)) ({
                            speech.cancel()
                            placementPending = null; placementError = false; placementChecked = false
                            welcomeDone = true; categoryId = null; dictionaryId = null; lessonMapScope = null
                            retakingPlacement = true
                            lessonMapScope = null
                            destination = Destination.Study; placed = false
                        }) else null)
                    else -> when (val current = state) {
                        CatalogState.Loading -> CatalogStatus(R.string.catalog_loading)
                        CatalogState.Unavailable -> CatalogStatus(R.string.catalog_unavailable) { loadAttempt++ }
                        CatalogState.Invalid -> CatalogStatus(R.string.catalog_invalid) { loadAttempt++ }
                        is CatalogState.Ready -> {
                            val catalog = current.catalog
                            when (destination) {
                                Destination.Study -> {
                                    val category = catalog.categories.firstOrNull { it.id == categoryId }
                                    if (personalOpen) CourseStudyScreen(catalog, PERSONAL_COURSE, speech, canRecord,
                                        onCheck = { openCourseCheck() }, onDone = { personalOpen = false })
                                    else if (category == null) CompositionLocalProvider(LocalHomeGraphite provides true) { LearningHome(
                                        catalog = catalog,
                                        onOpen = { categoryId = it },
                                        onSettings = { speech.cancel(); destination = Destination.Settings },
                                        onPersonal = { personalOpen = true },
                                    ) }
                                    else key(category.id) {
                                        CourseStudyScreen(catalog, category.id, speech, canRecord,
                                            onCheck = { openCourseCheck() }, onDone = { categoryId = null })
                                    }
                                }
                                Destination.Lessons -> {
                                    val selectedScope = lessonMapScope
                                    if (selectedScope != null) key(selectedScope) {
                                        CourseStudyScreen(catalog, selectedScope, speech, canRecord,
                                            onCheck = { openCourseCheck() }, onDone = { lessonMapScope = null })
                                    } else CourseMapScreen(catalog, speech, onOpenLesson = { lessonMapScope = it },
                                        onCheck = { openCourseCheck() })
                                }
                                Destination.Assessment -> CourseAssessmentScreen(catalog, speech, canRecord) { returnToCourse() }
                                Destination.Dictionary -> ProgressSection(
                                    catalog, true, dictionaryId,
                                    onDictionary = {},
                                    onWord = { dictionaryId = it },
                                )
                                Destination.Settings -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SquareNavigation(destination: Destination, onSelect: (Destination) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = referenceDark()
    Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()
        .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Destination.entries.filter { it != Destination.Settings }.forEach { tab ->
            val selected = destination == tab
            val accent = Color(tab.accent)
            Column(Modifier.weight(1f).heightIn(min = 72.dp)
                .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab) })
                .padding(horizontal = 1.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dark) {
                    val art = when (tab) {
                        Destination.Study -> R.drawable.heb_r8_nav_home
                        Destination.Lessons -> R.drawable.heb_nav_lessons_new
                        Destination.Assessment -> R.drawable.heb_r8_nav_check
                        Destination.Dictionary -> R.drawable.heb_nav_dictionary_new
                        Destination.Settings -> R.drawable.heb_r8_nav_settings
                    }
                    Box(Modifier.size(48.dp, 42.dp)
                        .then(if (selected) Modifier.drawBehind {
                            val radius = maxOf(size.width, size.height) / 2f + 13.dp.toPx()
                            drawCircle(Brush.radialGradient(
                                0f to accent.copy(alpha = .90f),
                                .61f to accent.copy(alpha = .76f),
                                .82f to accent.copy(alpha = .26f),
                                1f to accent.copy(alpha = 0f),
                                center = center, radius = radius
                            ), radius = radius, center = center)
                        } else Modifier),
                        contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Image(painterResource(art), null,
                            Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                    }
                } else Icon(painterResource(tab.icon), null, tint = Color.Unspecified,
                    modifier = Modifier.size(41.dp))
                UiText(stringResource(tab.label), color = if (selected) {
                    if (dark) accent else accent.copy(alpha = 1f)
                } else colors.onSurface,
                    fontWeight = FontWeight.Normal, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun CatalogStatus(message: Int, onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (onRetry == null) CircularProgressIndicator()
        UiText(stringResource(message))
        if (onRetry != null) ReferenceButton(onClick = onRetry) { UiText(stringResource(R.string.retry)) }
    }
}

@Composable
private fun CategoryDot(category: VocabularyCategory) {
    Box(Modifier.size(20.dp).background(Color(category.backgroundColor), CircleShape).border(1.dp, Color(category.borderColor), CircleShape))
}

@Composable
internal fun DictionaryList(catalog: Catalog, learnedIds: Set<String>, onOpen: (String) -> Unit) {
    var allWords by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    val filtered = remember(query, selected, catalog, allWords, learnedIds) {
        catalog.entries.filter { (allWords || it.id in learnedIds) &&
            (selected.isEmpty() || it.categoryId == selected) &&
            (it.hebrew.contains(query.trim(), true) || it.hebrewWithNiqqud.orEmpty().contains(query.trim(), true) || it.translation.contains(query.trim(), true)) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            UiText("Словарь иврита", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !allWords, onClick = { allWords = false },
                    label = { UiText("Изученные (${learnedIds.size})") }, modifier = Modifier.weight(1f))
                FilterChip(selected = allWords, onClick = { allWords = true },
                    label = { UiText("Все (${catalog.entries.size})") }, modifier = Modifier.weight(1f))
            }
            UiText(if (allWords) "Полный словарь" else "Просмотренные и подтверждённо знакомые слова",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                shape = RoundedCornerShape(25.dp), label = { UiText("Поиск слова") },
                placeholder = { UiText("Иврит или русский") }, colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ReferenceButton(onClick = { expanded = true }) {
                    UiText(catalog.categories.firstOrNull { it.id == selected }?.title ?: "Все категории")
                    UiText("  ▾")
                }
                DropdownMenu(expanded, { expanded = false }) {
                    DropdownMenuItem(text = { UiText("Все категории") }, onClick = { selected = ""; expanded = false })
                    catalog.categories.forEach { c -> DropdownMenuItem(text = { UiText(c.title) }, onClick = { selected = c.id; expanded = false }) }
                }
            }
            UiText("${filtered.size} слов", style = MaterialTheme.typography.bodySmall)
        }
        if (filtered.isEmpty()) DesignPanel {
            UiText(if (!allWords && learnedIds.isEmpty()) "Пока нет изученных слов" else "Слова не найдены", fontWeight = FontWeight.Normal)
            UiText(if (!allWords && learnedIds.isEmpty()) "Слова появятся здесь по мере обучения." else "Измени запрос или сбрось фильтр.")
            if (!allWords) TextButton(onClick = { allWords = true; query = ""; selected = "" }) { UiText("Открыть все слова") }
            else TextButton(onClick = { query = ""; selected = "" }) { UiText("Очистить поиск") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(top = 3.dp, bottom = 12.dp)) {
            items(filtered, key = VocabularyEntry::id) { entry ->
                val category = catalog.categories.firstOrNull { it.id == entry.categoryId }
                val shape = RoundedCornerShape(panelCorner)
                val accent = category?.let { Color(it.borderColor) } ?: MaterialTheme.colorScheme.primary
                val dark = MaterialTheme.colorScheme.background.luminance() < 0.2f
                LayeredPanel(Modifier.fillMaxWidth(), backing = accent, depth = 4.dp,
                    frontModifier = Modifier.clickable(role = Role.Button) { onOpen(entry.id) }) {
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (category != null) {
                        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Color(category.backgroundColor)),
                            contentAlignment = Alignment.Center) {
                            val iconId = when (category.id) {
                                "communication" -> R.drawable.heb_cat_communication
                                "relations" -> R.drawable.heb_cat_relations
                                "verbs_basic" -> R.drawable.heb_cat_verbs_basic
                                "verbs_daily" -> R.drawable.heb_cat_verbs_daily
                                "people_health" -> R.drawable.heb_cat_people_health
                                "home_objects" -> R.drawable.heb_cat_home_objects
                                "food_drink" -> R.drawable.heb_cat_food_drink
                                "city_work_services" -> R.drawable.heb_cat_city_work_services
                                "time_numbers" -> R.drawable.heb_cat_time_numbers
                                "qualities_states" -> R.drawable.heb_cat_qualities_states
                                else -> R.drawable.ic_dictionary
                            }
                            val wordArt = learningCardArt(entry.id)
                            if (wordArt != null) androidx.compose.foundation.Image(painterResource(wordArt), null,
                                Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            else Icon(painterResource(iconId), null, tint = Color(0xFF101820), modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        HebrewText(entry.hebrew, Modifier, 22, layerInk)
                        UiText(entry.translation, fontWeight = FontWeight.Normal)
                        UiText(entry.pronunciation, style = MaterialTheme.typography.bodySmall)
                    }
                    Box(Modifier.size(22.dp).clip(CircleShape)
                        .background(if (entry.id in learnedIds) Color(0xFF4E9829) else Color.Transparent)
                        .border(1.dp, if (entry.id in learnedIds) Color(0xFFA4E66A) else MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (entry.id in learnedIds) Text("✓", color = Color.White, fontWeight = FontWeight.Normal)
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun SettingsContent(openDiagnostics: () -> Unit, onRetest: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val placementPrefs = LocalContext.current.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE)
        val dark = referenceDark()
        if (placementPrefs.getBoolean("placement_v3_complete", false)) DesignPanel(neutral = true) {
            UiText("Начальная проверка словаря", color = skyAccent(dark), fontWeight = FontWeight.Normal)
            val recommended = placementPrefs.getInt("placement_band", 1).coerceIn(1, 6)
            val confirmed = placementPrefs.getInt("placement_confirmed_band", 0)
            UiText("Рекомендуемая стартовая сложность: " + courseLevelForBand(recommended) + " из 3")
            UiText("Правильных ответов: " + placementPrefs.getInt("placement_score", 0) + " из " +
                placementPrefs.getInt("placement_answered", 0))
            UiText(if (confirmed == recommended) "Подтверждена короткой проверкой слов от простых к сложным."
                else "Предварительная рекомендация, не подтверждённый диапазон.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            UiText("Текущую сложность можно выбрать на главной странице.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onRetest != null) DesignPanel(neutral = true) {
            UiText("Начальная проверка", color = skyAccent(dark), fontWeight = FontWeight.Normal)
            UiText("Новая проверка уточнит стартовую сложность. История обучения сохранится.", style = MaterialTheme.typography.bodySmall)
            ReferenceButton(onClick = onRetest, modifier = Modifier.fillMaxWidth()) { UiText("Пройти проверку") }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            UiText("Звук и озвучка", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
            LayeredPanel(Modifier.fillMaxWidth(), frontModifier = Modifier.clickable(role = Role.Button, onClick = openDiagnostics)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).background(actionBlueBrush, RoundedCornerShape(layeredCorner)),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_assessment), null, tint = layerGold)
                }
                Column(Modifier.weight(1f)) {
                    UiText("Свободное распознавание речи", fontWeight = FontWeight.Normal)
                    UiText("Запись, текст и диагностика", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                UiText("›", color = layerInk, style = MaterialTheme.typography.titleLarge)
            }
            }
        }
    }
}
