package `in`.kaksha.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.kaksha.app.ai.Tutor
import `in`.kaksha.app.data.Flashcard
import `in`.kaksha.app.data.Lang
import `in`.kaksha.app.data.Srs
import `in`.kaksha.app.data.Topic

@Composable
fun TopicScreen(
    tutor: Tutor, topic: Topic, note: String,
    speak: (String, Lang) -> Unit, stopSpeaking: () -> Unit,
    onBack: () -> Unit, onDelete: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text(topic.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 2)
                Text(note.ifBlank { topic.engine }, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete topic") }
        }
        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            listOf("Learn", "Flashcards", "Quiz").forEachIndexed { i, s ->
                Tab(selected = tab == i, onClick = { tab = i; stopSpeaking() }, text = { Text(s) })
            }
        }
        when (tab) {
            0 -> LearnTab(topic, speak)
            1 -> FlashcardsTab(topic.pack.flashcards)
            2 -> QuizTab(tutor, topic)
        }
    }
}

@Composable
private fun LearnTab(topic: Topic, speak: (String, Lang) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Key points", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            FilledTonalButton(onClick = { speak(topic.pack.keyPoints.joinToString(". "), topic.lang) }) {
                Icon(Icons.Filled.VolumeUp, null); Spacer(Modifier.width(6.dp)); Text("Read aloud")
            }
        }
        Spacer(Modifier.height(8.dp))
        topic.pack.keyPoints.forEachIndexed { i, p ->
            Card(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Row(Modifier.padding(14.dp)) {
                    Text("${i + 1}", fontWeight = FontWeight.Bold, color = Saffron, fontSize = 18.sp, modifier = Modifier.width(26.dp))
                    Text(p, fontSize = 16.sp, lineHeight = 23.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        var showSource by remember { mutableStateOf(false) }
        TextButton(onClick = { showSource = !showSource }) { Text(if (showSource) "Hide original page" else "Show original page") }
        if (showSource) Text(topic.sourceText, fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
fun FlipCard(front: String, back: String, flipped: Boolean, onFlip: () -> Unit, modifier: Modifier = Modifier) {
    val rot by animateFloatAsState(if (flipped) 180f else 0f, tween(350), label = "flip")
    Card(
        modifier.fillMaxWidth().heightIn(min = 220.dp)
            .graphicsLayer { rotationY = rot; cameraDistance = 12 * density }
            .clickable(onClick = onFlip),
        colors = CardDefaults.cardColors(
            containerColor = if (rot > 90f) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 220.dp).padding(20.dp)
                .graphicsLayer { rotationY = if (rot > 90f) 180f else 0f },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (rot > 90f) "ANSWER" else "QUESTION", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(10.dp))
                Text(if (rot > 90f) back else front, fontSize = 19.sp, textAlign = TextAlign.Center, lineHeight = 26.sp)
            }
        }
    }
}

@Composable
private fun FlashcardsTab(cards: List<Flashcard>) {
    if (cards.isEmpty()) { Text("No flashcards for this page.", Modifier.padding(16.dp)); return }
    var i by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Card ${i + 1} of ${cards.size} · tap to flip", color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        FlipCard(cards[i].front, cards[i].back, flipped, { flipped = !flipped })
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { i = (i - 1 + cards.size) % cards.size; flipped = false }) { Text("Previous") }
            Button(onClick = { i = (i + 1) % cards.size; flipped = false }) { Text("Next") }
        }
        Spacer(Modifier.height(10.dp))
        Text("These cards are also in Today's revision, scheduled by spaced repetition.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun QuizTab(tutor: Tutor, topic: Topic) {
    val qs = topic.pack.quiz
    if (qs.isEmpty()) { Text("No quiz for this page.", Modifier.padding(16.dp)); return }
    var i by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (done) {
            val pct = score * 100 / qs.size
            Text("You scored $score / ${qs.size}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                if (pct >= 80) "Excellent! This topic will come back in a few days to keep it fresh."
                else if (pct >= 60) "Good. A little more practice and you've got it."
                else "This is a weak topic for now, so its flashcards are back in Today's revision.",
                fontSize = 16.sp
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = { i = 0; picked = null; score = 0; done = false }) { Text("Try again") }
            return@Column
        }
        val q = qs[i]
        Text("Question ${i + 1} of ${qs.size}", color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp)
        LinearProgressIndicator(progress = { (i + 1f) / qs.size }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
        Text(q.question, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp)
        Spacer(Modifier.height(12.dp))
        q.options.forEachIndexed { k, opt ->
            val color = when {
                picked == null -> MaterialTheme.colorScheme.surfaceContainerLow
                k == q.answerIndex -> Color(0xFFD9F2DF)
                k == picked -> Color(0xFFF8D7D3)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            Card(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(enabled = picked == null) {
                    picked = k; if (k == q.answerIndex) score++
                },
                colors = CardDefaults.cardColors(containerColor = color)
            ) { Text("${'A' + k}.  $opt", Modifier.padding(14.dp), fontSize = 16.sp) }
        }
        if (picked != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                (if (picked == q.answerIndex) "✓ Correct. " else "✗ Not quite. ") + q.why,
                fontSize = 14.sp, color = if (picked == q.answerIndex) Leaf else Saffron
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                if (i + 1 < qs.size) { i++; picked = null } else {
                    done = true
                    tutor.db.recordQuiz(topic.id, score, qs.size)
                }
            }, Modifier.fillMaxWidth()) { Text(if (i + 1 < qs.size) "Next question" else "See my score") }
        }
    }
}

@Composable
fun RevisionScreen(tutor: Tutor, onBack: () -> Unit) {
    var queue by remember { mutableStateOf(tutor.db.dueCards()) }
    var flipped by remember { mutableStateOf(false) }
    var reviewed by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Today's revision", fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        val card = queue.firstOrNull()
        if (card == null) {
            Spacer(Modifier.height(40.dp))
            Text("🎉 All done for today!", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text("$reviewed cards reviewed. Come back tomorrow.", Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(20.dp))
            Button(onClick = onBack, Modifier.align(Alignment.CenterHorizontally)) { Text("Back home") }
            return@Column
        }
        Text("${queue.size} left · ${card.topicTitle}", color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        FlipCard(card.front, card.back, flipped, { flipped = !flipped })
        Spacer(Modifier.height(16.dp))
        if (!flipped) {
            Button(onClick = { flipped = true }, Modifier.fillMaxWidth().height(50.dp)) { Text("Show answer") }
        } else {
            Text("How well did you remember?", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Forgot" to 0, "Hard" to 3, "Good" to 4, "Easy" to 5).forEach { (label, g) ->
                    val next = Srs.review(card, g)
                    OutlinedButton(
                        onClick = {
                            tutor.db.updateCard(card.id, next)
                            reviewed++
                            queue = if (g < 3) queue.drop(1) + card.copy(reps = 0) else queue.drop(1)
                            flipped = false
                        },
                        Modifier.weight(1f), contentPadding = PaddingValues(4.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, fontSize = 14.sp)
                            Text(if (g < 3) "10 min" else "${next.intervalDays}d", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }
}
