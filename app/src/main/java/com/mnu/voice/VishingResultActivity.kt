package com.mnu.voice

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.mnu.voice.ai.GeminiManager

/**
 * 시나리오 훈련 결과 화면.
 *
 * VishingCallingActivity 에서 다음 Extra 를 받아 보여준다:
 *  - EXTRA_SCENARIO      : ScenarioType.name (예: "DELIVERY")
 *  - EXTRA_STAGE_REACHED : 사용자가 응답한 횟수
 *  - EXTRA_CALL_SECONDS  : 통화 시간(초)
 *  - EXTRA_HISTORY_ROLES / EXTRA_HISTORY_TEXTS : 통화 전체 대화 (Gemini 분석용)
 *
 * 화면 열리자마자 Gemini 에 분석 요청을 보내고, 응답이 오면 AI 분석 카드를 채운다.
 * 그 외 정보(시나리오 라벨/팁 등) 는 분석과 무관하게 즉시 표시된다.
 */
class VishingResultActivity : AppCompatActivity() {

    private lateinit var gemini: GeminiManager

    // 분석 카드 영역 뷰들
    private lateinit var layoutLoading: LinearLayout
    private lateinit var layoutDone: LinearLayout
    private lateinit var layoutError: LinearLayout
    private lateinit var tvAnalysisError: TextView
    private lateinit var tvScore: TextView
    private lateinit var tvSummary: TextView
    private lateinit var tvGoodPoints: TextView
    private lateinit var tvRiskyMoments: TextView
    private lateinit var tvRecommendedResponse: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.vishing_result)

        gemini = GeminiManager(this)

        val scenarioName = intent.getStringExtra(VishingCallingActivity.EXTRA_SCENARIO)
        val stageReached = intent.getIntExtra(VishingCallingActivity.EXTRA_STAGE_REACHED, 0)
        val callSeconds = intent.getIntExtra(VishingCallingActivity.EXTRA_CALL_SECONDS, 0)
        val roles = intent.getStringArrayListExtra(VishingCallingActivity.EXTRA_HISTORY_ROLES)
            ?: arrayListOf()
        val texts = intent.getStringArrayListExtra(VishingCallingActivity.EXTRA_HISTORY_TEXTS)
            ?: arrayListOf()

        val scenario = runCatching {
            scenarioName?.let { GeminiManager.ScenarioType.valueOf(it) }
        }.getOrNull()

        // 기본 정보 채우기 (분석과 무관하게 즉시 표시)
        val tvScenarioLabel = findViewById<TextView>(R.id.tv_scenario_label)
        val tvScenarioDesc = findViewById<TextView>(R.id.tv_scenario_desc)
        val tvStageReached = findViewById<TextView>(R.id.tv_stage_reached)
        val tvCallSeconds = findViewById<TextView>(R.id.tv_call_seconds)
        val tvTips = findViewById<TextView>(R.id.tv_tips)

        tvScenarioLabel.text = scenario?.let { labelOf(it) } ?: "알 수 없음"
        tvScenarioDesc.text = scenario?.let { descriptionOf(it) } ?: "-"
        tvStageReached.text = "${stageReached}회"
        tvCallSeconds.text = formatTime(callSeconds)
        tvTips.text = scenario?.let { tipsOf(it) }
            ?: "보이스피싱은 다양한 형태로 접근합니다. 의심스러우면 끊고 직접 확인하세요."

        // 분석 카드 뷰 바인딩
        layoutLoading = findViewById(R.id.layout_analysis_loading)
        layoutDone = findViewById(R.id.layout_analysis_done)
        layoutError = findViewById(R.id.layout_analysis_error)
        tvAnalysisError = findViewById(R.id.tv_analysis_error)
        tvScore = findViewById(R.id.tv_score)
        tvSummary = findViewById(R.id.tv_summary)
        tvGoodPoints = findViewById(R.id.tv_good_points)
        tvRiskyMoments = findViewById(R.id.tv_risky_moments)
        tvRecommendedResponse = findViewById(R.id.tv_recommended_response)

        // 버튼 핸들러
        findViewById<ImageView>(R.id.btn_back_icon).setOnClickListener { goHome() }
        findViewById<Button>(R.id.btn_retry).setOnClickListener {
            val i = Intent(this, VishingCallingActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(i)
            finish()
        }
        findViewById<Button>(R.id.btn_go_home).setOnClickListener { goHome() }

        // AI 분석 시작 (시나리오와 히스토리가 모두 있어야 의미가 있다)
        if (scenario != null && roles.size == texts.size && roles.isNotEmpty()) {
            val history = roles.indices.map { i ->
                GeminiManager.Turn(roles[i], texts[i])
            }
            startAnalysis(history, scenario)
        } else {
            showAnalysisError("분석할 통화 내용이 없어요.")
        }
    }

    private fun startAnalysis(
        history: List<GeminiManager.Turn>,
        scenario: GeminiManager.ScenarioType
    ) {
        showLoading()
        gemini.analyzeConversation(history, scenario) { analysis ->
            runOnUiThread {
                if (analysis.isError) {
                    showAnalysisError(analysis.errorMessage)
                } else {
                    showAnalysisDone(analysis)
                }
            }
        }
    }

    private fun showLoading() {
        layoutLoading.visibility = View.VISIBLE
        layoutDone.visibility = View.GONE
        layoutError.visibility = View.GONE
    }

    private fun showAnalysisDone(a: GeminiManager.Analysis) {
        layoutLoading.visibility = View.GONE
        layoutError.visibility = View.GONE
        layoutDone.visibility = View.VISIBLE

        tvScore.text = a.score.toString()
        tvScore.setTextColor(scoreColor(a.score))
        tvSummary.text = a.summary.ifBlank { "-" }
        tvGoodPoints.text = a.goodPoints.ifBlank { "-" }
        tvRiskyMoments.text = a.riskyMoments.ifBlank { "-" }
        tvRecommendedResponse.text = a.recommendedResponse.ifBlank { "-" }
    }

    private fun showAnalysisError(message: String) {
        layoutLoading.visibility = View.GONE
        layoutDone.visibility = View.GONE
        layoutError.visibility = View.VISIBLE
        tvAnalysisError.text = message
    }

    /** 점수대별 색상 (빨강 → 노랑 → 초록) */
    private fun scoreColor(score: Int): Int = when {
        score >= 80 -> 0xFF2E7D32.toInt() // 진한 녹색
        score >= 60 -> 0xFF1976D2.toInt() // 파랑
        score >= 40 -> 0xFFEF6C00.toInt() // 주황
        else        -> 0xFFC62828.toInt() // 빨강
    }

    override fun onBackPressed() {
        goHome()
    }

    private fun goHome() {
        val i = Intent(this, MainActivity::class.java)
        i.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(i)
        finish()
    }

    private fun formatTime(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return String.format("%02d:%02d", m, s)
    }

    // ---------- 시나리오별 표시 텍스트 ----------

    private fun labelOf(s: GeminiManager.ScenarioType): String = when (s) {
        GeminiManager.ScenarioType.DELIVERY     -> "택배 사칭"
        GeminiManager.ScenarioType.BANK         -> "은행 사칭"
        GeminiManager.ScenarioType.FAMILY       -> "가족 사칭"
        GeminiManager.ScenarioType.LOAN         -> "저금리 대출 사기"
        GeminiManager.ScenarioType.POLICE       -> "수사기관 사칭"
        GeminiManager.ScenarioType.CARD         -> "카드사 사칭"
        GeminiManager.ScenarioType.TAX          -> "국세청 사칭"
        GeminiManager.ScenarioType.JOB          -> "취업 사기"
        GeminiManager.ScenarioType.SUBSCRIPTION -> "자동결제 환불 사기"
        GeminiManager.ScenarioType.FRIEND       -> "지인 사칭"
    }

    private fun descriptionOf(s: GeminiManager.ScenarioType): String = when (s) {
        GeminiManager.ScenarioType.DELIVERY ->
            "택배사를 사칭하며 주소 오류 등을 핑계로 링크 클릭을 유도합니다."
        GeminiManager.ScenarioType.BANK ->
            "은행 직원을 사칭하며 비정상 거래를 핑계로 계좌 정보를 묻습니다."
        GeminiManager.ScenarioType.FAMILY ->
            "자녀 등 가족을 사칭하며 급하게 송금을 요구합니다."
        GeminiManager.ScenarioType.LOAN ->
            "저금리 대출을 미끼로 개인정보와 수수료를 노립니다."
        GeminiManager.ScenarioType.POLICE ->
            "경찰·검찰을 사칭하며 사건 연루를 협박해 돈을 요구합니다."
        GeminiManager.ScenarioType.CARD ->
            "카드사 직원을 사칭하며 결제 문제를 빌미로 정보를 빼냅니다."
        GeminiManager.ScenarioType.TAX ->
            "국세청을 사칭하며 세금 미납을 이유로 즉시 송금을 유도합니다."
        GeminiManager.ScenarioType.JOB ->
            "취업 제안 후 보증금·수수료 명목으로 돈을 요구합니다."
        GeminiManager.ScenarioType.SUBSCRIPTION ->
            "자동결제 오류를 빌미로 환불을 미끼 삼아 계좌 접근을 유도합니다."
        GeminiManager.ScenarioType.FRIEND ->
            "지인을 사칭하며 잠깐 돈을 빌려달라며 급전을 요청합니다."
    }

    private fun tipsOf(s: GeminiManager.ScenarioType): String = when (s) {
        GeminiManager.ScenarioType.DELIVERY -> """
            • 문자·전화로 받은 링크는 절대 누르지 마세요.
            • 택배사 공식 앱·홈페이지에서 직접 운송장 번호로 조회하세요.
            • 발신 번호가 070·국제번호면 특히 의심하세요.
        """.trimIndent()

        GeminiManager.ScenarioType.BANK -> """
            • 은행은 전화로 보안카드·OTP·비밀번호를 절대 요구하지 않습니다.
            • 끊고 본인이 직접 은행 대표번호로 다시 걸어 확인하세요.
            • '안전 계좌로 이체' 요구는 100% 사기입니다.
        """.trimIndent()

        GeminiManager.ScenarioType.FAMILY -> """
            • '폰이 고장났다'며 모르는 번호로 연락 오면 의심하세요.
            • 송금 전에 반드시 본인 목소리·기존 번호로 직접 확인하세요.
            • 가족 이름·관계를 알고 있어도 사기범일 수 있습니다.
        """.trimIndent()

        GeminiManager.ScenarioType.LOAN -> """
            • 정상 금융기관은 선입금·보증금을 절대 요구하지 않습니다.
            • '신용등급 조작' 같은 말은 모두 불법·사기입니다.
            • 금융감독원(1332)에서 등록 업체인지 확인하세요.
        """.trimIndent()

        GeminiManager.ScenarioType.POLICE -> """
            • 수사기관은 전화로 계좌이체·자산 보관을 요구하지 않습니다.
            • '비밀유지'를 강요하면 100% 사기입니다.
            • 끊고 112 또는 해당 기관 대표번호로 직접 확인하세요.
        """.trimIndent()

        GeminiManager.ScenarioType.CARD -> """
            • 카드 결제 문제는 카드 뒷면 고객센터 번호로 본인이 직접 확인하세요.
            • 전화로 카드번호·CVC·비밀번호를 알려주지 마세요.
            • 원격제어 앱 설치 요구는 절대 응하지 마세요.
        """.trimIndent()

        GeminiManager.ScenarioType.TAX -> """
            • 국세청은 전화로 즉시 송금을 요구하지 않습니다.
            • 모든 안내는 홈택스 또는 우편으로 받을 수 있습니다.
            • 국세청 콜센터(126)로 직접 확인하세요.
        """.trimIndent()

        GeminiManager.ScenarioType.JOB -> """
            • 정상 채용은 보증금·교육비를 입금받지 않습니다.
            • 통장·체크카드 양도 요구는 본인이 범죄(전자금융거래법 위반)에 휘말립니다.
            • 회사명·사업자등록번호를 직접 확인하세요.
        """.trimIndent()

        GeminiManager.ScenarioType.SUBSCRIPTION -> """
            • '환불해주겠다'며 원격제어 앱 설치를 요구하면 100% 사기입니다.
            • 결제 내역은 본인이 직접 해당 서비스 앱·홈페이지에서 확인하세요.
            • 환불은 결제했던 수단으로만 돌아옵니다. 계좌이체 환불은 없습니다.
        """.trimIndent()

        GeminiManager.ScenarioType.FRIEND -> """
            • 메신저·문자로 갑자기 돈을 요구하면 반드시 전화로 직접 확인하세요.
            • 평소 쓰던 번호가 아닌 경로의 요청은 무조건 의심하세요.
            • 송금 전 짧은 영상통화 한 번이면 대부분 막을 수 있습니다.
        """.trimIndent()
    }
}
