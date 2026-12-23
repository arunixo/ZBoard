package app.zboard.voice

import app.zboard.core.di.IoDispatcher
import app.zboard.core.json.JsonValue
import app.zboard.core.json.MiniJson
import app.zboard.core.json.opt
import app.zboard.core.json.optArray
import app.zboard.core.json.optString
import app.zboard.core.privacy.NetworkDecision
import app.zboard.core.privacy.NetworkPurpose
import app.zboard.core.text.ScriptDetector
import app.zboard.core.translate.Languages
import app.zboard.core.translate.TranslationEngine
import app.zboard.core.translate.TranslationResult
import app.zboard.settings.HttpClientProvider
import app.zboard.settings.SettingsRepository
import app.zboard.settings.bearerAuthorization
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * The cloud half of the translation pipeline: an OpenAI-compatible chat endpoint with
 * the user's own key. The privacy decision — Local-Only mode, incognito fields — goes
 * through the same [HttpClientProvider] every other network feature uses, before
 * anything is sent; without a key configured the engine refuses outright.
 */
class ApiTranslationEngine(
    private val http: HttpClientProvider,
    private val settings: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val endpoint: String = DEFAULT_ENDPOINT,
    private val model: String = DEFAULT_MODEL,
) : TranslationEngine {

    override val isLocal: Boolean = false

    override suspend fun translate(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
        fieldIncognito: Boolean,
    ): TranslationResult? =
        withContext(io) {
            val key = settings.current().translationApiKey
            if (key.isNullOrBlank()) return@withContext null
            if (http.decide(NetworkPurpose.TRANSLATION, fieldIncognito) !is NetworkDecision.Allowed) return@withContext null
            val source = sourceLanguage ?: ScriptDetector.detect(text)
            if (source == targetLanguage) return@withContext null

            val request =
                Request.Builder()
                    .url(endpoint)
                    .post(requestJson(text, source, targetLanguage).toRequestBody(JSON_MEDIA))
                    .bearerAuthorization(key)
                    .build()
            http.clientFor(NetworkPurpose.TRANSLATION).newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val translated = extract(response.body?.string().orEmpty()) ?: return@withContext null
                TranslationResult(text, translated, source, targetLanguage, usedLocal = false)
            }
        }

    /** {"model":…, "messages":[system, user]} built with the keyboard's own JSON writer. */
    private fun requestJson(
        text: String,
        source: String,
        targetLanguage: String,
    ): String =
        MiniJson.write(
            JsonValue.Obj(
                mapOf(
                    "model" to JsonValue.Str(model),
                    "messages" to
                        JsonValue.Arr(
                            listOf(
                                JsonValue.Obj(mapOf("role" to JsonValue.Str("system"), "content" to JsonValue.Str(SYSTEM_PROMPT))),
                                JsonValue.Obj(
                                    mapOf(
                                        "role" to JsonValue.Str("user"),
                                        "content" to JsonValue.Str(userPrompt(text, source, targetLanguage)),
                                    ),
                                ),
                            ),
                        ),
                ),
            ),
        )

    private fun userPrompt(
        text: String,
        source: String,
        targetLanguage: String,
    ): String =
        "Translate this ${if (source == Languages.BENGALI) "Bengali" else "English"} text into $targetLanguage. " +
            "Reply with the translation only, nothing else:\n$text"

    /** The reply shape is choices[0].message.content; anything else is refused. */
    private fun extract(json: String): String? =
        runCatching {
            MiniJson
                .parse(json)
                .optArray("choices")
                .firstOrNull()
                ?.opt("message")
                ?.optString("content")
        }.getOrNull()?.trim()?.ifEmpty { null }

    private companion object {
        const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
        const val DEFAULT_MODEL = "gpt-translate"
        const val SYSTEM_PROMPT = "You are a translation engine inside a keyboard. Translate exactly; never explain."
        val JSON_MEDIA = "application/json".toMediaType()
    }
}
