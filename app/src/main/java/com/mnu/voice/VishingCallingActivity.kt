package com.mnu.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.mnu.voice.ai.GeminiManager
import com.mnu.voice.ai.STTManager
import com.mnu.voice.ai.TTSManager

/**
 * 모의 통화 화면 (실제 통화 UI 스타일).
 *
 * 흐름:
 *   1) onCreate: 시나리오 랜덤 선택 → AI 첫 멘트 요청 → TTS 발화 → 사용자 응답 대기
 *   2) 마이크 버튼: STT 시작 → 사용자 발화 → 누적 히스토리와 함께 Gemini 호출
 *      → AI 응답은 화면에 표시하지 않고 TTS 로만 발화 (진짜 통화처럼)
 *   3) 종료 조건:
 *        a) 사용자가 종료 버튼을 누르면 → 마지막 멘트 후 종료
 *        b) Gemini 가 shouldEnd=true 로 판단하면 → 그 멘트가 끝나면 종료
 *   4) 종료 시 누적 히스토리를 결과 화면에 전달 (Gemini 가 분석에 사용)
 */
class VishingCallingActivity : AppCompatActivity() {

    private lateinit var gemini: GeminiManager
    private lateinit var stt: STTManager
    private lateinit var tts: TTSManager

    private lateinit var scenario: GeminiManager.ScenarioType

    private val history: MutableList<GeminiManager.Turn> = mutableListOf()
    private var userTurnCount: Int = 0

    private var busy: Boolean = false
    private var userForcedEnding: Boolean = false

