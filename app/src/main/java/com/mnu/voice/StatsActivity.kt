package com.mnu.voice

import android.os.Bundle
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.lifecycle.lifecycleScope
import com.mnu.voice.data.AppDatabase
import com.mnu.voice.data.entity.QuizHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

/**
 * 학습 이력 화면.
 *
 * 표시:
 *  - 상단 요약 3개: 총 풀이 수 / 정답 수 / 정답률(%)
 *  - 최근 풀이 최대 30건: 문제 텍스트 + O/X + 풀이 시각
 *
 * Quiz_History 는 점점 늘어날 수 있어 화면에서는 최근 30개만 자른다.
 * (전체 보기/페이징은 추후 확장 가능.)
 */
class StatsActivity : AppCompatActivity() {

    private lateinit var tvTotal: TextView
    private lateinit var tvCorrect: TextView
    private lateinit var tvAccuracy: TextView
    private lateinit var llHistory: LinearLayout
    private lateinit var tvEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.stats)

        tvTotal = findViewById(R.id.tv_total_count)
        tvCorrect = findViewById(R.id.tv_correct_count_stats)
        tvAccuracy = findViewById(R.id.tv_accuracy)
        llHistory = findViewById(R.id.ll_history)
        tvEmpty = findViewById(R.id.tv_empty)

        findViewById<ImageView>(R.id.btn_back_stats).setOnClickListener { finish() }

        loadStats()
    }

    /**
     * 화면 진입할 때마다 새로 로드 (퀴즈 풀고 돌아왔을 때 갱신).
     */
    override fun onResume() {
        super.onResume()
        loadStats()
    }

    private fun loadStats() {
        val userUuid = VoiceApp.get().userUuid
        val db = AppDatabase.get(applicationContext)

        lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                val total = db.quizHistoryDao().totalCount(userUuid)
                val correct = db.quizHistoryDao().correctCount(userUuid)
                // 최근 30개. observeByUser 는 Flow지만 단발성 조회로 first() 대용 — DAO에
                // 별도의 suspend 쿼리가 없으므로 직접 SimpleSQLiteQuery 대신
                // 간단히 모든 항목을 한 번만 받기 위해 raw fetch 가 필요.
                // 여기서는 추가 코드 없이 모든 히스토리를 화면에서 잘라 쓰는 방식으로 처리한다.
                // (앱 초기 단계라 Quiz_History 가 폭증할 일 없음.)
                val recent = fetchRecent(db, userUuid, limit = 30)
                Triple(total, correct, recent)
            }

            val (total, correct, recent) = data
            renderSummary(total, correct)
            renderHistory(recent, db)
        }
    }

    /**
     * QuizHistoryDao 에는 단발성 list 쿼리가 없어서 SupportSQLiteDatabase 에 raw select 를
     * 직접 실행한다. DAO 시그니처를 안 건드리는 것이 목적.
     */
    private fun fetchRecent(
        db: AppDatabase,
        userUuid: String,
        limit: Int
    ): List<QuizHistory> {
        val sql = """
            SELECT history_id, user_uuid, quiz_id, option_id, is_correct, answered_at
            FROM Quiz_History
            WHERE user_uuid = ?
            ORDER BY answered_at DESC
            LIMIT ?
        """.trimIndent()
        val query = androidx.sqlite.db.SimpleSQLiteQuery(
            sql, arrayOf<Any>(userUuid, limit)
        )
        val cursor = db.openHelper.readableDatabase.query(query)
        val out = mutableListOf<QuizHistory>()
        try {
            while (cursor.moveToNext()) {
                out.add(
                    QuizHistory(
                        historyId = cursor.getLong(0),
                        userUuid = cursor.getString(1),
                        quizId = cursor.getLong(2),
                        optionId = cursor.getLong(3),
                        isCorrect = cursor.getInt(4) != 0,
                        answeredAt = cursor.getLong(5)
                    )
                )
            }
        } finally {
            cursor.close()
        }
        return out
    }

    private fun renderSummary(total: Int, correct: Int) {
        tvTotal.text = total.toString()
        tvCorrect.text = correct.toString()
        val acc = if (total <= 0) 0 else (correct * 100) / total
        tvAccuracy.text = "${acc}%"
    }

    private suspend fun renderHistory(
        recent: List<QuizHistory>,
        db: AppDatabase
    ) {
        llHistory.removeAllViews()
        if (recent.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            return
        }
        tvEmpty.visibility = View.GONE

        // 각 히스토리에 대해 문제 텍스트를 보여주려면 Quiz 를 조회해야 함.
        // 간단히 IO 스레드에서 한 번에 모은다.
        val questionMap = withContext(Dispatchers.IO) {
            val ids = recent.map { it.quizId }.distinct()
            val map = HashMap<Long, String>(ids.size)
            for (id in ids) {
                val q = db.quizDao().getQuizWithOptions(id)?.quiz
                if (q != null) map[id] = q.question
            }
            map
        }

        for (h in recent) {
            val question = questionMap[h.quizId] ?: "문제 ID ${h.quizId}"
            addHistoryRow(question, h.isCorrect, h.answeredAt)
        }
    }

    private fun addHistoryRow(question: String, isCorrect: Boolean, answeredAt: Long) {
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
        }

        val tag = TextView(this).apply {
            text = if (isCorrect) "O" else "X"
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            val bg = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(if (isCorrect) 0xFF1B7A2E.toInt() else 0xFFB7333A.toInt())
            }
            background = bg
            val lp = LinearLayout.LayoutParams(dp(28), dp(28))
            lp.gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = lp
        }
        inner.addView(tag)

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val lp = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            lp.marginStart = dp(12)
            layoutParams = lp
        }
        val tvQ = TextView(this).apply {
            text = question
            setTextColor(0xFF222222.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val tvAt = TextView(this).apply {
            text = formatTime(answeredAt)
            setTextColor(0xFF888888.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(4)
            layoutParams = lp
        }
        texts.addView(tvQ)
        texts.addView(tvAt)
        inner.addView(texts)

        card.addView(inner)
        llHistory.addView(card)
    }

    private fun formatTime(ts: Long): String {
        // 예: 2026.05.16 (토) 14:23
        val fmt = DateFormat.getMediumDateFormat(this)
        val timeFmt = DateFormat.getTimeFormat(this)
        return "${fmt.format(Date(ts))} ${timeFmt.format(Date(ts))}"
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
}
