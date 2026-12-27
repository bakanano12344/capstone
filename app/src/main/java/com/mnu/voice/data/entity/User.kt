package com.mnu.voice.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 앱 사용자 (단일 디바이스 = 단일 user_uuid).
 * 회원가입 없이 설치 시 UUID를 생성해 저장한다.
 */
@Entity(tableName = "User")
data class User(
    @PrimaryKey
    @ColumnInfo(name = "user_uuid")
    val userUuid: String,

    @ColumnInfo(name = "create_at")
    val createAt: Long,

    @ColumnInfo(name = "last_access_at")
    val lastAccessAt: Long,

    @ColumnInfo(name = "os_type")
    val osType: String,

    @ColumnInfo(name = "app_version")
    val appVersion: String
)
