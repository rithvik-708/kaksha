package `in`.kaksha.app.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.kaksha.app.ai.DeviceState
import `in`.kaksha.app.ai.LogEntry
import `in`.kaksha.app.ai.Route
import `in`.kaksha.app.ai.Tutor
import `in`.kaksha.app.data.Lang
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------- Ask ----------------

@Composable
fun AskScreen(tutor: Tutor, lang: Lang, onLang: (Lang) -> Unit, speak: (String, Lang) -> Unit, stopSpeaking: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<Pair<String, Route>?>(null) }
    var why by remember { mutableStateOf("") }

    fun ask(text: String) {
        if (text.isBlank() || busy) return
        busy = true; answer = null
        scope.launch {
            val out = tutor.ask(text.trim(), lang, null)
            answer = out.value to out.route; why = out.note; busy = false
            speak(out.value, lang)
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val heard = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (heard.isNotBlank()) { q = heard; ask(heard) }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Ask a doubt", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Speak or type. The answer is read aloud.", color = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.height(10.dp))
        LangPicker(lang, onLang)
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            LargeFloatingActionButton(
                onClick = {
                    val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "${lang.code}-IN")
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask your doubt")
                    }
                    runCatching { voice.launch(i) }.onFailure {
                        Toast.makeText(context, "No speech recogniser on this phone; please type instead", Toast.LENGTH_LONG).show()
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Filled.Mic, "Speak", Modifier.size(36.dp)) }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("e.g. Why do leaves look green?") },
            trailingIcon = { IconButton(onClick = { ask(q) }, enabled = !busy) { Icon(Icons.Filled.Send, "Ask") } },
        )
        Spacer(Modifier.height(6.dp))
        Text("Try:", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
        listOf(
            "What is chlorophyll?",
            "Why does a thicker wire have less resistance, and how would doubling the length change the current if V = 6 V?",
        ).forEach { s -> TextButton(onClick = { q = s; ask(s) }) { Text("▸ $s", fontSize = 13.sp) } }

        if (busy) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Thinking…", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
        }
        answer?.let { (a, route) ->
            Spacer(Modifier.height(16.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RouteChip(route)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { speak(a, lang) }) { Icon(Icons.Filled.VolumeUp, "Read aloud") }
                        IconButton(onClick = stopSpeaking) { Icon(Icons.Filled.Stop, "Stop") }
                    }
                    Text(why, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(8.dp))
                    Text(a, fontSize = 16.sp, lineHeight = 23.sp)
                }
            }
        }
    }
}

// ---------------- Router ----------------

@Composable
fun RouterScreen(tutor: Tutor) {
    var state by remember { mutableStateOf(tutor.router.sample()) }
    LaunchedEffect(Unit) { while (true) { state = tutor.router.sample(); delay(2000) } }
    val log = tutor.router.log
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Router", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Where each request ran, why, how long it took and what it cost the battery.", color = MaterialTheme.colorScheme.secondary)
        }
        item { DeviceCard(state, tutor) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Log (${log.size})", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { tutor.router.clear() }) { Text("Clear") }
            }
        }
        if (log.isEmpty()) item { Text("No requests yet. Snap a page or ask a doubt.", color = MaterialTheme.colorScheme.secondary) }
        items(log, key = { it.ts.toString() + it.task + it.route }) { LogRow(it) }
    }
}

@Composable
private fun DeviceCard(s: DeviceState, tutor: Tutor) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Live phone state", fontWeight = FontWeight.Bold)
            Stat("Thermal", "${s.thermalLabel()}" + if (!s.thermalHeadroom.isNaN()) " · headroom ${"%.2f".format(s.thermalHeadroom)}" else "", s.hot)
            Stat("Battery", "${s.batteryPct}% · ${"%.1f".format(s.batteryTempC)}°C · ${if (s.charging) "charging" else "on battery"}", s.lowBattery || s.hot)
            Stat("Free memory", "${s.availMemMb} MB" + if (s.lowMemory) " (low)" else "", s.lowMemory)
            Stat("Network", if (s.online) "online" else "offline", false)
            Stat("On-device model", if (tutor.llm.isLoaded) "loaded" else if (tutor.llm.isInstalled) "installed (loads on first use)" else "not imported: lite engine", false)
            Stat("Cloud", if (tutor.cloud.isConfigured) "opted in (${tutor.prefs.cloudModel})" else "off", false)
            if (s.simulated.isNotEmpty()) Text("Simulating: ${s.simulated.joinToString()}", color = Saffron, fontSize = 12.sp)
            val verdict = when {
                s.hot || s.lowBattery -> "Stressed: heavy work moves off the device"
                s.warm -> "Warm: quizzes may go to the cloud"
                else -> "Healthy: work stays on the phone"
            }
            Text(verdict, fontWeight = FontWeight.SemiBold, color = if (s.hot || s.lowBattery) Saffron else Leaf)
        }
    }
}

