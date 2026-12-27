package com.mnu.voice

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * 홈 화면.
 *
 * 카드:
 *  - card_detection  → VishingDetectionActivity
 *  - card_quiz       → QuizMainActivity            (퀴즈)
 *  - card_training   → VishingSimulationActivity   (시나리오 훈련)
 *
 * 하단 nav:
 *  - 홈       : 현재 화면 (no-op)
 *  - 퀴즈이력 : StatsActivity (퀴즈 풀이 통계)
 *  - 탐지이력 : AnalysisHistoryActivity (통화 분석 이력)
 *  - 설정     : SettingsActivity
 *
 * 주의: 예전 코드처럼 onCreate 끝에 무조건 startActivity 호출하지 말 것.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.main)

        // ----- 문자(SMS) 탐지용 권한 요청 -----
        // RECEIVE_SMS: 문자 수신 감지, POST_NOTIFICATIONS: 알림(안드13+)
        requestSmsPermissions()

        // ----- 상단 카드 -----
        findViewById<CardView>(R.id.card_detection).setOnClickListener {
            startActivity(Intent(this, VishingDetectionActivity::class.java))
        }

        findViewById<CardView>(R.id.card_sms).setOnClickListener {
            startActivity(Intent(this, SmsTrainingActivity::class.java))
        }

        findViewById<CardView>(R.id.card_quiz).setOnClickListener {
            startActivity(Intent(this, QuizMainActivity::class.java))
        }

        findViewById<CardView>(R.id.card_training).setOnClickListener {
            startActivity(Intent(this, VishingSimulationActivity::class.java))
        }

        // ----- 하단 nav -----
        // main.xml의 하단 nav 4개 LinearLayout에는 id가 없어서
        // 부모(bottom_nav_bar)에서 인덱스로 가져온다.
        // 순서: [홈, 퀴즈이력, 탐지이력, 설정]
        val bottomNav = findViewById<LinearLayout>(R.id.bottom_nav_bar)
        val navHome = bottomNav.getChildAt(0)
        val navQuizHistory = bottomNav.getChildAt(1)
        val navDetectHistory = bottomNav.getChildAt(2)
        val navSettings = bottomNav.getChildAt(3)

        navHome.setOnClickListener {
            // 이미 홈. 아무것도 안 함.
        }
        navQuizHistory.setOnClickListener {
            startActivity(Intent(this, StatsActivity::class.java))
        }
        navDetectHistory.setOnClickListener {
            startActivity(Intent(this, AnalysisHistoryActivity::class.java))
        }
        navSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    /** 문자 탐지에 필요한 권한을 아직 허용 안 했으면 요청한다. */
    private fun requestSmsPermissions() {
        val needed = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECEIVE_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(android.Manifest.permission.RECEIVE_SMS)
        }

        // READ_PHONE_STATE: 수신 전화번호 확인(위험 번호 경고)
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(android.Manifest.permission.READ_PHONE_STATE)
        }

        // POST_NOTIFICATIONS 는 안드로이드 13(TIRAMISU)+ 에서만 필요
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 1001)
        }
    }
}