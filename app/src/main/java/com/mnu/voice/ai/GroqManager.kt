package com.mnu.voice.ai

import android.content.Context
import android.util.Log
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Properties
import java.util.concurrent.TimeUnit

/**
 * Groq API 래퍼 (Gemini fallback 용).
 *
 * Groq 는 OpenAI 호환 chat completions API 를 제공한다.
 * 우리는 Gemini 와 동일한 인터페이스(Turn, Reply, Analysis)를 노출해서
 * GeminiManager 가 사용량 초과 시 그대로 갈아탈 수 있게 한다.
 *
 * 무료 한도 (2026 기준): 30 RPM, 14,400 RPD - Gemini Free 보다 훨씬 큼.
 * 카드 등록 불필요. https://console.groq.com 에서 키 발급.
 *
 * 모델: llama-3.3-70b-versatile (한국어 지원, 빠른 응답)
 */
class GroqManager(context: Context) {

    private val apiKey: String = loadApiKey(context.applicationContext)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /** API 키가 설정돼 있어 fallback 으로 사용 가능한지 */
    fun isAvailable(): Boolean = apiKey.isNotBlank() && apiKey != PLACEHOLDER_KEY

    // ============================================================
    //  통화 중 응답 생성 (GeminiManager.sendMessage 와 동일 시그니처)
    // ============================================================

    fun sendMessage(
        history: List<GeminiManager.Turn>,
        scenario: GeminiManager.ScenarioType,
        userForcedEnding: Boolean,
        callback: (GeminiManager.Reply) -> Unit
    ) {
        if (!isAvailable()) {
            callback(GeminiManager.Reply(
                "백업 AI도 사용할 수 없어요.", shouldEnd = true, isError = true
            ))
            return
        }

        val systemPrompt = PromptBuilder.buildRoleplayPrompt(scenario, userForcedEnding)
        val messages = buildOpenAIMessages(systemPrompt, history)

        val json = JSONObject().apply {
            put("model", MODEL_NAME)
            put("messages", messages)
            put("temperature", 0.9)
            put("response_format", JSONObject().put("type", "json_object"))
        }

        post(json) { body, code, success ->
            handleRoleplayResponse(body, code, success, userForcedEnding, callback)
        }
    }

    private fun handleRoleplayResponse(
        body: String?,
        httpCode: Int,
        success: Boolean,
        userForcedEnding: Boolean,
        callback: (GeminiManager.Reply) -> Unit
    ) {
        if (!success) {
            Log.e(TAG, "Groq HTTP $httpCode: $body")
            callback(GeminiManager.Reply(
                groqErrorMessage(httpCode),
                shouldEnd = true, isError = true
            ))
            return
        }
        try {
            val rawText = extractOpenAIContent(body!!)
            val parsed = JSONObject(rawText.trim())
            val text = parsed.optString("text", "").trim()
            var shouldEnd = parsed.optBoolean("shouldEnd", false)
            if (userForcedEnding) shouldEnd = true

            callback(GeminiManager.Reply(
                if (text.isBlank()) "..." else text,
                shouldEnd, isError = false
            ))
        } catch (e: Exception) {
            Log.e(TAG, "Groq 파싱 에러: $body", e)
            callback(GeminiManager.Reply(
                "응답 형식 오류가 발생했어요. 다시 시도해 주세요.",
                shouldEnd = userForcedEnding, isError = true
            ))
        }
    }

    // ============================================================
    //  분석 (GeminiManager.analyzeConversation 와 동일 시그니처)
    // ============================================================

