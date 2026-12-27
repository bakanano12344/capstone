package com.mnu.voice.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mnu.voice.data.entity.QuizHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface QuizHistoryDao {

    @Insert
    suspend fun insert(history: QuizHistory): Long

    @Insert
    suspend fun insertAll(histories: List<QuizHistory>)

    @Query(
        """
        SELECT * FROM Quiz_History
        WHERE user_uuid = :userUuid
        ORDER BY answered_at DESC
        """
    )
    fun observeByUser(userUuid: String): Flow<List<QuizHistory>>

    @Query("SELECT COUNT(*) FROM Quiz_History WHERE user_uuid = :userUuid")
    suspend fun totalCount(userUuid: String): Int

    @Query("SELECT COUNT(*) FROM Quiz_History WHERE user_uuid = :userUuid AND is_correct = 1")
    suspend fun correctCount(userUuid: String): Int

    /** 특정 퀴즈를 그 사용자가 푼 적이 있는가? (틀린 문제 다시 풀기 기능 등) */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM Quiz_History
            WHERE user_uuid = :userUuid AND quiz_id = :quizId
        )
        """
    )
    suspend fun hasAnswered(userUuid: String, quizId: Long): Boolean

    /** 이 사용자의 퀴즈 풀이 이력 전체 삭제 (퀴즈 이력 초기화). Java(설정)에서 스레드로 호출. */
    @Query("DELETE FROM Quiz_History WHERE user_uuid = :userUuid")
    fun deleteByUserBlocking(userUuid: String)
}