    // 통화 시간 타이머
    private var callSeconds: Int = 0
    private var timerStarted: Boolean = false
    private val timerHandler = Handler(Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            callSeconds++
            updateTimerText()
            timerHandler.postDelayed(this, 1000)
        }
    }

    private lateinit var tvStatus: TextView
    private lateinit var tvCallerName: TextView
    private lateinit var tvCallerNumber: TextView
    private lateinit var tvCallTimer: TextView
    private lateinit var btnMic: FrameLayout
    private lateinit var btnEnd: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.vishing_calling)

        bindViews()

        gemini = GeminiManager(this)
        stt = STTManager(this).also { it.setListener(sttListener) }
        tts = TTSManager(this)

        scenario = GeminiManager.ScenarioType.values().random()

        tvCallerName.text = "알 수 없음"
        tvCallerNumber.text = randomUnknownNumber()

        findViewById<ImageView>(R.id.btn_back_calling).setOnClickListener { confirmExit() }
        btnMic.setOnClickListener { onMicClick() }
        // 실제 통화처럼, 종료 버튼을 누르면 즉시 끊는다 (마지막 멘트 대기 X)
        btnEnd.setOnClickListener { endCallNow() }

        ensureRecordAudioPermission()

        // AI 가 먼저 말 걸기
        busy = true
        setStatus("연결 중...")
        history.add(GeminiManager.Turn("user", "(전화를 받았습니다. 사기범 역할로 먼저 말을 걸어주세요.)"))
        callGemini()
    }

    private fun bindViews() {
        tvStatus = findViewById(R.id.tv_status)
        tvCallerName = findViewById(R.id.tv_caller_name)
        tvCallerNumber = findViewById(R.id.tv_caller_number)
        tvCallTimer = findViewById(R.id.tv_call_timer)
        btnMic = findViewById(R.id.btn_mic)
        btnEnd = findViewById(R.id.btn_end_call)
    }

    // ---------------- 권한 ----------------

    private fun ensureRecordAudioPermission() {
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_AUDIO) {
            val granted = grantResults.isNotEmpty() &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Toast.makeText(
                    this,
                    "음성 입력 권한이 거부되어 훈련을 진행할 수 없습니다.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ---------------- 버튼 ----------------

    private fun onMicClick() {
        if (busy) {
            Toast.makeText(this, "잠시만요, 응답 중입니다.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!stt.hasPermission()) {
            ensureRecordAudioPermission()
            return
        }
        tts.stop()
        setStatus("듣는 중... 말씀해 주세요")
        btnMic.isEnabled = false
        stt.startListening()
    }

    /**
     * 실제 통화처럼 종료 버튼을 누르면 즉시 끊는다.
     * AI 마지막 멘트를 기다리지 않고, 진행 중이던 TTS/STT 를 중단한 뒤
     * 바로 결과 화면으로 넘어간다. (지금까지 쌓인 히스토리로 분석은 그대로 수행)
     */
    private fun endCallNow() {
        tts.stop()
        stt.cancel()
        busy = false
        goToResult()
    }

    private fun confirmExit() {
        AlertDialog.Builder(this)
            .setTitle("통화 종료")
            .setMessage("훈련을 종료하시겠습니까?")
            .setPositiveButton("종료") { _, _ ->
                if (busy) {
                    goToResult()
                } else {
                    requestEnding()
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun requestEnding() {
        userForcedEnding = true
        busy = true
        setStatus("종료 멘트 대기 중...")
        history.add(GeminiManager.Turn("user", "(사용자가 전화를 끊으려 합니다. 마지막 한 마디만 해주세요.)"))
        callGemini()
    }

    /**
     * 결과 화면으로 이동. 누적 히스토리를 함께 전달해서 분석에 사용.
     */
    private fun goToResult() {
        stopTimer()

        // history 를 두 개의 병렬 ArrayList<String> 으로 직렬화해서 전달
        // (Turn 데이터 클래스를 Parcelable 로 만들지 않아도 되도록 가볍게)
        val roles = ArrayList<String>(history.size)
        val texts = ArrayList<String>(history.size)
        for (turn in history) {
            roles.add(turn.role)
            texts.add(turn.text)
        }

        val intent = Intent(this, VishingResultActivity::class.java).apply {
            putExtra(EXTRA_SCENARIO, scenario.name)
            putExtra(EXTRA_STAGE_REACHED, userTurnCount)
            putExtra(EXTRA_CALL_SECONDS, callSeconds)
            putStringArrayListExtra(EXTRA_HISTORY_ROLES, roles)
            putStringArrayListExtra(EXTRA_HISTORY_TEXTS, texts)
        }
        startActivity(intent)
        finish()
    }

    // ---------------- STT 콜백 ----------------

    private val sttListener = object : STTManager.Listener {
        override fun onReadyForSpeech() {
            runOnUiThread { setStatus("듣는 중... 말씀해 주세요") }
        }
        override fun onPartial(text: String) { /* 화면에 안 띄움 */ }
        override fun onEndOfSpeech() {
            runOnUiThread { setStatus("분석 중...") }
        }
        override fun onResult(text: String) {
            runOnUiThread {
                btnMic.isEnabled = true
                if (text.isBlank()) {
                    setStatus("입력이 없습니다. 다시 시도해 주세요.")
                    return@runOnUiThread
                }
                onUserSaid(text)
            }
        }
        override fun onError(code: Int, message: String) {
            runOnUiThread {
                btnMic.isEnabled = true
                setStatus("오류: $message")
            }
        }
    }

    private fun onUserSaid(userText: String) {
        busy = true
        userTurnCount++
        setStatus("응답 생성 중...")
        history.add(GeminiManager.Turn("user", userText))
        callGemini()
    }

    private fun callGemini() {
        gemini.sendMessage(
            history = history,
            scenario = scenario,
            userForcedEnding = userForcedEnding
        ) { reply ->
            runOnUiThread { onAiResponded(reply) }
        }
    }

    private fun onAiResponded(reply: GeminiManager.Reply) {
        // 시스템 오류는 TTS 로 읽지 않는다 (사기범 목소리로 "사용량 한도..." 가 나오면 몰입 깨짐)
        if (reply.isError) {
            Toast.makeText(this, reply.text, Toast.LENGTH_LONG).show()
            busy = false
            if (reply.shouldEnd) {
                // 사용자가 끊으려 한 상황 등 정말 종료해야 할 때만 결과 화면으로
                goToResult()
            } else {
                // 일시 오류 - 통화는 살려둔다. 사용자가 다시 말할 수 있게 안내.
                setStatus("일시 오류가 발생했어요. 마이크를 눌러 다시 말씀해 주세요.")
            }
            return
        }

        setStatus("통화 중")

        if (!timerStarted) {
            startTimer()
        }

        history.add(GeminiManager.Turn("model", reply.text))

        val willEndAfterSpeech = reply.shouldEnd || userForcedEnding

        tts.speak(reply.text) {
            runOnUiThread {
                busy = false
                if (willEndAfterSpeech) {
                    setStatus("통화 종료")
                    goToResult()
                } else {
                    setStatus("마이크를 눌러 말씀해 주세요")
                }
            }
        }
    }

    // ---------------- 타이머 ----------------

    private fun startTimer() {
        timerStarted = true
        timerHandler.postDelayed(timerRunnable, 1000)
    }

    private fun stopTimer() {
        timerHandler.removeCallbacks(timerRunnable)
    }

    private fun updateTimerText() {
        val m = callSeconds / 60
        val s = callSeconds % 60
        tvCallTimer.text = String.format("%02d:%02d", m, s)
    }

    // ---------------- UI 헬퍼 ----------------

    private fun setStatus(text: String) { tvStatus.text = text }

    private fun randomUnknownNumber(): String {
        val prefixes = listOf("010", "070", "02", "031", "+82-10")
        val prefix = prefixes.random()
        return when (prefix) {
            "02" -> "02-${randDigits(3)}-${randDigits(4)}"
            "031" -> "031-${randDigits(3)}-${randDigits(4)}"
            "+82-10" -> "+82-10-${randDigits(4)}-${randDigits(4)}"
            else -> "$prefix-${randDigits(4)}-${randDigits(4)}"
        }
    }

    private fun randDigits(n: Int): String =
        (1..n).map { (0..9).random() }.joinToString("")

    // ---------------- 수명주기 ----------------

    override fun onPause() {
        super.onPause()
        tts.stop()
        stt.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTimer()
        try { stt.destroy() } catch (_: Exception) {}
        try { tts.shutdown() } catch (_: Exception) {}
    }

    companion object {
        private const val REQ_AUDIO = 1001

        const val EXTRA_SCENARIO = "extra_scenario"
        const val EXTRA_STAGE_REACHED = "extra_stage_reached"
        const val EXTRA_CALL_SECONDS = "extra_call_seconds"
        const val EXTRA_HISTORY_ROLES = "extra_history_roles"
        const val EXTRA_HISTORY_TEXTS = "extra_history_texts"
    }
}