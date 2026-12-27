package com.mnu.voice

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.mnu.voice.data.AppDatabase
import com.mnu.voice.data.entity.Analysis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 통화 녹음 파일을 골라 파이썬 서버(/detect)로 업로드하고,
 * 서버가 CLOVA STT + KLUE RoBERTa 하이브리드로 분석한 결과를 화면에 표시한다.
 *
 * 서버 주소는 로컬 assets/server_url.txt에 설정한다.
 */
class VishingDetectionActivity : AppCompatActivity() {

    private val serverUrl by lazy {
        runCatching { assets.open("server_url.txt").bufferedReader().use { it.readText().trim() } }
            .getOrDefault("")
    }

    private lateinit var tvAnalysisResult: TextView
    private lateinit var etPhoneNumber: android.widget.EditText

    // 업로드/분석은 시간이 걸리므로 타임아웃을 넉넉히
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val getAudioFile = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val audioUri: Uri? = result.data?.data
            audioUri?.let { processAudioFile(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.vishing_detection)

        val btnBack = findViewById<ImageView>(R.id.btn_back)
        val btnSelectAudio = findViewById<Button>(R.id.btnSelectAudio)
        tvAnalysisResult = findViewById(R.id.tv_analysis_result)
        etPhoneNumber = findViewById(R.id.et_phone_number)

        btnBack.setOnClickListener { finish() }

        btnSelectAudio.setOnClickListener {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            getAudioFile.launch(intent)
        }
    }

    private fun processAudioFile(uri: Uri) {
        tvAnalysisResult.text = "파일을 불러왔습니다.\n서버로 전송 중...\n(STT + 분석에 시간이 걸릴 수 있어요)"

        if (serverUrl.isBlank()) {
            tvAnalysisResult.text = "서버 주소를 assets/server_url.txt에 설정해 주세요."
            return
        }
        val baseUrl = serverUrl.trim().removeSuffix("/")

        lifecycleScope.launch {
            try {
                // 1) 파일 바이트 읽기
                val bytes = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: run {
                    tvAnalysisResult.text = "파일을 읽지 못했습니다."
                    return@launch
                }

                // 2) multipart 로 /detect 에 업로드
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "file",
                        "call.m4a",
                        bytes.toRequestBody("audio/*".toMediaTypeOrNull())
                    )
                    .build()

                val request = Request.Builder()
                    .url("$baseUrl/detect")
                    .addHeader("ngrok-skip-browser-warning", "true")  // ngrok 경고 페이지 회피
                    .post(body)
                    .build()

                val json = withContext(Dispatchers.IO) {
                    client.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw RuntimeException("서버 오류 ${resp.code}")
                        }
                        resp.body?.string() ?: throw RuntimeException("빈 응답")
                    }
                }

                // 3) 결과 파싱 후 표시
                showResult(json)

            } catch (e: Exception) {
                tvAnalysisResult.text = "분석 실패: ${e.message}\n" +
                        "- 서버가 켜져 있는지\n" +
                        "- 폰과 PC가 같은 와이파이인지\n" +
                        "- 주소(IP)가 맞는지 확인하세요."
            }
        }
    }

    private fun showResult(json: String) {
        val obj = JSONObject(json)
        val riskLevel = obj.optString("risk_level", "안전")
        val finalProb = obj.optDouble("final_prob", 0.0)
        val modelProb = obj.optDouble("model_prob", 0.0)
        val keywordBonus = obj.optDouble("keyword_bonus", 0.0)
        val text = obj.optString("text", "")

        val keywords = obj.optJSONArray("matched_keywords")
        val kwList = StringBuilder()
        if (keywords != null) {
            for (i in 0 until keywords.length()) {
                if (i > 0) kwList.append(", ")
                kwList.append(keywords.getString(i))
            }
        }

        // 위험 단계별 아이콘 / 안내 문구 (색은 이모지로 구분, 텍스트는 기본색)
        val (icon, advice) = when (riskLevel) {
            "위험" -> "🔴 위험" to "보이스피싱이 강하게 의심됩니다. 즉시 통화를 끊으세요."
            "경고" -> "🟠 경고" to "보이스피싱 가능성이 높습니다. 주의하세요."
            "주의" -> "🟡 주의" to "의심스러운 요소가 있습니다. 신중하게 판단하세요."
            else   -> "🟢 정상" to "특별한 위험 신호는 발견되지 않았습니다."
        }

        val percent = (finalProb * 100).toInt()
        tvAnalysisResult.text = buildString {
            append("$icon  (위험도 $percent%)\n")
            append("$advice\n\n")
            append("모델 ${(modelProb * 100).toInt()}% + 키워드 ${(keywordBonus * 100).toInt()}%\n\n")
            if (kwList.isNotEmpty()) append("걸린 키워드: $kwList\n\n")
            append("── 인식된 내용 ──\n$text")
        }

        // 분석 이력 DB 저장 (번호는 선택 — 비어있으면 "번호 없음")
        saveHistory(riskLevel, percent)
    }

    /**
     * 이번 분석 1건을 Analysis 테이블에 저장한다.
     * - 번호칸이 비어있으면 "번호 없음" 더미 번호로 묶는다.
     * - PhoneNumberDao.ensureExists 가 phone_id 생성/재사용을 처리한다.
     * - result 에는 "위험 87%" 처럼 단계+퍼센트를 함께 넣어 이력 화면에서 그대로 보여준다.
     */
    private fun saveHistory(riskLevel: String, percent: Int) {
        val rawNumber = etPhoneNumber.text?.toString()?.trim().orEmpty()
        val number = if (rawNumber.isEmpty()) "번호 없음" else rawNumber
        val isScam = riskLevel == "위험" || riskLevel == "경고"
        val resultStr = "$riskLevel $percent%"
        val userUuid = VoiceApp.get().userUuid
        val now = System.currentTimeMillis()

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val db = AppDatabase.get(applicationContext)
                val phoneId = db.phoneNumberDao().ensureExists(number, isScam, now)
                db.analysisDao().insert(
                    Analysis(
                        userUuid = userUuid,
                        phoneId = phoneId,
                        inputType = "CALL",
                        result = resultStr,
                        analyzedAt = now
                    )
                )
            } catch (_: Exception) {
            }
        }
    }
}