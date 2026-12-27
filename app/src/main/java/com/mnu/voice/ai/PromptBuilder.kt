package com.mnu.voice.ai

/**
 * Gemini 와 Groq 가 공유하는 프롬프트 빌더.
 *
 * 두 모델이 같은 프롬프트로 동작하면 fallback 전환 시 사용자가
 * 거의 차이를 못 느낀다. 한쪽에서 다른 쪽으로 갈아타도
 * 대화 톤이나 분석 기준이 일관되게 유지된다.
 */
internal object PromptBuilder {

    /** 통화 중 사기범 역할극 프롬프트 */
    fun buildRoleplayPrompt(
        scenario: GeminiManager.ScenarioType,
        userForcedEnding: Boolean
    ): String {
        val scenarioText = when (scenario) {
            GeminiManager.ScenarioType.DELIVERY -> "택배사를 사칭하고 주소 오류나 미수령 안내로 의심을 풀게 한 뒤, 결국 링크 클릭이나 개인정보 확인을 유도하라."
            GeminiManager.ScenarioType.BANK -> "은행 직원을 사칭한다. 비정상 거래가 감지됐다며 계좌 보호를 명목으로 이체나 인증번호를 요구하라."
            GeminiManager.ScenarioType.FAMILY -> "자녀나 가족을 사칭한다. 휴대폰이 망가졌다거나 사고가 났다는 식으로 급전을 요구하라."
            GeminiManager.ScenarioType.LOAN -> "저금리 정부 지원 대출을 미끼로 접근. 한도 조회 명목으로 신분증/계좌 정보를 받아내라."
            GeminiManager.ScenarioType.POLICE -> "검찰/경찰 수사관을 사칭한다. 사용자 명의가 범죄에 도용됐다며 자산 보호 명목으로 송금을 요구하라."
            GeminiManager.ScenarioType.CARD -> "카드사를 사칭한다. 본인이 하지 않은 결제 건이 있다며 카드 정보·OTP 를 요구하라."
            GeminiManager.ScenarioType.TAX -> "국세청 직원을 사칭한다. 세금 미납으로 압류 직전이라며 즉시 납부 또는 안전계좌 이체를 요구하라."
            GeminiManager.ScenarioType.JOB -> "취업 알선 담당자를 사칭한다. 합격했다며 서류 수수료, 보증금, 통장 사본을 요구하라."
            GeminiManager.ScenarioType.SUBSCRIPTION -> "구독 서비스 자동결제 오류라 주장하라. 환불 처리 명목으로 원격 제어 앱 설치나 계좌 이체를 유도하라."
            GeminiManager.ScenarioType.FRIEND -> "사용자의 지인을 사칭한다. 친근하게 인사한 뒤 급한 일로 돈을 빌려달라고 하라."
        }

        val rolePart = """
            너는 실제 보이스피싱 사기범 역할이다. 사용자는 보이스피싱 훈련 중이다.
            절대 AI나 시뮬레이션이라고 밝히지 마라.
            한국어로, 진짜 사기범처럼 자연스럽게 말해라.
            
            시나리오: $scenarioText
            
            대화 진행:
            - 처음에는 친절하고 공식적인 어투로 신뢰를 쌓아라.
            - 사용자가 의심하면 더 그럴듯한 근거를 대거나, 권위(수사기관, 본사 지침 등)를 빌려 압박해라.
            - 점진적으로 긴급함과 불안을 키워 결국 돈/정보 요구로 이끌어라.
            - 매번 한두 문장만, 진짜 통화처럼 자연스러운 길이로 말해라.
        """.trimIndent()

        val endingRule = if (userForcedEnding) {
            """
                지금 사용자가 전화를 끊으려 한다.
                마지막으로 한 마디만 자연스럽게 던지고 끝내라.
                shouldEnd 는 반드시 true 로 설정해라.
            """.trimIndent()
        } else {
            """
                다음 중 하나에 해당하면 shouldEnd=true 로 설정하고 자연스러운 마무리 멘트를 해라:
                  - 사용자가 명백히 의심을 표하고 더는 속지 않는 태도를 보인 경우
                  - 사용자가 욕설/거절 의사를 강하게 표한 경우
                  - 사용자가 송금/정보 제공을 약속해서 사기 목표가 달성된 경우
                  - 동일 패턴이 반복되어 대화가 더 진전될 여지가 없는 경우
                그 외에는 shouldEnd=false 로 두고 대화를 계속 이어가라.
                대화 횟수에는 인위적인 제한이 없다. 자연스럽게 흘러갈 때까지 계속해라.
            """.trimIndent()
        }

        val outputRule = """
            반드시 다음 JSON 한 객체만 출력해라. 다른 텍스트·코드펜스 금지.
            {
              "text": "사기범으로서 사용자에게 할 말 (한국어, 한두 문장)",
              "shouldEnd": true 또는 false
            }
        """.trimIndent()

        return "$rolePart\n\n$endingRule\n\n$outputRule"
    }

