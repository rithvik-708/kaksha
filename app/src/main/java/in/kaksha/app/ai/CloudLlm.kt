package `in`.kaksha.app.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Cloud path for hard work. Only text goes out: the question (or the recognised page text when the
 * router escalates a quiz). Never photos, never the student's history or scores.
 */
class CloudLlm(private val prefs: Prefs) {
    private var client: AnthropicClient? = null
    private var clientKey: String? = null

    val isConfigured: Boolean get() = prefs.cloudEnabled && prefs.apiKey.isNotBlank()

    private fun client(): AnthropicClient {
        val key = prefs.apiKey
        if (client == null || clientKey != key) {
            client = AnthropicOkHttpClient.builder().apiKey(key).build()
            clientKey = key
        }
        return client!!
    }

    suspend fun complete(system: String, user: String, maxTokens: Long = 16000): String = withContext(Dispatchers.IO) {
        val model = prefs.cloudModel
        val b = MessageCreateParams.builder()
            .model(model)
            .maxTokens(maxTokens)
            .system(system)
            .addUserMessage(user)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
        // Server-side refusal fallback where the model supports it.
        if (model.startsWith("claude-opus-5") || model.startsWith("claude-fable") || model == "claude-sonnet-5-5") {
            b.fallbacksDefault().addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
        }
        val msg = client().beta().messages().create(b.build())
        if (msg.stopReason().orElse(null) == BetaStopReason.REFUSAL) {
            error("The cloud model declined this question.")
        }
        msg.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("").trim()
    }
}
