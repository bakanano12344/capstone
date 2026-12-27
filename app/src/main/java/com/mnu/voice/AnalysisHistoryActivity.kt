package com.mnu.voice

import android.os.Bundle
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.lifecycle.lifecycleScope
import com.mnu.voice.data.AppDatabase
import com.mnu.voice.data.entity.Analysis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

/**
 * 통화 분석 이력 화면.
 *
 * 표시:
 *  - 상단 요약 3개: 총 분석 수 / 위험·경고 수 / 정상 수
 *  - 최근 분석 최대 30건: 전화번호 + 판정(위험도) + 분석 시각
 *
 * 데이터 출처: Analysis 테이블 (VishingDetectionActivity 에서 분석 성공 시 insert).
 * result 문자열은 "위험 87%" 형태로 저장되어 있어 그대로 보여준다.
 */
class AnalysisHistoryActivity : AppCompatActivity() {

    private lateinit var tvTotal: TextView
    private lateinit var tvScam: TextView
    private lateinit var tvSafe: TextView
    private lateinit var llHistory: LinearLayout
    private lateinit var tvEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.analysis_history)

        tvTotal = findViewById(R.id.tv_total_count)
        tvScam = findViewById(R.id.tv_scam_count)
        tvSafe = findViewById(R.id.tv_safe_count)
        llHistory = findViewById(R.id.ll_history)
        tvEmpty = findViewById(R.id.tv_empty)

        findViewById<ImageView>(R.id.btn_back_history).setOnClickListener { finish() }

        loadHistory()
    }

    /** 화면 진입할 때마다 새로 로드 (분석하고 돌아왔을 때 갱신). */
    override fun onResume() {
        super.onResume()
        loadHistory()
    }

    private fun loadHistory() {
        val userUuid = VoiceApp.get().userUuid
        val db = AppDatabase.get(applicationContext)

        lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                val total = db.analysisDao().countByUser(userUuid)
                // 위험/경고 = 피싱 의심으로 묶어 카운트
                val danger = db.analysisDao().countByUserAndResult(userUuid, "위험") +
                        db.analysisDao().countByUserAndResult(userUuid, "경고")
                val safe = total - danger
                val recent = db.analysisDao().recentByUser(userUuid, 30)

                // 각 분석의 phone_id → 전화번호 매핑 (한 번에)
                val phoneMap = HashMap<Long, String>()
                for (id in recent.map { it.phoneId }.distinct()) {
                    val p = db.phoneNumberDao().findById(id)
                    if (p != null) phoneMap[id] = p.phoneNumber
                }

                HistoryData(total, danger, safe, recent, phoneMap)
            }

            renderSummary(data.total, data.danger, data.safe)
            renderHistory(data.recent, data.phoneMap)
        }
    }

    private data class HistoryData(
        val total: Int,
        val danger: Int,
        val safe: Int,
        val recent: List<Analysis>,
        val phoneMap: Map<Long, String>
    )

    private fun renderSummary(total: Int, danger: Int, safe: Int) {
        tvTotal.text = total.toString()
        tvScam.text = danger.toString()
        tvSafe.text = (if (safe < 0) 0 else safe).toString()
    }

    private fun renderHistory(recent: List<Analysis>, phoneMap: Map<Long, String>) {
        llHistory.removeAllViews()
        if (recent.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            return
        }
        tvEmpty.visibility = View.GONE

        for (a in recent) {
            val rawNumber = phoneMap[a.phoneId] ?: "번호 없음"
            val number = if (rawNumber == "번호 없음") "번호 미상" else rawNumber
            addHistoryRow(number, a.result, a.analyzedAt)
        }
    }

    /** 한 줄 = 분석 1건. 좌측에 위험도 색 점, 우측에 번호/판정/시각. */
    private fun addHistoryRow(number: String, result: String, analyzedAt: Long) {
        val color = dotColorFor(result)

        val card = CardView(this).apply {
            radius = dp(10).toFloat()
            cardElevation = dp(1).toFloat()
            setCardBackgroundColor(0xFFFFFFFF.toInt())
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(8)
            layoutParams = lp
        }

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            gravity = Gravity.CENTER_VERTICAL
        }

        // 위험도 색 점
        val dot = View(this).apply {
            val bg = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(color)
            }
            background = bg
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14))
        }
        inner.addView(dot)

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val lp = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            lp.marginStart = dp(12)
            layoutParams = lp
        }
        val tvNumber = TextView(this).apply {
            text = number
            setTextColor(0xFF222222.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val tvAt = TextView(this).apply {
            text = formatTime(analyzedAt)
            setTextColor(0xFF888888.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(4)
            layoutParams = lp
        }
        texts.addView(tvNumber)
        texts.addView(tvAt)
        inner.addView(texts)

        // 우측 판정 배지 (예: "위험 87%")
        val badge = TextView(this).apply {
            text = result
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }
        inner.addView(badge)

        card.addView(inner)
        llHistory.addView(card)
    }

    /** result 문자열("위험 87%" 등)에서 단계 키워드로 색을 고른다. */
    private fun dotColorFor(result: String): Int = when {
        result.contains("위험") -> 0xFFC62828.toInt() // 빨강
        result.contains("경고") -> 0xFFEF6C00.toInt() // 주황
        result.contains("주의") -> 0xFFF9A825.toInt() // 노랑
        else -> 0xFF1B7A2E.toInt()                    // 초록(정상)
    }

    private fun formatTime(ts: Long): String {
        val fmt = DateFormat.getMediumDateFormat(this)
        val timeFmt = DateFormat.getTimeFormat(this)
        return "${fmt.format(Date(ts))} ${timeFmt.format(Date(ts))}"
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
}
