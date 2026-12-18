package app.zenithboard.voice

import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.opt
import app.zenithboard.core.json.optArray
import app.zenithboard.core.json.optString
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.core.writing.AiWritingAction
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.bearerAuthorization
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * The AI writing tools: an OpenAI-compatible chat call with the user's own key,
 * sending only the text they selected and nothing else. Every request passes the
 * same privacy gate as translation — Local-Only mode and incognito fields refuse
 * before anything leaves the device — and the engine never stores the text or the
 * reply.
 */
class ApiWritingEngine(
    private val http: HttpClientProvider,
    private val settings: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val endpoint: String = DEFAULT_ENDPOINT,
    private val model: String = DEFAULT_MODEL,
) {
    /** What came back, or why nothing could be sent. */
    sealed interface Outcome {
        data class Done(val text: String) : Outcome

        /** No key configured; the caller points at settings. */
        data object NoKey : Outcome

        /** Local-Only mode or an incognito field refused the call. */
        data object Blocked : Outcome

        /** The service answered with an error or an unparseable body. */
        data object Failed : Outcome
    }

    suspend fun rewrite(
        text: String,
        action: AiWritingAction,
        fieldIncognito: Boolean,
    ): Outcome =
        withContext(io) {
            val key = settings.current().translationApiKey
            if (key.isNullOrBlank()) return@withContext Outcome.NoKey
            if (http.decide(NetworkPurpose.AI_WRITING, fieldIncognito) !is NetworkDecision.Allowed) {
                return@withContext Outcome.Blocked
            }

            val request =
                Request.Builder()
                    .url(endpoint)
                    .post(requestJson(text, action).toRequestBody(JSON_MEDIA))
                    .bearerAuthorization(key)
                    .build()
            http.clientFor(NetworkPurpose.AI_WRITING).newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Outcome.Failed
                val rewritten = extract(response.body?.string().orEmpty()) ?: return@withContext Outcome.Failed
                Outcome.Done(rewritten)
            }
        }

    /** {"model":…,"messages":[system,user]} built with the keyboard's own JSON writer. */
    private fun requestJson(
        text: String,
        action: AiWritingAction,
    ): String =
        MiniJson.write(
            JsonValue.Obj(
                mapOf(
                    "model" to JsonValue.Str(model),
                    "messages" to
                        JsonValue.Arr(
                            listOf(
                                JsonValue.Obj(mapOf("role" to JsonValue.Str("system"), "content" to JsonValue.Str(systemPrompt(action)))),
                                JsonValue.Obj(mapOf("role" to JsonValue.Str("user"), "content" to JsonValue.Str(text))),
                            ),
                        ),
                ),
            ),
        )

    private fun systemPrompt(action: AiWritingAction): String =
        when (action) {
            AiWritingAction.REWRITE ->
                "You are a writing tool inside a keyboard. Rewrite the user's text so it reads clearly and naturally, " +
                    "keeping its meaning and its language. Reply with the rewritten text only, nothing else."
            AiWritingAction.FORMAL ->
                "You are a writing tool inside a keyboard. Rewrite the user's text in a formal tone, " +
                    "keeping its meaning and its language. Reply with the rewritten text only, nothing else."
            AiWritingAction.CASUAL ->
                "You are a writing tool inside a keyboard. Rewrite the user's text in a casual, friendly tone, " +
                    "keeping its meaning and its language. Reply with the rewritten text only, nothing else."
            AiWritingAction.FIX ->
                "You are a writing tool inside a keyboard. Fix the grammar and spelling of the user's text " +
                    "without changing its wording, meaning or language. Reply with the corrected text only, nothing else."
        }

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
        const val DEFAULT_MODEL = "gpt-4o-mini"
        val JSON_MEDIA = "application/json".toMediaType()
    }
}
