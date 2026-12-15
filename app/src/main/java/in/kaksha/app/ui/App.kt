package `in`.kaksha.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import `in`.kaksha.app.ai.Route
import `in`.kaksha.app.ai.Tutor
import `in`.kaksha.app.data.Card as SrsCard
import `in`.kaksha.app.data.Lang
import `in`.kaksha.app.data.Topic
import kotlinx.coroutines.launch
import java.io.File

enum class Tab(val label: String) { HOME("Learn"), ASK("Ask"), ROUTER("Router"), SETTINGS("Settings") }

sealed interface Overlay {
    data class Review(val text: String, val note: String, val lang: Lang) : Overlay
    data class Working(val what: String) : Overlay
    data class TopicView(val id: Long, val note: String = "") : Overlay
    data object Revision : Overlay
}

@Composable
fun KakshaApp(tutor: Tutor, speak: (String, Lang) -> Unit, stopSpeaking: () -> Unit) = KakshaTheme {
    var tab by remember { mutableStateOf(Tab.HOME) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    var lang by remember { mutableStateOf(tutor.prefs.lang) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun setLang(l: Lang) { lang = l; tutor.prefs.lang = l }

    fun studyText(text: String, l: Lang) {
        overlay = Overlay.Working("Making your study pack…")
        scope.launch {
            val out = tutor.study(text, l)
            val id = tutor.db.saveTopic(text, l, out.value, out.note)
            refresh++
            overlay = Overlay.TopicView(id, out.note)
        }
    }

    fun ocr(uri: Uri) {
        overlay = Overlay.Working("Reading the page on your phone…")
        scope.launch {
            val r = tutor.read(uri)
            overlay = Overlay.Review(r.value.text, r.note, lang)
        }
    }

    var pendingPhoto by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pendingPhoto
        if (ok && u != null) ocr(u)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) ocr(u)
    }
    fun snap() {
        val dir = File(context.cacheDir, "snaps").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // photos are temporary: only the text is kept
        val f = File(dir, "page_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        pendingPhoto = uri
        runCatching { camera.launch(uri) }.onFailure {
            android.widget.Toast.makeText(context, "No camera app found; pick a photo instead", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    BackHandler(enabled = overlay != null && overlay !is Overlay.Working) { overlay = null; stopSpeaking() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val o = overlay) {
            is Overlay.Working -> WorkingScreen(o.what)
            is Overlay.Review -> ReviewScreen(
                o, onBack = { overlay = null }, onLang = ::setLang,
                onGo = { text, l -> setLang(l); studyText(text, l) },
            )
            is Overlay.TopicView -> {
                val topic = remember(o.id, refresh) { tutor.db.topic(o.id) }
                if (topic == null) overlay = null
                else TopicScreen(tutor, topic, o.note, speak, stopSpeaking, onBack = { overlay = null; stopSpeaking(); refresh++ },
                    onDelete = { tutor.db.deleteTopic(topic.id); overlay = null; refresh++ })
            }
            Overlay.Revision -> RevisionScreen(tutor, onBack = { overlay = null; refresh++ })
            null -> Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t, onClick = { tab = t },
                                icon = {
                                    Icon(
                                        when (t) {
                                            Tab.HOME -> Icons.Outlined.MenuBook
                                            Tab.ASK -> Icons.Outlined.RecordVoiceOver
                                            Tab.ROUTER -> Icons.Outlined.Memory
                                            Tab.SETTINGS -> Icons.Outlined.Settings
                                        }, null
                                    )
                                },
                                label = { Text(t.label) },
                            )
                        }
                    }
                },
            ) { pad ->
                Box(Modifier.padding(pad).statusBarsPadding()) {
                    when (tab) {
                        Tab.HOME -> HomeScreen(
                            tutor, refresh, lang, ::setLang,
                            onSnap = ::snap,
                            onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onSample = { s -> overlay = Overlay.Review(s.text, "Sample page (no camera needed)", s.lang) },
                            onType = { overlay = Overlay.Review("", "Type or paste your notes", lang) },
                            onOpen = { overlay = Overlay.TopicView(it.id) },
                            onRevise = { overlay = Overlay.Revision },
                        )
                        Tab.ASK -> AskScreen(tutor, lang, ::setLang, speak, stopSpeaking)
                        Tab.ROUTER -> RouterScreen(tutor)
                        Tab.SETTINGS -> SettingsScreen(tutor)
                    }
                }
            }
        }
    }
}

