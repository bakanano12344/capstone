package com.mnu.voice

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.mnu.voice.data.entity.QuizOption
import com.mnu.voice.data.relation.QuizWithOptions
import com.mnu.voice.quiz.QuizRepository
import kotlinx.coroutines.launch

/**
 * 퀴즈 풀이 화면.
 *
 * 데이터: Room DB (Quiz + Quiz_Option) 에서 무작위 10문제 로드.
 * 풀이 결과는 Quiz_History 에 저장 (정답/오답 모두 기록).
 *
 * UI 로직(카드 색 변경, 해설 표시, AlertDialog) 은 기존 JSON 버전과 동일.
 */
class QuizPlayActivity : AppCompatActivity() {

    /** 화면에 표시 중인 문제 묶음 (Quiz + 보기 4개). */
    private lateinit var quizzes: List<QuizWithOptions>

    /** 각 문제별로 옵션이 화면에 그려진 순서대로 정렬한 캐시.
     *  (DAO 가 option_order ASC로 주지만, 한 번 더 보장.) */
    private val sortedOptionsCache = mutableListOf<List<QuizOption>>()

    private var index = 0
    private var correctCount = 0
    private var selectedIdx = -1
    private var isAnswered = false

    private lateinit var repo: QuizRepository
    private lateinit var userUuid: String

    private lateinit var tvProgress: TextView
    private lateinit var tvCorrect: TextView
    private lateinit var tvQuestion: TextView
    private lateinit var rgOptions: RadioGroup
    private lateinit var btnCheck: Button
    private lateinit var btnExit: TextView
    private lateinit var cardExplanation: CardView
    private lateinit var tvResultLabel: TextView
    private lateinit var tvExplanation: TextView

    private val optionCards = arrayOfNulls<CardView>(4)
    private val optionRadios = arrayOfNulls<RadioButton>(4)
    private val optionTexts = arrayOfNulls<TextView>(4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.quiz_play)

        bindViews()
        wireOptionClicks()
        btnCheck.setOnClickListener { onCheckOrNext() }
        btnExit.setOnClickListener { confirmExit() }

        repo = QuizRepository.from(this)
        userUuid = VoiceApp.get().userUuid

