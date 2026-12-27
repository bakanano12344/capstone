package com.mnu.voice

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity

/**
 * 퀴즈 시작 안내 화면.
 * - 상단 뒤로가기 아이콘 (btn_back_quiz) → finish()
 * - 하단 "퀴즈 시작하기" 버튼 (btn_start_quiz) → QuizPlayActivity
 */
class QuizMainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.quiz_main)

        findViewById<ImageView>(R.id.btn_back_quiz).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btn_start_quiz).setOnClickListener {
            startActivity(Intent(this, QuizPlayActivity::class.java))
        }
    }
}
