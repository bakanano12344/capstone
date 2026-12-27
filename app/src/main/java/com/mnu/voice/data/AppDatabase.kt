package com.mnu.voice.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.mnu.voice.data.dao.AnalysisDao
import com.mnu.voice.data.dao.PhoneNumberDao
import com.mnu.voice.data.dao.QuizDao
import com.mnu.voice.data.dao.QuizHistoryDao
import com.mnu.voice.data.dao.UserDao
import com.mnu.voice.data.entity.Analysis
import com.mnu.voice.data.entity.PhoneNumber
import com.mnu.voice.data.entity.Quiz
import com.mnu.voice.data.entity.QuizHistory
import com.mnu.voice.data.entity.QuizOption
import com.mnu.voice.data.entity.User

@Database(
    entities = [
        User::class,
        PhoneNumber::class,
        Analysis::class,
        Quiz::class,
        QuizOption::class,
        QuizHistory::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun phoneNumberDao(): PhoneNumberDao
    abstract fun analysisDao(): AnalysisDao
    abstract fun quizDao(): QuizDao
    abstract fun quizHistoryDao(): QuizHistoryDao

    companion object {
        private const val DB_NAME = "voice.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        @JvmStatic
        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    // 스키마 깨질 일 거의 없지만 초기 개발 단계에선 안전망:
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
