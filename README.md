# VoicePhishingGuard | 보이스피싱 탐지 및 훈련

통화 녹음과 문자에서 의심 신호를 찾고, 모의 통화로 대응을 연습하는 Android 앱입니다. 통화는 [FastAPI 서버](https://github.com/bakanano12344/voiceserver)에서 분석하고 문자는 기기 안에서 처리합니다.

**국립목포대학교 컴퓨터공학과 캡스톤디자인** · 2026.03–06 · 3인 팀 · 팀장 김현동  
**2026 한국콘텐츠학회 종합학술대회 캡스톤디자인 논문 경진대회 우수상**  
수상 논문 「통화 음성 패턴 분석을 통한 보이스피싱 탐지 및 시나리오 기반 훈련 시스템 설계」

## 사용 화면

| 홈 | 녹음 분석 | 문자 검사 | 모의 통화 피드백 |
|:---:|:---:|:---:|:---:|
| ![홈](docs/screens/home.png) | ![녹음 분석](docs/screens/call.png) | ![문자 검사](docs/screens/sms.png) | ![훈련 결과](docs/screens/training.png) |

프로젝트 발표 당시 화면입니다. 분석 결과는 참고용이며, 화면에 표시된 점수는 해당 예시의 결과입니다.

## 설계와 구현

```mermaid
flowchart LR
  A[통화 녹음] -->|POST /detect| B[FastAPI]
  B --> C[CLOVA Speech]
  C --> D[KLUE RoBERTa + 키워드 규칙]
  D --> E[위험 단계와 인식 문장]
  F[수신 또는 입력 문자] --> G[기기 내 TFLite] --> H[문자 위험 알림]
  I[모의 통화] --> J[음성 인식과 AI 대화] --> K[대응 피드백]
```

| 기능 | 구현에서 확인할 부분 |
|---|---|
| [녹음 분석](app/src/main/java/com/mnu/voice/VishingDetectionActivity.kt) | 사용자가 선택한 녹음을 OkHttp로 전송하고 모델 점수와 키워드 가산점을 구분해 표시합니다. |
| [문자 검사](app/src/main/java/com/mnu/voice/SmsReceiver.java) | 기기 안에서 어휘 사전과 IDF를 이용해 문자를 벡터로 변환하고 TFLite 모델을 실행합니다. |
| [대응 훈련](app/src/main/java/com/mnu/voice/ai/) | 음성 인식과 합성, Gemini 및 Groq를 연결해 상황별 대화와 피드백을 제공합니다. |
| [학습 이력](app/src/main/java/com/mnu/voice/data/) | Room으로 퀴즈와 분석 이력을 관리합니다. |

## Android Studio에서 실행

1. 저장소 루트를 Android Studio에서 열고 Gradle 동기화를 실행합니다. 앱은 Android API 26 이상을 대상으로 합니다.
2. AI 대화를 사용하려면 `app/src/main/assets/api_keys.properties.sample`을 같은 폴더의 `api_keys.properties`로 복사해 개인 테스트 키를 입력합니다.
3. 녹음 분석에는 별도 서버가 필요합니다. 같은 폴더에 `server_url.txt`를 만들고 본인이 관리하는 HTTPS 서버의 기본 주소를 한 줄로 입력합니다. 앱이 경로에 `/detect`를 붙입니다.
4. 테스트 기기에서 필요한 권한을 허용하고 가상 예문으로 검사합니다. 문자 분석 모델은 저장소에 포함되어 있습니다.

키와 서버 주소 파일은 Git에서 제외됩니다. 앱의 assets는 APK에 포함되므로 실제 키를 넣은 빌드를 배포하지 마세요. 녹음은 서버와 CLOVA Speech로 전송되므로 시연에는 합성 데이터나 사용 동의를 받은 자료를 사용하세요.