        // DB에서 비동기 로드
        lifecycleScope.launch {
            val loaded = repo.loadRandom(10)
            if (loaded.isEmpty()) {
                // 시드가 아직 안 들어왔거나 DB 상태 이상 → 안전하게 종료
                finish()
                return@launch
            }
            quizzes = loaded
            sortedOptionsCache.clear()
            for (q in quizzes) {
                // option_order 보장 + 4개 고정
                sortedOptionsCache.add(q.options.sortedBy { it.optionOrder })
            }
            render()
        }
    }

    private fun bindViews() {
        tvProgress = findViewById(R.id.tv_progress)
        tvCorrect = findViewById(R.id.tv_correct_count)
        tvQuestion = findViewById(R.id.tv_question)
        rgOptions = findViewById(R.id.rg_options)
        btnCheck = findViewById(R.id.btn_check)
        btnExit = findViewById(R.id.btn_exit)
        cardExplanation = findViewById(R.id.card_explanation)
        tvResultLabel = findViewById(R.id.tv_result_label)
        tvExplanation = findViewById(R.id.tv_explanation)

        optionCards[0] = findViewById(R.id.card_option_1)
        optionCards[1] = findViewById(R.id.card_option_2)
        optionCards[2] = findViewById(R.id.card_option_3)
        optionCards[3] = findViewById(R.id.card_option_4)

        optionRadios[0] = findViewById(R.id.rb_option_1)
        optionRadios[1] = findViewById(R.id.rb_option_2)
        optionRadios[2] = findViewById(R.id.rb_option_3)
        optionRadios[3] = findViewById(R.id.rb_option_4)

        optionTexts[0] = findViewById(R.id.tv_option_1)
        optionTexts[1] = findViewById(R.id.tv_option_2)
        optionTexts[2] = findViewById(R.id.tv_option_3)
        optionTexts[3] = findViewById(R.id.tv_option_4)
    }

    private fun wireOptionClicks() {
        for (i in 0..3) {
            optionCards[i]?.setOnClickListener {
                if (isAnswered) return@setOnClickListener
                selectOption(i)
            }
        }
    }

    private fun selectOption(i: Int) {
        selectedIdx = i
        for (k in 0..3) optionRadios[k]?.isChecked = (k == i)
        btnCheck.isEnabled = true
        btnCheck.backgroundTintList =
            ContextCompat.getColorStateList(this, android.R.color.black)
    }

    private fun render() {
        val q = quizzes[index].quiz
        val opts = sortedOptionsCache[index]

        tvProgress.text = "문제 ${index + 1} / ${quizzes.size}"
        tvCorrect.text = "정답: ${correctCount}개"
        tvQuestion.text = q.question

        // 보기 채우기 (옵션 부족 시 빈 칸 처리)
        for (i in 0..3) {
            val txt = opts.getOrNull(i)?.content ?: ""
            optionTexts[i]?.text = txt
            optionRadios[i]?.isChecked = false
            optionCards[i]?.visibility = if (txt.isEmpty()) View.GONE else View.VISIBLE
            resetCardStyle(i)
        }

        isAnswered = false
        selectedIdx = -1
        btnCheck.text = "정답 확인"
        btnCheck.isEnabled = false
        btnCheck.backgroundTintList =
            ContextCompat.getColorStateList(this, android.R.color.darker_gray)
        cardExplanation.visibility = View.GONE
    }

    private fun resetCardStyle(i: Int) {
        optionCards[i]?.setCardBackgroundColor(0xFFFFFFFF.toInt())
    }

    private fun onCheckOrNext() {
        if (!isAnswered) {
            if (selectedIdx < 0) return
            revealAnswer()
        } else {
            index++
            if (index >= quizzes.size) {
                showFinish()
            } else {
                render()
            }
        }
    }

    private fun revealAnswer() {
        isAnswered = true
        val opts = sortedOptionsCache[index]
        val quizId = quizzes[index].quiz.quizId
        val chosen = opts[selectedIdx]
        val correct = chosen.isCorrect
        if (correct) correctCount++

        // 정답 위치 = isCorrect 인 보기의 인덱스
        val correctIdx = opts.indexOfFirst { it.isCorrect }

        // 정답/오답 카드 색 변경
        for (i in 0..3) {
            when (i) {
                correctIdx -> optionCards[i]?.setCardBackgroundColor(0xFFD7F2DC.toInt())
                selectedIdx -> if (!correct) optionCards[i]?.setCardBackgroundColor(0xFFFADBD8.toInt())
            }
        }

        // 해설 카드
        if (correct) {
            tvResultLabel.text = "✅ 정답입니다"
            tvResultLabel.setTextColor(0xFF1B7A2E.toInt())
        } else {
            tvResultLabel.text = "❌ 오답입니다"
            tvResultLabel.setTextColor(0xFFB7333A.toInt())
        }
        tvExplanation.text = quizzes[index].quiz.explanation
        cardExplanation.visibility = View.VISIBLE

        tvCorrect.text = "정답: ${correctCount}개"
        btnCheck.text = if (index == quizzes.size - 1) "결과 보기" else "다음 문제"

        // DB 기록 (실패해도 UI는 계속 가게)
        lifecycleScope.launch {
            try {
                repo.saveAnswer(
                    userUuid = userUuid,
                    quizId = quizId,
                    chosenOptionId = chosen.optionId,
                    isCorrect = correct
                )
            } catch (e: Exception) {
                // 통계 저장은 베스트-에포트. 사용자 흐름 방해 안 함.
            }
        }
    }

    private fun showFinish() {
        AlertDialog.Builder(this)
            .setTitle("퀴즈 완료")
            .setMessage("총 ${quizzes.size}문제 중 ${correctCount}문제 맞혔습니다.")
            .setPositiveButton("확인") { _, _ -> finish() }
            .setCancelable(false)
            .show()
    }

    private fun confirmExit() {
        AlertDialog.Builder(this)
            .setTitle("퀴즈 종료")
            .setMessage("현재까지의 진행은 저장되지 않습니다. 종료하시겠습니까?")
            .setPositiveButton("종료") { _, _ -> finish() }
            .setNegativeButton("취소", null)
            .show()
    }


}
