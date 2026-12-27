package com.mnu.voice

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity

/**
 * 시나리오 훈련 진입 화면 (vishing_simulation.xml).
 *
 * - btn_back_icon       : 뒤로가기
 * - btn_start_training  : 통화 모의 화면(VishingCallingActivity)으로 이동
 *
 * 시나리오는 통화 화면에서 랜덤으로 선택한다 (여기서는 별도 분기 X).
 */
class VishingSimulationActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.vishing_simulation)

        findViewById<ImageView>(R.id.btn_back_icon).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btn_start_training).setOnClickListener {
            startActivity(Intent(this, VishingCallingActivity::class.java))
        }
    }
}
