package com.mnu.voice;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.telephony.TelephonyManager;

import com.mnu.voice.data.AppDatabase;
import com.mnu.voice.data.entity.PhoneNumber;

/**
 * 수신 전화 감지 → 그 번호가 DB에 '피싱(is_scam)'으로 기록돼 있으면 경고 알림.
 *
 * 안드로이드 일반 앱은 통화를 직접 끊을 수 없으므로(차단은 기본 전화앱/CallScreeningService
 * 권한 필요), 여기서는 사용자가 직접 끊도록 '경고 알림'만 띄운다.
 *
 * 동작:
 *  - 전화벨(RINGING) 상태가 되면 EXTRA_INCOMING_NUMBER 로 발신번호를 받는다.
 *  - 번호를 숫자만 남겨 정규화한 뒤 PhoneNumberDao 로 조회.
 *  - is_scam 으로 기록된 번호면 높은 우선순위 알림을 띄운다.
 *
 * AndroidManifest:
 *  - <uses-permission android:name="android.permission.READ_PHONE_STATE"/>
 *  - <receiver> 에 android.intent.action.PHONE_STATE 액션 등록
 */
public class CallReceiver extends BroadcastReceiver {

    private static final String CHANNEL_ID = "call_warning_channel";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) {
            return;
        }

        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        // 벨이 울리는 순간에만 검사 (통화중/종료 상태는 무시)
        if (!TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            return;
        }

        String incoming = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        if (incoming == null || incoming.trim().isEmpty()) {
            return;
        }

        final String digits = normalize(incoming);
        if (digits.isEmpty()) {
            return;
        }

        final Context appContext = context.getApplicationContext();

        // DB 조회는 디스크 I/O 라 메인스레드에서 하면 안 됨 → goAsync + 별도 스레드
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                AppDatabase db = AppDatabase.get(appContext);
                PhoneNumber scam = db.phoneNumberDao().findScamByDigitsBlocking(digits);
                if (scam != null) {
                    showWarning(appContext, incoming);
                }
            } catch (Exception ignored) {
                // 조회 실패는 조용히 무시 (알림만 안 뜸)
            } finally {
                pending.finish();
            }
        }).start();
    }

    /** 하이픈/공백 제거 + 국제표기(+82)를 0으로. 숫자만 남긴다. */
    private String normalize(String raw) {
        String s = raw.replace("-", "").replace(" ", "");
        if (s.startsWith("+82")) {
            s = "0" + s.substring(3);
        }
        // 그 외 숫자가 아닌 문자 제거
        return s.replaceAll("[^0-9]", "");
    }

    private void showWarning(Context context, String number) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "위험 번호 수신 경고",
                    NotificationManager.IMPORTANCE_HIGH
            );
            manager.createNotificationChannel(channel);
        }

        String message = number + " 번호는 이전에 보이스피싱 위험으로 분석된 번호입니다. "
                + "통화에 주의하고, 금전·개인정보 요구 시 즉시 끊으세요.";

        android.app.Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new android.app.Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new android.app.Notification.Builder(context);
        }

        builder.setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("\u26A0 위험 번호 수신")
                .setContentText(message)
                .setStyle(new android.app.Notification.BigTextStyle().bigText(message))
                .setAutoCancel(true);

        manager.notify((int) System.currentTimeMillis(), builder.build());
    }
}
