package `in`.kaksha.app.ai

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device text recognition, Latin + Devanagari scripts, bundled models (no download, no network). */
class Ocr {
    private val latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val devanagari = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

    data class Result(val text: String, val script: String, val lines: Int)

    suspend fun read(context: Context, uri: Uri): Result = coroutineScope {
        val image = InputImage.fromFilePath(context, uri)
        val a = async { runCatching { latin.process(image).await() }.getOrNull() }
        val b = async { runCatching { devanagari.process(image).await() }.getOrNull() }
        val la = a.await(); val dv = b.await()
        // The Devanagari model also reads Latin; prefer it when the page has any Devanagari.
        val dvText = dv?.text.orEmpty()
        val hasDevanagari = dvText.any { it in 'ऀ'..'ॿ' }
        val pick: Text? = if (hasDevanagari) dv else la ?: dv
        val text = clean(pick?.text.orEmpty())
        Result(text, if (hasDevanagari) "Devanagari" else "Latin", pick?.textBlocks?.sumOf { it.lines.size } ?: 0)
    }

    private fun clean(s: String): String =
        s.lines().map { it.trim() }.filter { it.isNotEmpty() }
            // join lines that were broken mid-sentence by the page layout
            .fold(StringBuilder()) { sb, line ->
                if (sb.isNotEmpty()) {
                    val last = sb.last()
                    sb.append(if (last in ".?!:।" ) "\n" else " ")
                }
                sb.append(line)
            }.toString()
}

private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }
