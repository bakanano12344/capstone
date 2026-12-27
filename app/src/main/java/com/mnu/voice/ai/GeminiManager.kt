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
 * Gemini API 래퍼.
 *
 * 두 가지 호출 모드:
 *  1) sendMessage(): 통화 중 사기범 역할극 응답 생성 (대화 히스토리 누적)
 *  2) analyzeConversation(): 통화 종료 후 대화 전체를 분석해 사용자 대응을 평가
 *
 * Fallback:
 *  - Gemini 사용량 초과(429/RESOURCE_EXHAUSTED) 감지 시 자동으로 Groq 로 갈아탄다.
 *  - 같은 히스토리/시나리오를 그대로 넘기므로 사용자는 대화를 다시 시작할 필요가 없다.
 *  - Groq 키가 없거나 둘 다 실패하면 정상적인 에러 메시지를 반환한다.
 */
class GeminiManager(context: Context) {

    private val apiKey: String = loadApiKey(context.applicationContext)
    private val groq: GroqManager = GroqManager(context.applicationContext)

    /** Gemini 가 영구적으로 한도 초과인 경우(이번 세션 한정) - 다음 호출부터 곧장 Groq 로 가게 한다. */
    @Volatile private var geminiExhausted: Boolean = false

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    enum class ScenarioType {
        DELIVERY, BANK, FAMILY, LOAN, POLICE,
        CARD, TAX, JOB, SUBSCRIPTION, FRIEND
    }

    /** 대화 한 턴. role 은 "user" 또는 "model". */
    data class Turn(val role: String, val text: String)

    data class Reply(
        val text: String,
        val shouldEnd: Boolean,
        val isError: Boolean = false
    )

    data class Analysis(
        val score: Int,
        val summary: String,
        val goodPoints: String,
        val riskyMoments: String,
        val recommendedResponse: String,
        val isError: Boolean = false,
        val errorMessage: String = ""
    )

    // ============================================================
    //  통화 중 응답 생성
    // ============================================================

    fun sendMessage(
        history: List<Turn>,
        scenario: ScenarioType,
        userForcedEnding: Boolean,
        callback: (Reply) -> Unit
    ) {
        // Gemini 키 자체가 없거나, 이미 사용량 초과 상태면 곧장 Groq 로
        if (apiKey.isBlank() || apiKey == PLACEHOLDER_KEY || geminiExhausted) {
            if (groq.isAvailable()) {
                Log.i(TAG, "Gemini 사용 불가 → Groq 로 fallback")
                groq.sendMessage(history, scenario, userForcedEnding, callback)
                return
            }
            callback(Reply("API 키가 설정되지 않았습니다.", shouldEnd = true, isError = true))
            return
        }

        val systemPrompt = PromptBuilder.buildRoleplayPrompt(scenario, userForcedEnding)

        val json = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", systemPrompt))
                })
            })
            put("contents", JSONArray().apply {
                history.forEach { turn ->
                    put(JSONObject().apply {
                        put("role", turn.role)
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", turn.text))
                        })
                    })
                }
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.9)
            })
            put("safetySettings", buildPermissiveSafetySettings())
        }

        postToGemini(json) { responseBody, httpCode, success ->
            // 사용량 초과면 Groq 로 자동 전환 (이번 세션 동안 영구 차단)
            if (isQuotaExhausted(responseBody, httpCode, success)) {
                geminiExhausted = true
                if (groq.isAvailable()) {
                    Log.w(TAG, "Gemini 사용량 초과 감지 → Groq 로 fallback")
                    groq.sendMessage(history, scenario, userForcedEnding, callback)
                } else {
                    val msg = extractGoogleErrorMessage(responseBody, httpCode)
                    callback(Reply(msg, shouldEnd = true, isError = true))
                }
                return@postToGemini
            }
            // 일시적 서버 오류(5xx/timeout/네트워크 실패)면 Groq 로만 우회 - 통화는 끊지 않음
            if (isTransientServerError(responseBody, httpCode, success) && groq.isAvailable()) {
                Log.w(TAG, "Gemini 일시 오류(HTTP $httpCode) → 이번 턴만 Groq 로 우회")
                groq.sendMessage(history, scenario, userForcedEnding, callback)
                return@postToGemini
            }
            handleRoleplayResponse(responseBody, httpCode, success, userForcedEnding, callback)
        }
    }

    private fun handleRoleplayResponse(
        responseBody: String?,
        httpCode: Int,
        success: Boolean,
        userForcedEnding: Boolean,
        callback: (Reply) -> Unit
    ) {
        if (!success) {
            val msg = extractGoogleErrorMessage(responseBody, httpCode)
            Log.e(TAG, "HTTP $httpCode: $responseBody")
            // 사용자가 끊으려 한 상황이 아니면 통화는 유지 - 다시 말해보게 함
            callback(Reply(msg, shouldEnd = userForcedEnding, isError = true))
            return
        }

        try {
            val jsonObject = JSONObject(responseBody!!)
            if (!jsonObject.has("candidates") ||
                jsonObject.getJSONArray("candidates").length() == 0) {
                val block = jsonObject.optJSONObject("promptFeedback")
                    ?.optString("blockReason", "")
                    ?.takeIf { it.isNotBlank() }
                Log.e(TAG, "응답에 candidates 없음. blockReason=$block")
                callback(Reply(
                    if (block != null) "안전 정책으로 응답이 차단됐어요. 다시 시도해 주세요."
                    else "응답을 받지 못했어요. 다시 시도해 주세요.",
                    shouldEnd = false, isError = true
                ))
                return
            }

            val rawText = jsonObject.getJSONArray("candidates")
                .getJSONObject(0).getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0)
                .getString("text")

            val parsed = JSONObject(rawText.trim())
            val text = parsed.optString("text", "").trim()
            var shouldEnd = parsed.optBoolean("shouldEnd", false)
            if (userForcedEnding) shouldEnd = true

            callback(Reply(
                if (text.isBlank()) "..." else text,
                shouldEnd, isError = false
            ))
        } catch (e: Exception) {
            Log.e(TAG, "파싱 에러: $responseBody", e)
            callback(Reply(
                "응답 형식 오류가 발생했어요. 다시 시도해 주세요.",
                shouldEnd = userForcedEnding, isError = true
            ))
        }
    }

    // ============================================================
    //  통화 종료 후 분석
    // ============================================================

    fun analyzeConversation(
        history: List<Turn>,
        scenario: ScenarioType,
        callback: (Analysis) -> Unit
    ) {
        if (apiKey.isBlank() || apiKey == PLACEHOLDER_KEY || geminiExhausted) {
            if (groq.isAvailable()) {
                Log.i(TAG, "Gemini 사용 불가 → Groq 로 분석 fallback")
                groq.analyzeConversation(history, scenario, callback)
                return
            }
            callback(errorAnalysis("API 키가 설정되지 않았습니다."))
            return
        }

        val userTurns = history.count { it.role == "user" && !it.text.startsWith("(") }
        if (userTurns == 0) {
            callback(errorAnalysis("사용자 응답이 없어 분석할 내용이 부족해요."))
            return
        }

        val systemPrompt = PromptBuilder.buildAnalysisPrompt(scenario)
        val userPrompt = PromptBuilder.buildAnalysisUserPrompt(history)

        val json = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", systemPrompt))
                })
            })
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", userPrompt))
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.4)
            })
            put("safetySettings", buildPermissiveSafetySettings())
        }

        postToGemini(json) { responseBody, httpCode, success ->
            if (isQuotaExhausted(responseBody, httpCode, success)) {
                geminiExhausted = true
                if (groq.isAvailable()) {
                    Log.w(TAG, "Gemini 분석 사용량 초과 → Groq 로 fallback")
                    groq.analyzeConversation(history, scenario, callback)
                } else {
                    callback(errorAnalysis(extractGoogleErrorMessage(responseBody, httpCode)))
                }
                return@postToGemini
            }
            // 일시적 서버 오류면 Groq 로 우회
            if (isTransientServerError(responseBody, httpCode, success) && groq.isAvailable()) {
                Log.w(TAG, "Gemini 분석 일시 오류(HTTP $httpCode) → Groq 로 우회")
                groq.analyzeConversation(history, scenario, callback)
                return@postToGemini
            }
            handleAnalysisResponse(responseBody, httpCode, success, callback)
        }
    }

    private fun handleAnalysisResponse(
        responseBody: String?,
        httpCode: Int,
        success: Boolean,
        callback: (Analysis) -> Unit
    ) {
        if (!success) {
            val msg = extractGoogleErrorMessage(responseBody, httpCode)
            Log.e(TAG, "분석 HTTP $httpCode: $responseBody")
            callback(errorAnalysis(msg))
            return
        }
        try {
            val jsonObject = JSONObject(responseBody!!)
            if (!jsonObject.has("candidates") ||
                jsonObject.getJSONArray("candidates").length() == 0) {
                Log.e(TAG, "분석: candidates 없음. body=$responseBody")
                callback(errorAnalysis("분석 응답을 받지 못했어요."))
                return
            }
            val rawText = jsonObject.getJSONArray("candidates")
                .getJSONObject(0).getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0)
                .getString("text")
            val parsed = JSONObject(rawText.trim())
            callback(Analysis(
                score = parsed.optInt("score", 0).coerceIn(0, 100),
                summary = parsed.optString("summary", "-").trim(),
                goodPoints = parsed.optString("goodPoints", "-").trim(),
                riskyMoments = parsed.optString("riskyMoments", "-").trim(),
                recommendedResponse = parsed.optString("recommendedResponse", "-").trim(),
                isError = false
            ))
        } catch (e: Exception) {
            Log.e(TAG, "분석 파싱 에러: $responseBody", e)
            callback(errorAnalysis("분석 결과를 해석하지 못했어요."))
        }
    }

    // ============================================================
    //  공통 - HTTP / 에러 처리
    // ============================================================

    private fun postToGemini(
        json: JSONObject,
        callback: (body: String?, httpCode: Int, success: Boolean) -> Unit
    ) {
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=$apiKey"

        val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
        val request = Request.Builder().url(url).post(body).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "통신 실패: ${e.message}")
                callback(null, 0, false)
            }
            override fun onResponse(call: Call, response: Response) {
                callback(response.body?.string(), response.code, response.isSuccessful)
            }
        })
    }

    /** Gemini 응답이 "사용량 초과" 류 에러인지 판정 (영구 차단 트리거 - 이번 세션 동안 다시는 Gemini 안 씀) */
    private fun isQuotaExhausted(body: String?, httpCode: Int, success: Boolean): Boolean {
        if (success) return false
        if (httpCode == 429) return true
        val status = try {
            body?.let { JSONObject(it).optJSONObject("error")?.optString("status") }
        } catch (_: Exception) { null }
        return status == "RESOURCE_EXHAUSTED"
    }

    /**
     * 일시적 서버 오류로 Groq 에 한번 넘겨볼 만한 상황인지 판정.
     * - 5xx (서버 오류)
     * - 0 (네트워크 실패 / 타임아웃)
     * - UNAVAILABLE / DEADLINE_EXCEEDED / INTERNAL
     * 이 경우엔 geminiExhausted 플래그를 켜지 않는다 (다음 턴엔 다시 Gemini 시도).
     */
    private fun isTransientServerError(body: String?, httpCode: Int, success: Boolean): Boolean {
        if (success) return false
        if (httpCode == 0) return true
        if (httpCode in 500..599) return true
        val status = try {
            body?.let { JSONObject(it).optJSONObject("error")?.optString("status") }
        } catch (_: Exception) { null }
        return status == "UNAVAILABLE" || status == "DEADLINE_EXCEEDED" || status == "INTERNAL"
    }

    private fun buildPermissiveSafetySettings(): JSONArray = JSONArray().apply {
        val categories = listOf(
            "HARM_CATEGORY_HARASSMENT",
            "HARM_CATEGORY_HATE_SPEECH",
            "HARM_CATEGORY_SEXUALLY_EXPLICIT",
            "HARM_CATEGORY_DANGEROUS_CONTENT"
        )
        categories.forEach {
            put(JSONObject().apply {
                put("category", it)
                put("threshold", "BLOCK_NONE")
            })
        }
    }

    private fun extractGoogleErrorMessage(body: String?, httpCode: Int): String {
        val statusFromBody: String? = try {
            body?.let { JSONObject(it).optJSONObject("error")?.optString("status") }
                ?.takeIf { it.isNotBlank() }
        } catch (_: Exception) { null }

        return when (statusFromBody) {
            "RESOURCE_EXHAUSTED" -> "오늘 사용량을 모두 썼어요. 잠시 후 다시 시도해 주세요."
            "PERMISSION_DENIED", "UNAUTHENTICATED" -> "API 키가 유효하지 않아요. 키 설정을 확인해 주세요."
            "INVALID_ARGUMENT" -> "요청 형식 오류가 발생했어요."
            "FAILED_PRECONDITION" -> "API 사용 조건을 확인해 주세요. (결제·지역 등)"
            "UNAVAILABLE", "DEADLINE_EXCEEDED" -> "서버가 잠시 응답하지 않아요. 다시 시도해 주세요."
            else -> when (httpCode) {
                0 -> "네트워크 연결을 확인해 주세요."
                429 -> "사용량 한도에 도달했어요. 잠시 후 다시 시도해 주세요."
                401, 403 -> "API 키 권한 오류가 발생했어요."
                in 500..599 -> "서버 오류가 발생했어요. 다시 시도해 주세요."
                else -> "오류가 발생했어요. (HTTP $httpCode)"
            }
        }
    }

    companion object {
        private const val TAG = "Gemini"
        private const val ASSET_FILE = "api_keys.properties"
        private const val KEY_NAME = "gemini_api_key"
        private const val PLACEHOLDER_KEY = "YOUR_GEMINI_API_KEY_HERE"

        /** GroqManager 에서도 동일한 에러 Analysis 를 만들 수 있게 노출 */
        internal fun errorAnalysis(msg: String): Analysis = Analysis(
            score = 0, summary = "", goodPoints = "", riskyMoments = "",
            recommendedResponse = "", isError = true, errorMessage = msg
        )

        private fun loadApiKey(appContext: Context): String {
            return try {
                val props = Properties()
                appContext.assets.open(ASSET_FILE).use { props.load(it) }
                props.getProperty(KEY_NAME, "").trim()
            } catch (e: Exception) {
                Log.e(TAG, "API 키 로드 실패: ${e.message}")
                ""
            }
        }
    }
}