package com.mnu.voice.data.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.mnu.voice.data.entity.Quiz
import com.mnu.voice.data.entity.QuizOption

/**
 * 퀴즈 1문제 + 보기 N개를 한 번의 쿼리로 가져오기 위한 관계 클래스.
 * QuizDao.getQuizWithOptions()에서 사용.
 */
data class QuizWithOptions(
    @Embedded
    val quiz: Quiz,

    @Relation(
        parentColumn = "quiz_id",
        entityColumn = "quiz_id"
    )
    val options: List<QuizOption>
)
