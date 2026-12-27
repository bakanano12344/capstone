package com.mnu.voice.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 사용자가 퀴즈 1문제를 푼 기록.
 * user_uuid, quiz_id, option_id 3개의 FK를 가진다.
 *
 * 참고: ERD에는 option_id가 FK 표시 없이 컬럼만 그려져 있지만,
 * QuizOption.option_id를 참조하는 의미가 분명하므로 FK로 둔다.
 * 선택지가 삭제될 가능성이 거의 없어 onDelete는 NO_ACTION 유지.
 */
@Entity(
    tableName = "Quiz_History",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["user_uuid"],
            childColumns = ["user_uuid"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Quiz::class,
            parentColumns = ["quiz_id"],
            childColumns = ["quiz_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = QuizOption::class,
            parentColumns = ["option_id"],
            childColumns = ["option_id"],
            onDelete = ForeignKey.NO_ACTION
        )
    ],
    indices = [
        Index("user_uuid"),
        Index("quiz_id"),
        Index("option_id")
    ]
)
data class QuizHistory(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "history_id")
    val historyId: Long = 0L,

    @ColumnInfo(name = "user_uuid")
    val userUuid: String,

    @ColumnInfo(name = "quiz_id")
    val quizId: Long,

    @ColumnInfo(name = "option_id")
    val optionId: Long,

    @ColumnInfo(name = "is_correct")
    val isCorrect: Boolean,

    /** 푼 시각. ERD엔 없지만 통계용으로 거의 필수 → 추가 */
    @ColumnInfo(name = "answered_at")
    val answeredAt: Long
)
