package com.mnu.voice;

import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import org.tensorflow.lite.Interpreter;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.HashMap;
import java.util.Map;

public class SmsTrainingActivity extends Activity {

    TextView backText, countText, resultTitle, resultContent, riskList;
    EditText smsInput;
    Button analyzeButton, resetButton;

    Interpreter tflite;
    Map<String, Integer> vocab = new HashMap<>();

    private static final int VOCAB_SIZE = 5000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sms_training);

        backText = findViewById(R.id.backText);
        smsInput = findViewById(R.id.smsInput);
        countText = findViewById(R.id.countText);
        analyzeButton = findViewById(R.id.analyzeButton);
        resetButton = findViewById(R.id.resetButton);
        resultTitle = findViewById(R.id.resultTitle);
        resultContent = findViewById(R.id.resultContent);
        riskList = findViewById(R.id.riskList);

        backText.setOnClickListener(v -> finish());

        loadModel();
        loadVocab();

        analyzeButton.setOnClickListener(v -> analyzeSmsWithTFLite());

        resetButton.setOnClickListener(v -> {
            smsInput.setText("");
            countText.setText("0 글자");
            resultTitle.setText("");
            resultContent.setText("");
            riskList.setText("");
        });
    }

    private void loadModel() {
        try {
            tflite = new Interpreter(loadModelFile("phishing_model.tflite"));
        } catch (Exception e) {
            resultTitle.setText("모델 오류");
            resultContent.setText("phishing_model.tflite 파일을 assets 폴더에 넣었는지 확인하세요.");
            riskList.setText(e.getMessage());
        }
    }

    private MappedByteBuffer loadModelFile(String modelName) throws Exception {
        AssetFileDescriptor fileDescriptor = getAssets().openFd(modelName);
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

    private void loadVocab() {
        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(getAssets().open("vocab.txt"))
            );

            String line;
            int index = 0;

            while ((line = reader.readLine()) != null && index < VOCAB_SIZE) {
                vocab.put(line.trim(), index);
                index++;
            }

            reader.close();

        } catch (Exception e) {
            resultTitle.setText("단어장 오류");
            resultContent.setText("vocab.txt 파일을 assets 폴더에 넣었는지 확인하세요.");
            riskList.setText(e.getMessage());
        }
    }

    private void analyzeSmsWithTFLite() {
        String text = smsInput.getText().toString().trim();
        countText.setText(text.length() + " 글자");

        if (text.isEmpty()) {
            resultTitle.setText("입력 필요");
            resultContent.setText("분석할 문자 내용을 입력해주세요.");
            riskList.setText("");
            return;
        }

        if (tflite == null || vocab.isEmpty()) {
            resultTitle.setText("분석 불가");
            resultContent.setText("모델 또는 단어장 파일이 정상적으로 로드되지 않았습니다.");
            riskList.setText("assets 폴더의 phishing_model.tflite, vocab.txt를 확인하세요.");
            return;
        }

        float[][] input = new float[1][VOCAB_SIZE];
        String[] words = tokenize(text);

        for (String word : words) {
            Integer index = vocab.get(word);
            if (index != null) {
                input[0][index] += 1.0f;
            }
        }

        float[][] output = new float[1][1];
        tflite.run(input, output);

        float phishingProbability = output[0][0];

        if (phishingProbability < 0.4f) {
            resultTitle.setText("정상");
            resultContent.setText("AI 모델 분석 결과, 보이스피싱 가능성이 낮은 문자로 판단됩니다.");
            riskList.setText("보이스피싱 가능성: " + percent(phishingProbability));
        } else if (phishingProbability < 0.7f) {
            resultTitle.setText("주의");
            resultContent.setText("AI 모델 분석 결과, 일부 의심 패턴이 발견되었습니다. 링크 클릭이나 개인정보 입력에 주의하세요.");
            riskList.setText("보이스피싱 가능성: " + percent(phishingProbability));
        } else {
            resultTitle.setText("위험");
            resultContent.setText("AI 모델 분석 결과, 보이스피싱 가능성이 높은 문자로 판단됩니다. 계좌이체, 인증번호 입력, 링크 클릭을 하지 마세요.");
            riskList.setText("보이스피싱 가능성: " + percent(phishingProbability));
        }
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

    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (tflite != null) {
            tflite.close();
        }
    }
}