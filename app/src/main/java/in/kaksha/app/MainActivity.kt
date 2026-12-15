package `in`.kaksha.app

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import `in`.kaksha.app.ai.Tutor
import `in`.kaksha.app.data.Lang
import `in`.kaksha.app.ui.KakshaApp
import java.util.Locale

class MainActivity : ComponentActivity() {
    lateinit var tutor: Tutor
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tutor = Tutor(applicationContext)
        tts = TextToSpeech(this) { ttsReady = it == TextToSpeech.SUCCESS }
        setContent { KakshaApp(tutor, ::speak, ::stopSpeaking) }
    }

    fun speak(text: String, lang: Lang) {
        val t = tts ?: return
        if (!ttsReady) { toast("Voice is still starting, try again in a second"); return }
        val locale = Locale.forLanguageTag("${lang.code}-IN")
        val r = t.setLanguage(locale)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            toast("${lang.englishName} voice not installed: Settings › Text-to-speech › Install voice data")
            t.setLanguage(Locale("en", "IN"))
        }
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kaksha")
    }

    fun stopSpeaking() { tts?.stop() }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        tts?.shutdown()
        tutor.llm.close()
        super.onDestroy()
    }
}