    fun analyzeConversation(
        history: List<GeminiManager.Turn>,
        scenario: GeminiManager.ScenarioType,
        callback: (GeminiManager.Analysis) -> Unit
    ) {
        if (!isAvailable()) {
            callback(GeminiManager.errorAnalysis("백업 AI도 사용할 수 없어요."))
            return
        }

        val userTurns = history.count { it.role == "user" && !it.text.startsWith("(") }
        if (userTurns == 0) {
            callback(GeminiManager.errorAnalysis("사용자 응답이 없어 분석할 내용이 부족해요."))
            return
        }

        val systemPrompt = PromptBuilder.buildAnalysisPrompt(scenario)
        val userPrompt = PromptBuilder.buildAnalysisUserPrompt(history)

        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userPrompt)
            })
        }

        val json = JSONObject().apply {
            put("model", MODEL_NAME)
            put("messages", messages)
            put("temperature", 0.4)
            put("response_format", JSONObject().put("type", "json_object"))
        }

        post(json) { body, code, success ->
            handleAnalysisResponse(body, code, success, callback)
        }
    }

    private fun handleAnalysisResponse(
        body: String?,
        httpCode: Int,
        success: Boolean,
        callback: (GeminiManager.Analysis) -> Unit
    ) {
        if (!success) {
            Log.e(TAG, "Groq 분석 HTTP $httpCode: $body")
            callback(GeminiManager.errorAnalysis(groqErrorMessage(httpCode)))
            return
        }
        try {
            val rawText = extractOpenAIContent(body!!)
            val parsed = JSONObject(rawText.trim())
            callback(GeminiManager.Analysis(
                score = parsed.optInt("score", 0).coerceIn(0, 100),
                summary = parsed.optString("summary", "-").trim(),
                goodPoints = parsed.optString("goodPoints", "-").trim(),
                riskyMoments = parsed.optString("riskyMoments", "-").trim(),
                recommendedResponse = parsed.optString("recommendedResponse", "-").trim(),
                isError = false
            ))
        } catch (e: Exception) {
            Log.e(TAG, "Groq 분석 파싱 에러: $body", e)
            callback(GeminiManager.errorAnalysis("분석 결과를 해석하지 못했어요."))
        }
    }

    // ============================================================
    //  공통
    // ============================================================

    private fun buildOpenAIMessages(
        systemPrompt: String,
        history: List<GeminiManager.Turn>
    ): JSONArray = JSONArray().apply {
        put(JSONObject().apply {
            put("role", "system")
            put("content", systemPrompt)
        })
        for (turn in history) {
            // GeminiManager.Turn.role: "user" | "model"
            // OpenAI:               "user" | "assistant"
            val openaiRole = if (turn.role == "model") "assistant" else "user"
            put(JSONObject().apply {
                put("role", openaiRole)
                put("content", turn.text)
            })
        }
    }

    /** OpenAI 호환 응답에서 choices[0].message.content 추출 */
    private fun extractOpenAIContent(body: String): String {
        val obj = JSONObject(body)
        return obj.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
    }

    private fun post(
        json: JSONObject,
        callback: (body: String?, httpCode: Int, success: Boolean) -> Unit
    ) {
        val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
        val request = Request.Builder()
            .url(API_URL)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "Groq 통신 실패: ${e.message}")
                callback(null, 0, false)
            }
            override fun onResponse(call: Call, response: Response) {
                callback(response.body?.string(), response.code, response.isSuccessful)
            }
        })
    }

    private fun groqErrorMessage(httpCode: Int): String = when (httpCode) {
        0 -> "네트워크 연결을 확인해 주세요."
        429 -> "백업 AI도 사용량이 초과됐어요. 잠시 후 다시 시도해 주세요."
        401, 403 -> "백업 AI 키 권한 오류가 발생했어요."
        in 500..599 -> "백업 AI 서버 오류가 발생했어요."
        else -> "백업 AI 오류가 발생했어요. (HTTP $httpCode)"
    }

    companion object {
        private const val TAG = "Groq"
        private const val API_URL = "https://api.groq.com/openai/v1/chat/completions"
        private const val MODEL_NAME = "llama-3.3-70b-versatile"
        private const val ASSET_FILE = "api_keys.properties"
        private const val KEY_NAME = "groq_api_key"
        private const val PLACEHOLDER_KEY = "YOUR_GROQ_API_KEY_HERE"

        private fun loadApiKey(appContext: Context): String {
            return try {
                val props = Properties()
                appContext.assets.open(ASSET_FILE).use { props.load(it) }
                props.getProperty(KEY_NAME, "").trim()
            } catch (e: Exception) {
                Log.e(TAG, "Groq API 키 로드 실패: ${e.message}")
                ""
            }
        }
    }
}