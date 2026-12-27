package com.mnu.voice;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.os.Build;
import android.provider.Telephony;

import org.tensorflow.lite.Interpreter;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.HashMap;
import java.util.Map;

public class SmsReceiver extends BroadcastReceiver {

    private static final String CHANNEL_ID = "sms_warning_channel";
    private static final int VOCAB_SIZE = 5000;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            return;
        }

        StringBuilder smsText = new StringBuilder();

        for (android.telephony.SmsMessage sms : Telephony.Sms.Intents.getMessagesFromIntent(intent)) {
            smsText.append(sms.getMessageBody());
        }

        analyzeWithTFLite(context, smsText.toString());
    }

    private void analyzeWithTFLite(Context context, String smsText) {
        Interpreter tflite = null;

        try {
            tflite = new Interpreter(loadModelFile(context, "phishing_model.tflite"));
            Map<String, Integer> vocab = loadVocab(context);

            float[][] input = new float[1][VOCAB_SIZE];

            String[] words = tokenize(smsText);

            for (String word : words) {
                Integer index = vocab.get(word);

                if (index != null) {
                    input[0][index] += 1.0f;
                }
            }

            float[][] output = new float[1][1];

            tflite.run(input, output);

            float probability = output[0][0];

            String level;
            String message;

            if (probability < 0.4f) {
                level = "정상";
                message = "보이스피싱 가능성 낮음: " + percent(probability);
            } else if (probability < 0.7f) {
                level = "주의";
                message = "의심 문자 가능성 있음: " + percent(probability);
            } else {
                level = "위험";
                message = "보이스피싱 가능성 높음: " + percent(probability);
            }

            showNotification(
                    context,
                    "문자 탐지 결과: " + level,
                    message
            );

        } catch (Exception e) {
            showNotification(
                    context,
                    "문자 분석 오류",
                    "모델 또는 단어장 파일을 확인하세요."
            );

        } finally {
            if (tflite != null) {
                tflite.close();
            }
        }
    }

    private MappedByteBuffer loadModelFile(Context context, String modelName) throws Exception {
        AssetFileDescriptor fileDescriptor = context.getAssets().openFd(modelName);
        FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
        FileChannel fileChannel = inputStream.getChannel();

        long startOffset = fileDescriptor.getStartOffset();
        long declaredLength = fileDescriptor.getDeclaredLength();

        return fileChannel.map(
                FileChannel.MapMode.READ_ONLY,
                startOffset,
                declaredLength
        );
    }

    private Map<String, Integer> loadVocab(Context context) throws Exception {
        Map<String, Integer> vocab = new HashMap<>();

        BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open("vocab.txt"))
        );

        String line;
        int index = 0;

        while ((line = reader.readLine()) != null && index < VOCAB_SIZE) {
            vocab.put(line.trim(), index);
            index++;
        }

        reader.close();

        return vocab;
    }

    private String[] tokenize(String text) {
        return text
                .replaceAll("[^가-힣a-zA-Z0-9]", " ")
                .toLowerCase()
                .split("\\s+");
    }

    private String percent(float value) {
        return String.format("%.1f%%", value * 100);
    }

    private void showNotification(Context context, String title, String message) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

        if (manager == null) {
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "문자 위험 탐지 알림",
                    NotificationManager.IMPORTANCE_HIGH
            );

            manager.createNotificationChannel(channel);
        }

        android.app.Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new android.app.Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new android.app.Notification.Builder(context);
        }

        builder.setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new android.app.Notification.BigTextStyle().bigText(message))
                .setAutoCancel(true);

        manager.notify((int) System.currentTimeMillis(), builder.build());
    }
}