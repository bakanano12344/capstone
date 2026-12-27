package com.mnu.voice.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 퀴즈 보기. 한 quiz_id에 여러 row.
 * option_order로 화면 표시 순서를 결정 (1~4).
 */
@Entity(
    tableName = "Quiz_Option",
    foreignKeys = [
        ForeignKey(
            entity = Quiz::class,
            parentColumns = ["quiz_id"],
            childColumns = ["quiz_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("quiz_id")]
)
data class QuizOption(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "option_id")
    val optionId: Long = 0L,

    @ColumnInfo(name = "quiz_id")
    val quizId: Long,

    @ColumnInfo(name = "content")
    val content: String,

    @ColumnInfo(name = "is_correct")
    val isCorrect: Boolean,

    @ColumnInfo(name = "option_order")
    val optionOrder: Int
)
