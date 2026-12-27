package com.mnu.voice.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 보이스피싱 분석 1회 = 1 row.
 * user_uuid, phone_id 둘 다 FK. 사용자/번호가 삭제되면 같이 정리.
 */
@Entity(
    tableName = "Analysis",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["user_uuid"],
            childColumns = ["user_uuid"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PhoneNumber::class,
            parentColumns = ["phone_id"],
            childColumns = ["phone_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("user_uuid"),
        Index("phone_id")
    ]
)
data class Analysis(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "analysis_id")
    val analysisId: Long = 0L,

    @ColumnInfo(name = "user_uuid")
    val userUuid: String,

    @ColumnInfo(name = "phone_id")
    val phoneId: Long,

    /** "TEXT" | "AUDIO" | "CALL" 등. 일단 자유 문자열로 두고 추후 enum 변환기 추가 */
    @ColumnInfo(name = "input_type")
    val inputType: String,

    /** 모델 판정 결과. "SCAM" | "NORMAL" | 점수 문자열 등 */
    @ColumnInfo(name = "result")
    val result: String,

    @ColumnInfo(name = "analyzed_at")
    val analyzedAt: Long
)
