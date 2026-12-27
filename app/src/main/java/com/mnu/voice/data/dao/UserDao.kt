package com.mnu.voice.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnu.voice.data.entity.User

@Dao
interface UserDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(user: User): Long

    @Query("SELECT * FROM User WHERE user_uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): User?

    @Query("SELECT * FROM User LIMIT 1")
    suspend fun getCurrent(): User?

    @Query("UPDATE User SET last_access_at = :now WHERE user_uuid = :uuid")
    suspend fun touchLastAccess(uuid: String, now: Long)
}