@Composable
fun WorkingScreen(what: String) {
    var secs by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); secs++ } }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(20.dp))
        Text(what, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text("${secs}s · the router picks where each step runs", color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp)
    }
}

@Composable
fun LangPicker(lang: Lang, onLang: (Lang) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Lang.entries.forEach { l ->
            FilterChip(selected = lang == l, onClick = { onLang(l) }, label = { Text(l.label) })
        }
    }
}

@Composable
fun HomeScreen(
    tutor: Tutor, refresh: Int, lang: Lang, onLang: (Lang) -> Unit,
    onSnap: () -> Unit, onGallery: () -> Unit, onSample: (Samples.Sample) -> Unit, onType: () -> Unit,
    onOpen: (Topic) -> Unit, onRevise: () -> Unit,
) {
    val topics = remember(refresh) { tutor.db.topics() }
    val due = remember(refresh) { tutor.db.dueCards() }
    var showSamples by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Kaksha", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Your offline tutor. Snap a page, learn it, practise it.", color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(10.dp))
            Text("Explain in", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
            LangPicker(lang, onLang)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text("📸 Snap", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Textbook page, notebook or the classroom board.", fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onSnap, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Icon(Icons.Filled.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text("Snap a page", fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onGallery, Modifier.weight(1f)) { Text("Photo") }
                        OutlinedButton(onClick = { showSamples = !showSamples }, Modifier.weight(1f)) { Text("Sample") }
                        OutlinedButton(onClick = onType, Modifier.weight(1f)) { Text("Type") }
                    }
                    if (showSamples) Samples.all.forEach { s ->
                        TextButton(onClick = { onSample(s) }) { Text("▸ ${s.name}") }
                    }
                }
            }
        }
        item {
            Card(
                Modifier.fillMaxWidth().clickable(enabled = due.isNotEmpty(), onClick = onRevise),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("🔁 Today's revision", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            if (due.isEmpty()) "Nothing due. Snap a page to start." else
                                "${due.size} card${if (due.size == 1) "" else "s"} due from " +
                                    due.map { it.topicTitle }.distinct().take(3).joinToString(", "),
                            fontSize = 14.sp
                        )
                    }
                    if (due.isNotEmpty()) FilledTonalButton(onClick = onRevise) { Text("Start") }
                }
            }
        }
        if (topics.isNotEmpty()) item {
            Text("My topics", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp))
        }
        items(topics, key = { it.id }) { t -> TopicRow(t, due) { onOpen(t) } }
    }
}

@Composable
private fun TopicRow(t: Topic, due: List<SrsCard>, onClick: () -> Unit) {
    val dueHere = due.count { it.topicId == t.id }
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(t.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                buildString {
                    append(t.lang.label); append(" · "); append("${t.pack.flashcards.size} cards · ${t.pack.quiz.size} quiz Qs")
                    t.bestScore?.let { append(" · best $it%") }
                    if (dueHere > 0) append(" · $dueHere due")
                },
                fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary
            )
            if (t.bestScore != null && t.bestScore < 60) Text("Weak topic: back in today's revision", fontSize = 12.sp, color = Saffron)
        }
    }
}

@Composable
fun ReviewScreen(o: Overlay.Review, onBack: () -> Unit, onLang: (Lang) -> Unit, onGo: (String, Lang) -> Unit) {
    var text by remember { mutableStateOf(o.text) }
    var lang by remember { mutableStateOf(o.lang) }
    val tooLittle = text.trim().length < 40
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Check the text", fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RouteChip(Route.DEVICE_OCR); Spacer(Modifier.width(8.dp))
            Text(o.note, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary, maxLines = 2)
        }
        if (o.text.isNotEmpty() && o.text.length < 40) {
            Text(
                "Very little text found. The photo may be blurry, too dark or cut off. Hold the phone steady, fill the frame with the page, and try again.",
                color = Saffron, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)
            )
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp),
            placeholder = { Text("The page text appears here. Fix any mistakes, or type your notes.") },
        )
        if (text.length > 2500) Text(
            "Long page (${text.length} chars): the on-device model reads the first ~2,500; the cloud and lite engines read all of it.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary
        )
        Text("Explain in", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
        LangPicker(lang) { lang = it; onLang(it) }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { onGo(text.trim(), lang) }, enabled = !tooLittle, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Make my study pack", fontSize = 16.sp)
        }
    }
}
