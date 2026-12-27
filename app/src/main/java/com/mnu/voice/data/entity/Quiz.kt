package com.mnu.voice.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 퀴즈 문제 1개. 보기(QuizOption)는 별도 테이블에 quiz_id로 묶인다.
 */
@Entity(tableName = "Quiz")
data class Quiz(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "quiz_id")
    val quizId: Long = 0L,

    @ColumnInfo(name = "question")
    val question: String,

    @ColumnInfo(name = "explanation")
    val explanation: String
)
