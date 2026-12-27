package com.mnu.voice.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mnu.voice.data.entity.Analysis
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {

    @Insert
    suspend fun insert(analysis: Analysis): Long

    @Query(
        """
        SELECT * FROM Analysis
        WHERE user_uuid = :userUuid
        ORDER BY analyzed_at DESC
        """
    )
    fun observeByUser(userUuid: String): Flow<List<Analysis>>

    @Query(
        """
        SELECT * FROM Analysis
        WHERE phone_id = :phoneId
        ORDER BY analyzed_at DESC
        """
    )
    suspend fun findByPhone(phoneId: Long): List<Analysis>

    @Query("SELECT COUNT(*) FROM Analysis WHERE user_uuid = :userUuid")
    suspend fun countByUser(userUuid: String): Int

    /** result 문자열에 :keyword 가 포함된 행의 개수 (예: "위험" / "경고" 카운트용). */
    @Query(
        "SELECT COUNT(*) FROM Analysis WHERE user_uuid = :userUuid AND result LIKE '%' || :keyword || '%'"
    )
    suspend fun countByUserAndResult(userUuid: String, keyword: String): Int

    /** 이력 화면용: 최근 분석 N건을 최신순으로. */
    @Query(
        """
        SELECT * FROM Analysis
        WHERE user_uuid = :userUuid
        ORDER BY analyzed_at DESC
        LIMIT :limit
        """
    )
    suspend fun recentByUser(userUuid: String, limit: Int): List<Analysis>

    /** 이 사용자의 분석 이력 전체 삭제 (탐지 이력 초기화). Java(설정)에서 스레드로 호출. */
    @Query("DELETE FROM Analysis WHERE user_uuid = :userUuid")
    fun deleteByUserBlocking(userUuid: String)
}
