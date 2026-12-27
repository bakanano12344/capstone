package com.mnu.voice.quiz

import android.content.Context
import com.mnu.voice.data.AppDatabase
import com.mnu.voice.data.entity.QuizHistory
import com.mnu.voice.data.relation.QuizWithOptions

/**
 * 퀴즈 화면에서 쓰는 DB 게이트웨이.
 *
 * 책임:
 *  - 랜덤 N문제 + 보기 통째로 가져오기
 *  - 풀이 결과(Quiz_History)에 저장
 *
 * Activity가 직접 DAO 부르는 대신 이걸 거치게 해서 코드를 정리.
 */
class QuizRepository(private val db: AppDatabase) {

    suspend fun loadRandom(count: Int): List<QuizWithOptions> {
        val quizzes = db.quizDao().getRandomQuizOnly(count)

        return quizzes.mapNotNull { quiz ->
            db.quizDao().getQuizWithOptions(quiz.quizId)
        }
    }

    /**
     * 풀이 1건 기록.
     * userUuid 는 VoiceApp.get().userUuid 에서 가져온다.
     */
    suspend fun saveAnswer(
        userUuid: String,
        quizId: Long,
        chosenOptionId: Long,
        isCorrect: Boolean
    ) {
        db.quizHistoryDao().insert(
            QuizHistory(
                userUuid = userUuid,
                quizId = quizId,
                optionId = chosenOptionId,
                isCorrect = isCorrect,
                answeredAt = System.currentTimeMillis()
            )
        )
    }

    companion object {
        /** Context에서 한 줄로 만들기 위한 헬퍼. */
        fun from(context: Context): QuizRepository =
            QuizRepository(AppDatabase.get(context.applicationContext))
    }

}
