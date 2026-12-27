package com.mnu.voice

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.mnu.voice.data.AppDatabase
import com.mnu.voice.data.entity.User
import com.mnu.voice.quiz.QuizSeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 앱 전체 수명주기를 가진 Application.
 *
 * 책임:
 *  1) Room DB 인스턴스 보유 (싱글톤은 AppDatabase.get이 관리)
 *  2) 디바이스 단위 user_uuid 발급/조회 (SharedPreferences에 저장)
 *  3) 앱 첫 실행 시 퀴즈 시드 데이터 1회 삽입
 *
 * AndroidManifest.xml의 <application android:name=".VoiceApp" /> 로 등록되어야 한다.
 */
class VoiceApp : Application() {

    /** 앱 어디서든 백그라운드 작업 띄울 때 쓰는 스코프. Application 살아있는 동안 유지. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 현재 디바이스의 user_uuid. onCreate에서 보장된 후 읽힌다. */
    @Volatile
    var userUuid: String = ""
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        // user_uuid 즉시 보장 (SharedPreferences는 동기 읽기)
        userUuid = ensureUserUuid()

        // DB 초기화 (User 행 + 시드 퀴즈) 는 IO로
        appScope.launch {
            val db = AppDatabase.get(applicationContext)
            ensureUserRow(db, userUuid)
            ensureQuizSeed(db)
        }
    }

    /** SharedPreferences에 user_uuid 가 없으면 새로 만들어 저장 후 반환. */
    private fun ensureUserUuid(): String {
        val prefs: SharedPreferences =
            getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_USER_UUID, null)
        if (existing != null) return existing

        val newUuid = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_USER_UUID, newUuid).apply()
        return newUuid
    }

    /** User 테이블에 이 디바이스의 row가 있는지 확인하고, 없으면 insert. */
    private suspend fun ensureUserRow(db: AppDatabase, uuid: String) {
        val now = System.currentTimeMillis()
        val existing = db.userDao().findByUuid(uuid)
        if (existing == null) {
            db.userDao().insert(
                User(
                    userUuid = uuid,
                    createAt = now,
                    lastAccessAt = now,
                    osType = "Android ${Build.VERSION.RELEASE}",
                    appVersion = appVersionName()
                )
            )
        } else {
            db.userDao().touchLastAccess(uuid, now)
        }
    }

    /** Quiz 테이블이 비어있으면 시드 10문제(+ 보기) 일괄 삽입. */
    private suspend fun ensureQuizSeed(db: AppDatabase) {
        if (db.quizDao().count() > 0) return
        QuizSeed.insertAll(db.quizDao())
    }

    private fun appVersionName(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "unknown"
        } catch (e: Exception) {
            "unknown"
        }
    }

    companion object {
        private const val PREFS = "voice_app_prefs"
        private const val KEY_USER_UUID = "user_uuid"

        @Volatile
        private var instance: VoiceApp? = null

        /** 어디서든 현재 Application 가져오기 (Context 없이도 user_uuid 접근). */
        @JvmStatic
        fun get(): VoiceApp =
            instance ?: error("VoiceApp not initialized. Check AndroidManifest android:name=\".VoiceApp\"")
    }
}