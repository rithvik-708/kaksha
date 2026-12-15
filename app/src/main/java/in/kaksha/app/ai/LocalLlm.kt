package `in`.kaksha.app.ai

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * On-device small language model via MediaPipe LLM Inference
 * (tested target: Gemma 3 1B int4, `gemma3-1b-it-int4.task`, ~550 MB).
 * The model file is imported once from the phone's storage; it is too big to ship inside the APK.
 */
class LocalLlm(private val context: Context) {
    private val mutex = Mutex()
    private var engine: LlmInference? = null

    val modelFile: File get() = File(context.filesDir, "model.task")
    val isInstalled: Boolean get() = modelFile.exists() && modelFile.length() > 50_000_000
    val isLoaded: Boolean get() = engine != null

    var lastError: String? = null
        private set

    suspend fun import(uri: Uri, onProgress: (Long) -> Unit): Boolean = withContext(Dispatchers.IO) {
        close()
        runCatching {
            val tmp = File(context.filesDir, "model.task.part")
            context.contentResolver.openInputStream(uri)!!.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(1 shl 20)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        onProgress(total)
                    }
                }
            }
            tmp.renameTo(modelFile)
        }.onFailure { lastError = it.message }.getOrDefault(false)
    }

    suspend fun ensureLoaded(): Boolean = mutex.withLock {
        if (engine != null) return true
        if (!isInstalled) return false
        withContext(Dispatchers.IO) {
            runCatching {
                val opts = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setMaxTokens(2048)
                    .build()
                engine = LlmInference.createFromOptions(context, opts)
                lastError = null
            }.onFailure { lastError = it.message }
        }
        engine != null
    }

    /** One user turn in Gemma's chat format. */
    suspend fun generate(prompt: String): String = mutex.withLock {
        val e = engine ?: error("On-device model not loaded")
        withContext(Dispatchers.Default) {
            e.generateResponse("<start_of_turn>user\n$prompt<end_of_turn>\n<start_of_turn>model\n")
        }
    }

    fun close() {
        runCatching { engine?.close() }
        engine = null
    }

    fun delete() {
        close()
        modelFile.delete()
    }
}
