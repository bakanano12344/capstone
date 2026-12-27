package com.mnu.voice;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.mnu.voice.data.AppDatabase;

public class SettingsActivity extends Activity {

    ImageView closeButton;
    TextView notificationSetting, smsSetting, appVersionText;
    TextView resetQuizHistory, resetDetectHistory;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        closeButton = findViewById(R.id.closeButton);
        notificationSetting = findViewById(R.id.notificationSetting);
        smsSetting = findViewById(R.id.smsSetting);
        appVersionText = findViewById(R.id.appVersionText);
        resetQuizHistory = findViewById(R.id.resetQuizHistory);
        resetDetectHistory = findViewById(R.id.resetDetectHistory);

        resetQuizHistory.setOnClickListener(v -> confirmReset(
                "퀴즈 이력 초기화",
                "지금까지의 퀴즈 풀이 기록을 모두 삭제할까요?\n이 작업은 되돌릴 수 없습니다.",
                ResetTarget.QUIZ
        ));

        resetDetectHistory.setOnClickListener(v -> confirmReset(
                "탐지 이력 초기화",
                "지금까지의 통화 분석 기록을 모두 삭제할까요?\n이 작업은 되돌릴 수 없습니다.",
                ResetTarget.DETECT
        ));

        closeButton.setOnClickListener(v -> finish());

        notificationSetting.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });

        smsSetting.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });

        appVersionText.setText("앱 버전 1.0");
    }

    private enum ResetTarget { QUIZ, DETECT }

    private void confirmReset(String title, String message, ResetTarget target) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("취소", null)
                .setPositiveButton("삭제", (dialog, which) -> doReset(target))
                .show();
    }

    private void doReset(ResetTarget target) {
        final String userUuid = VoiceApp.get().getUserUuid();
        new Thread(() -> {
            try {
                AppDatabase db = AppDatabase.get(getApplicationContext());
                if (target == ResetTarget.QUIZ) {
                    db.quizHistoryDao().deleteByUserBlocking(userUuid);
                } else {
                    db.analysisDao().deleteByUserBlocking(userUuid);
                }
                runOnUiThread(() -> Toast.makeText(
                        this, "초기화되었습니다.", Toast.LENGTH_SHORT
                ).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(
                        this, "초기화 실패: " + e.getMessage(), Toast.LENGTH_SHORT
                ).show());
            }
        }).start();
    }
}