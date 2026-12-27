package com.mnu.voice.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mnu.voice.data.entity.Quiz
import com.mnu.voice.data.entity.QuizOption
import com.mnu.voice.data.relation.QuizWithOptions

@Dao
interface QuizDao {

    // ----- Quiz -----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuiz(quiz: Quiz): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuizzes(quizzes: List<Quiz>): List<Long>

    @Query("SELECT COUNT(*) FROM Quiz")
    suspend fun count(): Int

    @Query("SELECT * FROM Quiz")
    suspend fun getAll(): List<Quiz>

    // ----- QuizOption -----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOption(option: QuizOption): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOptions(options: List<QuizOption>)

    @Query("SELECT * FROM Quiz_Option WHERE quiz_id = :quizId ORDER BY option_order ASC")
    suspend fun getOptionsForQuiz(quizId: Long): List<QuizOption>

    // ----- Quiz + Options -----

    @Transaction
    @Query("SELECT * FROM Quiz WHERE quiz_id = :quizId LIMIT 1")
    suspend fun getQuizWithOptions(quizId: Long): QuizWithOptions?

    @Transaction
    @Query("SELECT * FROM Quiz")
    suspend fun getAllWithOptions(): List<QuizWithOptions>

    /**
     * 무작위 N개 가져오기. SQLite RANDOM()을 쓰면 매번 새 순서로 나온다.
     * QuizPlayActivity의 "10문제 랜덤" 용도.
     */
    @Transaction
    @Query("SELECT * FROM Quiz ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomWithOptions(limit: Int): List<QuizWithOptions>

    @Query("SELECT * FROM Quiz ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomQuizOnly(limit: Int): List<Quiz>
}