@Composable
private fun Stat(k: String, v: String, warn: Boolean) {
    Row {
        Text(k, Modifier.width(120.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
        Text(v, fontSize = 13.sp, color = if (warn) Saffron else MaterialTheme.colorScheme.onSurface, fontWeight = if (warn) FontWeight.SemiBold else FontWeight.Normal)
    }
}

private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

@Composable
private fun LogRow(e: LogEntry) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(timeFmt.format(Date(e.ts)), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(8.dp))
                Text(e.task.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                RouteChip(e.route)
            }
            Text(e.reason, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric("⏱ ${if (e.latencyMs >= 1000) "%.1f s".format(e.latencyMs / 1000.0) else "${e.latencyMs} ms"}")
                Metric("🔋 ${e.energyMah?.let { "%.2f mAh".format(it) } ?: "n/a"}")
                Metric("${e.batteryPct}% · ${"%.0f".format(e.tempC)}°C")
                if (!e.ok) Metric("FAILED")
            }
            if (e.note.isNotBlank()) Text(e.note, fontSize = 11.sp, color = if (e.ok) MaterialTheme.colorScheme.secondary else Saffron)
        }
    }
}

@Composable
private fun Metric(s: String) = Text(
    s, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
    modifier = Modifier.padding(top = 4.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp)
)

// ---------------- Settings ----------------

@Composable
fun SettingsScreen(tutor: Tutor) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = tutor.prefs
    var cloud by remember { mutableStateOf(p.cloudEnabled) }
    var key by remember { mutableStateOf(p.apiKey) }
    var model by remember { mutableStateOf(p.cloudModel) }
    var hot by remember { mutableStateOf(p.simulateHot) }
    var lowBatt by remember { mutableStateOf(p.simulateLowBattery) }
    var offline by remember { mutableStateOf(p.simulateOffline) }
    var installed by remember { mutableStateOf(tutor.llm.isInstalled) }
    var importing by remember { mutableStateOf<Long?>(null) }
    var loadMsg by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = 0
            scope.launch {
                val ok = tutor.llm.import(uri) { importing = it }
                importing = null
                installed = tutor.llm.isInstalled
                loadMsg = if (ok && installed) "Imported. Loading…" else "Import failed: ${tutor.llm.lastError ?: "file too small to be a model"}"
                if (ok && installed) {
                    loadMsg = if (tutor.llm.ensureLoaded()) "Model loaded and ready ✓" else "Could not load: ${tutor.llm.lastError}"
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

        Section("On-device model") {
            Text(
                "Kaksha works offline from the first launch with its lite engine. For full explanations and quizzes, " +
                    "import Gemma 3 1B (int4, .task file, about 550 MB) from your phone's storage once.",
                fontSize = 13.sp
            )
            Text(
                if (installed) "Installed (${tutor.llm.modelFile.length() / 1_000_000} MB)" + if (tutor.llm.isLoaded) " · loaded" else ""
                else "Not installed", fontWeight = FontWeight.SemiBold
            )
            importing?.let { Text("Copying… ${it / 1_000_000} MB") }
            if (loadMsg.isNotBlank()) Text(loadMsg, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = importing == null) { Text(if (installed) "Replace model" else "Import model") }
                if (installed) OutlinedButton(onClick = { tutor.llm.delete(); installed = false; loadMsg = "" }) { Text("Remove") }
            }
        }

        Section("Cloud help for hard doubts (optional)") {
            Text(
                "Off by default. When on, the router may send hard multi-step doubts, or work the phone is too hot or " +
                    "low to do, to the cloud. Only text is sent: never photos, scores or your history.",
                fontSize = 13.sp
            )
            Toggle("Use cloud when needed", cloud) { cloud = it; p.cloudEnabled = it }
            OutlinedTextField(
                value = key, onValueChange = { key = it; p.apiKey = it }, label = { Text("Anthropic API key") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = model, onValueChange = { model = it; p.cloudModel = it }, label = { Text("Cloud model") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }

        Section("Demo: simulate phone conditions") {
            Text("Lets you watch the router react without heating the phone or draining it.", fontSize = 13.sp)
            Toggle("Phone is hot (thermal severe, 44°C)", hot) { hot = it; p.simulateHot = it }
            Toggle("Battery low (12%, not charging)", lowBatt) { lowBatt = it; p.simulateLowBattery = it }
            Toggle("No internet", offline) { offline = it; p.simulateOffline = it }
        }

        Section("Privacy") {
            Text(
                "Photos are read on the phone and deleted; only the recognised text is kept. Topics, flashcards and quiz " +
                    "scores live in a local database on this phone and are never uploaded.",
                fontSize = 13.sp
            )
        }
        Text("Kaksha 0.1 · iQOO Builders Cup prototype", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            content()
        }
    }
}

@Composable
private fun Toggle(label: String, v: Boolean, on: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { on(!v) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = v, onCheckedChange = on)
    }
}