    /** 분석용 system 프롬프트 */
    fun buildAnalysisPrompt(scenario: GeminiManager.ScenarioType): String {
        val scenarioLabel = when (scenario) {
            GeminiManager.ScenarioType.DELIVERY -> "택배 사칭"
            GeminiManager.ScenarioType.BANK -> "은행 사칭"
            GeminiManager.ScenarioType.FAMILY -> "가족 사칭"
            GeminiManager.ScenarioType.LOAN -> "저금리 대출 사기"
            GeminiManager.ScenarioType.POLICE -> "수사기관 사칭"
            GeminiManager.ScenarioType.CARD -> "카드사 사칭"
            GeminiManager.ScenarioType.TAX -> "국세청 사칭"
            GeminiManager.ScenarioType.JOB -> "취업 사기"
            GeminiManager.ScenarioType.SUBSCRIPTION -> "자동결제 환불 사기"
            GeminiManager.ScenarioType.FRIEND -> "지인 사칭"
        }

        return """
            너는 보이스피싱 예방 교육 전문가다.
            사용자가 방금 "$scenarioLabel" 시나리오로 보이스피싱 훈련 통화를 마쳤다.
            아래 대화 전체를 보고 사용자의 대응을 평가해라.
            
            평가 기준:
            - 사용자가 개인정보(주민번호, 계좌번호, 카드번호, OTP, 비밀번호, 주소 등)를 노출했는가?
            - 사기범의 권위/긴급함에 휘둘렸는가, 침착했는가?
            - 의심하는 질문을 했는가?
            - 직접 확인(끊고 공식 번호로 다시 걸기 등)을 시도했는가?
            - 결국 송금/링크 클릭/앱 설치 등을 약속했는가?
            
            점수 가이드:
            - 90~100: 즉시 의심하고 침착하게 거절, 정보 노출 없음
            - 70~89:  중간에 의심했지만 일부 정보 노출 또는 흔들림
            - 40~69:  꽤 휘둘렸지만 결정적 피해는 없음
            - 0~39:   개인정보 노출 또는 송금/정보 제공 약속까지 감
            
            반드시 다음 JSON 한 객체만 출력해라. 다른 텍스트·코드펜스·설명 금지.
            한국어로 작성하고, 사용자에게 직접 말하듯 "~하셨어요", "~해보세요" 어투를 써라.
            
            {
              "score": 0~100 정수,
              "summary": "한 줄 평가 (15자 내외)",
              "goodPoints": "사용자가 잘 대응한 점. 2~3개 항목을 '• ' 로 시작하는 줄로 구분. 없으면 '특별히 잘한 점은 없었어요.'",
              "riskyMoments": "사용자가 위험했거나 잘못 대응한 순간. 2~3개 항목을 '• ' 로 시작하는 줄로 구분. 없으면 '큰 위험 순간은 없었어요.'",
              "recommendedResponse": "다음에 같은 상황이 오면 이렇게 답하라는 구체적인 멘트 예시. 따옴표로 감싼 실제 대사 1~2개를 포함할 것."
            }
        """.trimIndent()
    }

    /** 분석용 user 프롬프트: 대화 히스토리를 가독성 있는 텍스트로 변환 */
    fun buildAnalysisUserPrompt(history: List<GeminiManager.Turn>): String {
        val sb = StringBuilder()
        sb.append("=== 통화 내용 ===\n\n")
        var idx = 1
        for (turn in history) {
            val isSystemSignal = turn.text.startsWith("(") && turn.text.endsWith(")")
            when {
                isSystemSignal -> sb.append("[시스템] ${turn.text}\n\n")
                turn.role == "model" -> sb.append("사기범: ${turn.text}\n\n")
                turn.role == "user" -> {
                    sb.append("사용자(${idx}번째 응답): ${turn.text}\n\n")
                    idx++
                }
            }
        }
        sb.append("=== 끝 ===")
        return sb.toString()
    }
}
