package com.mnu.voice.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 분석 대상이 된 전화번호.
 * 같은 번호가 여러 번 분석될 수 있으므로 phone_number에 unique index를 주어
 * 동일 번호는 같은 phone_id로 누적 관리한다.
 */
@Entity(
    tableName = "Phone_Number",
    indices = [Index(value = ["phone_number"], unique = true)]
)
data class PhoneNumber(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "phone_id")
    val phoneId: Long = 0L,

    @ColumnInfo(name = "phone_number")
    val phoneNumber: String,

    /** 마지막 판정 결과로 갱신되는 캐시 값. true=피싱 의심 */
    @ColumnInfo(name = "is_scam")
    val isScam: Boolean,

    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
