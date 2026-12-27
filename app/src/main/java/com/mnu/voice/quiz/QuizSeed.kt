package com.mnu.voice.quiz

import com.mnu.voice.data.dao.QuizDao
import com.mnu.voice.data.entity.Quiz
import com.mnu.voice.data.entity.QuizOption

/**
 * 퀴즈 초기 시드 데이터.
 *
 * VoiceApp.onCreate() 에서 DB가 비어있을 때 1회 호출되어
 * Quiz / Quiz_Option 테이블에 31문제 + 보기를 삽입한다.
 * QuizPlayActivity 는 이 중 무작위 10문제를 뽑아 출제한다.
 *
 * - Quiz.quizId는 autoGenerate라 0으로 두고 DB가 채움.
 * - QuizOption.quizId는 위에서 받은 quizId로 채워서 insert.
 * - 정답 위치(answer)는 0..3 인덱스로 적어두고, 그 위치만 isCorrect=true.
 *   (정답 위치는 보기마다 0~3으로 고르게 분산되어 있다.)
 */
object QuizSeed {

    /** 한 문제 시드 정의. options 길이는 4, answer는 정답의 0-based 인덱스. */
    private data class SeedQuiz(
        val question: String,
        val options: List<String>,
        val answer: Int,
        val explanation: String
    )

    private val seeds: List<SeedQuiz> = listOf(
        SeedQuiz(
            question = "경찰이나 검찰이 전화로 요구할 수 있는 것은?",
            options = listOf(
                "위의 어떤 것도 요구하지 않음",
                "계좌 비밀번호",
                "OTP 번호",
                "보안카드 번호"
            ),
            answer = 0,
            explanation = "실제 수사기관·금융기관은 전화로 계좌 비밀번호·OTP·보안카드 번호를 요구하지 않습니다."
        ),
        SeedQuiz(
            question = "다음 중 보이스피싱 의심 신호로 가장 적절한 것은?",
            options = listOf(
                "지인이 평소 번호로 안부 전화",
                "전화로 '안전계좌'로 이체하라고 요구",
                "택배 도착 안내 문자",
                "친구가 카카오톡으로 약속 시간 변경"
            ),
            answer = 1,
            explanation = "수사기관이나 금융기관이 전화로 '안전계좌' 이체를 요구하면 보이스피싱입니다. 정상 기관은 전화로 자금 이체를 지시하지 않습니다."
        ),
        SeedQuiz(
            question = "자녀를 사칭한 메시지로 송금을 요구받았을 때 가장 먼저 해야 할 행동은?",
            options = listOf(
                "요구하는 금액을 우선 송금",
                "메시지에 적힌 새 번호로 회신",
                "자녀의 평소 번호로 직접 전화하여 확인",
                "메시지의 링크를 눌러 본인 인증"
            ),
            answer = 2,
            explanation = "메신저 피싱은 자녀 폰이 고장 났다며 새 번호로 접근합니다. 반드시 평소 번호로 직접 확인하세요."
        ),
        SeedQuiz(
            question = "다음 중 보이스피싱 피해 발생 시 즉시 해야 할 행동이 아닌 것은?",
            options = listOf(
                "112(경찰) 또는 1332(금감원) 신고",
                "송금 은행에 지급정지 요청",
                "거래내역 캡처 등 증거 보존",
                "사기범이 알려준 '안전계좌'로 추가 이체"
            ),
            answer = 3,
            explanation = "'안전계좌'는 존재하지 않는 개념이며 추가 이체는 피해를 키웁니다."
        ),
        SeedQuiz(
            question = "저금리 대출을 미끼로 한 보이스피싱의 공통점은?",
            options = listOf(
                "수수료·보증금·신용등급 상향 비용을 먼저 요구",
                "신청 서류를 우편으로 보냄",
                "본인이 직접 영업점 방문을 요구",
                "정부 인증 절차를 안내"
            ),
            answer = 0,
            explanation = "정식 금융기관은 대출 실행 전에 어떠한 명목의 선입금도 요구하지 않습니다."
        ),
        SeedQuiz(
            question = "보이스피싱범이 '본인 명의 계좌가 범죄에 연루되었다'며 접근하는 경우 옳은 대응은?",
            options = listOf(
                "지시에 따라 자금을 옮긴다",
                "전화를 끊고 해당 기관 대표번호로 직접 확인",
                "상대방이 알려준 인터넷 주소로 접속",
                "원격제어 앱을 설치한다"
            ),
            answer = 1,
            explanation = "전화는 발신번호를 위조할 수 있으므로, 반드시 끊고 직접 대표번호로 전화해 확인해야 합니다."
        ),
        SeedQuiz(
            question = "다음 중 '메신저 피싱'의 전형적인 패턴은?",
            options = listOf(
                "ARS로 카드 결제 안내",
                "은행 앱 푸시 알림",
                "카톡으로 '폰이 고장났다'며 새 번호 안내 후 송금 요구",
                "택배 부재중 SMS"
            ),
            answer = 2,
            explanation = "메신저 피싱은 가족·지인을 사칭해 새 번호로 접근하고, 결제·송금을 요구합니다."
        ),
        SeedQuiz(
            question = "보이스피싱에 사용되는 '원격제어 앱'의 위험성으로 옳은 것은?",
            options = listOf(
                "휴대폰 속도가 빨라진다",
                "데이터 사용량이 줄어든다",
                "배터리만 빠르게 소모된다",
                "사기범이 화면과 입력을 모두 볼 수 있어 계좌 정보가 노출된다"
            ),
            answer = 3,
            explanation = "원격제어 앱은 통화·은행 앱 화면을 사기범이 그대로 볼 수 있게 합니다. 절대 설치하면 안 됩니다."
        ),
        SeedQuiz(
            question = "다음 중 보이스피싱범이 전화로 자주 사용하는 말은?",
            options = listOf(
                "위의 모든 표현",
                "안전계좌로 이체",
                "수사 협조 위해 자금 보호 조치",
                "본인 명의 도용 후 자금 동결"
            ),
            answer = 0,
            explanation = "표현 자체보다, 전화로 이런 말과 함께 자금 이체·개인정보를 요구하면 보이스피싱입니다. 끊고 공식 번호로 확인하세요."
        ),
        SeedQuiz(
            question = "가족·지인이 송금을 요청할 때 안전하게 확인하는 방법은?",
            options = listOf(
                "메시지로 다시 한 번 확인",
                "본인이 알고 있는 평소 번호로 직접 통화",
                "송금부터 하고 나중에 확인",
                "메시지에 적힌 계좌주 이름이 가족명이면 즉시 송금"
            ),
            answer = 1,
            explanation = "메시지·SNS만으로 확인하면 사기범 계정·번호일 수 있습니다. 반드시 평소 번호로 직접 통화하세요."
        ),
        SeedQuiz(
            question = "검찰·경찰을 사칭한 전화에서 가장 흔히 쓰는 협박은?",
            options = listOf(
                "통신요금이 연체되었다",
                "택배가 반송되었다",
                "당신 명의가 범죄에 연루되어 체포영장이 발부됐다",
                "포인트가 소멸 예정이다"
            ),
            answer = 2,
            explanation = "전화로 체포영장 발부를 통보하며 송금·계좌이체를 요구하면 보이스피싱입니다. 실제 수사는 전화로 자금 이체를 요구하지 않습니다."
        ),
        SeedQuiz(
            question = "'금융감독원 직원'이라며 전화가 왔을 때 옳은 대응은?",
            options = listOf(
                "안내에 따라 자금을 이체한다",
                "알려준 링크로 접속해 본인인증한다",
                "계좌 비밀번호를 알려준다",
                "전화를 끊고 금감원 대표번호 1332로 직접 확인한다"
            ),
            answer = 3,
            explanation = "금감원은 전화로 자금 이체나 개인정보를 요구하지 않습니다. 1332로 직접 확인하세요."
        ),
        SeedQuiz(
            question = "보이스피싱범이 '전화를 끊지 말라'고 계속 요구하는 이유는?",
            options = listOf(
                "피해자가 가족·은행·경찰에 확인하지 못하게 고립시키려고",
                "통화 품질을 확인하려고",
                "요금을 아끼려고",
                "녹음을 하려고"
            ),
            answer = 0,
            explanation = "끊지 못하게 하는 것은 피해자를 고립시켜 판단을 흐리려는 전형적 수법입니다."
        ),
        SeedQuiz(
            question = "악성 앱(원격제어 앱) 설치를 유도당했을 때 옳은 행동은?",
            options = listOf(
                "설치 후 안내를 따른다",
                "설치하지 않고 즉시 통화를 끊는다",
                "설치만 하고 실행은 안 한다",
                "가족 폰에 대신 설치한다"
            ),
            answer = 1,
            explanation = "원격제어 앱은 화면·입력을 모두 노출시켜 계좌가 털릴 수 있습니다. 설치 자체를 거부하세요."
        ),
        SeedQuiz(
            question = "다음 중 실제 금융기관이 절대 하지 않는 것은?",
            options = listOf(
                "앱 푸시로 거래 알림 발송",
                "영업점에서 신분증 확인",
                "전화로 'OTP·보안카드 전체 번호'를 불러달라고 요구",
                "공식 홈페이지 공지"
            ),
            answer = 2,
            explanation = "금융기관은 전화로 OTP·보안카드 전체 번호를 요구하지 않습니다. 요구하면 100% 사기입니다."
        ),
        SeedQuiz(
            question = "납치·협박 빙자 전화('자녀를 데리고 있다')를 받았을 때 가장 먼저 할 일은?",
            options = listOf(
                "요구한 돈을 즉시 보낸다",
                "시키는 대로 은행으로 간다",
                "통화를 계속 이어간다",
                "침착하게 다른 전화로 자녀의 안전을 직접 확인한다"
            ),
            answer = 3,
            explanation = "대부분 실제 납치가 아닌 협박입니다. 다른 기기로 자녀 안전을 즉시 확인하는 것이 우선입니다."
        ),
        SeedQuiz(
            question = "'대출 승인을 위해 기존 대출을 먼저 상환하라'는 요구의 정체는?",
            options = listOf(
                "대출 사기(상환금을 가로채는 수법)",
                "정상적인 대출 절차",
                "신용점수 상승 방법",
                "정부 지원 절차"
            ),
            answer = 0,
            explanation = "기존 대출 상환을 핑계로 돈을 가로채는 전형적 대출 사기입니다. 정상 대출엔 없는 절차입니다."
        ),
        SeedQuiz(
            question = "발신번호가 '02-검찰청 번호'로 떠도 안심하면 안 되는 이유는?",
            options = listOf(
                "검찰청은 전화를 안 하니까",
                "발신번호는 얼마든지 조작(변작)될 수 있으니까",
                "검찰청 번호는 항상 010이라서",
                "국제전화만 위험해서"
            ),
            answer = 1,
            explanation = "발신번호 변작으로 공공기관 번호처럼 보이게 할 수 있습니다. 번호만 믿지 말고 직접 확인하세요."
        ),
        SeedQuiz(
            question = "이미 사기범 계좌로 돈을 보냈다면 가장 빠른 조치는?",
            options = listOf(
                "하루 기다려본다",
                "사기범에게 돌려달라고 한다",
                "즉시 송금 은행 콜센터·112에 지급정지를 요청한다",
                "추가로 더 보내본다"
            ),
            answer = 2,
            explanation = "골든타임이 중요합니다. 즉시 지급정지를 신청하면 인출 전 자금을 묶을 수 있습니다."
        ),
        SeedQuiz(
            question = "다음 중 보이스피싱 예방에 가장 도움이 되는 습관은?",
            options = listOf(
                "모르는 번호도 일단 받아 안내를 따른다",
                "급하다고 하면 빨리 처리한다",
                "링크는 확인차 눌러본다",
                "전화로 돈·개인정보 요구는 일단 끊고 직접 확인한다"
            ),
            answer = 3,
            explanation = "'전화로 돈/정보 요구 → 끊고 직접 확인'을 습관화하면 대부분의 피싱을 막을 수 있습니다."
        ),
        SeedQuiz(
            question = "'환급금이 있으니 ATM/앱에서 조작하라'는 안내의 실체는?",
            options = listOf(
                "피해자가 직접 이체하게 만드는 사기(환급 빙자형)",
                "정상 환급 절차",
                "세금 정산 방법",
                "포인트 적립"
            ),
            answer = 0,
            explanation = "기관이 전화로 ATM 조작을 지시하며 송금을 유도하면 사기입니다. 환급 빙자형은 피해자가 스스로 이체하게 만듭니다."
        ),
        SeedQuiz(
            question = "보이스피싱에서 '안전계좌'라는 말이 나오면?",
            options = listOf(
                "안전하니 이체해도 된다",
                "실존하지 않는 용어이며 100% 사기다",
                "은행이 만든 보호 계좌다",
                "정부 공식 계좌다"
            ),
            answer = 1,
            explanation = "'안전계좌'는 어떤 기관도 쓰지 않는 용어입니다. 들리는 순간 사기로 판단하세요."
        ),
        SeedQuiz(
            question = "다음 중 문자(스미싱) 피싱의 전형적 형태가 아닌 것은?",
            options = listOf(
                "'택배 주소 오류' 링크 클릭 유도",
                "'교통 범칙금 조회' 링크",
                "은행 공식 앱의 정상 거래 푸시",
                "'건강검진 결과 확인' 링크"
            ),
            answer = 2,
            explanation = "스미싱은 클릭을 유도하는 링크가 핵심입니다. 공식 앱의 정상 푸시는 링크 클릭을 요구하지 않습니다."
        ),
        SeedQuiz(
            question = "전화로 '지금 즉시 처리 안 하면 큰 불이익'이라며 재촉하는 이유는?",
            options = listOf(
                "정말 급한 일이라서",
                "통화료를 아끼려고",
                "친절해서",
                "피해자가 생각하거나 확인할 시간을 주지 않으려고"
            ),
            answer = 3,
            explanation = "긴박감 조성은 판단력을 마비시키는 수법입니다. 급할수록 끊고 천천히 확인하세요."
        ),
        SeedQuiz(
            question = "고령의 부모님을 보이스피싱에서 보호하는 방법으로 가장 적절한 것은?",
            options = listOf(
                "'전화로 돈·계좌 요구는 무조건 자녀에게 먼저 알리기'를 약속한다",
                "모든 전화를 대신 받아준다",
                "스마트폰을 없앤다",
                "은행 거래를 못 하게 한다"
            ),
            answer = 0,
            explanation = "사전에 '의심되면 먼저 가족에게 확인'을 약속해두면 충동적 송금을 크게 줄일 수 있습니다."
        ),
        SeedQuiz(
            question = "보이스피싱범이 카드 비밀번호·CVC를 묻는 경우 옳은 대응은?",
            options = listOf(
                "정확히 알려준다",
                "어떤 경우에도 알려주지 않고 끊는다",
                "앞자리만 알려준다",
                "문자로 보낸다"
            ),
            answer = 1,
            explanation = "카드 비밀번호·CVC는 어떤 정상 기관도 전화로 묻지 않습니다. 절대 알려주면 안 됩니다."
        ),
        SeedQuiz(
            question = "'수사 기밀이니 가족에게도 말하지 말라'는 요구의 목적은?",
            options = listOf(
                "정말 기밀이라서",
                "피해자를 보호하려고",
                "주변의 확인·만류를 차단해 사기를 이어가려고",
                "법적 절차라서"
            ),
            answer = 2,
            explanation = "'비밀 유지' 요구는 주변 도움을 끊으려는 신호입니다. 오히려 즉시 가족·경찰에 알리세요."
        ),
        SeedQuiz(
            question = "다음 중 보이스피싱 신고·상담 번호로 옳은 것은?",
            options = listOf(
                "114",
                "119",
                "120",
                "경찰 112, 금융감독원 1332"
            ),
            answer = 3,
            explanation = "보이스피싱은 경찰 112, 금융감독원 1332로 신고·상담할 수 있습니다."
        ),
        SeedQuiz(
            question = "출처를 모르는 앱 설치 파일(APK)을 문자로 받았을 때 옳은 행동은?",
            options = listOf(
                "설치하지 않고 삭제한다",
                "바로 설치해 확인한다",
                "가족에게 전달한다",
                "압축을 풀어본다"
            ),
            answer = 0,
            explanation = "출처 불명 APK는 악성 앱일 수 있습니다. 설치하지 말고 바로 삭제하세요."
        ),
        SeedQuiz(
            question = "보이스피싱을 당하지 않기 위한 핵심 원칙을 한 문장으로 고르면?",
            options = listOf(
                "전화 상대를 일단 믿는다",
                "전화로 돈·개인정보를 요구하면 끊고, 공식 번호로 직접 확인한다",
                "빠르게 시키는 대로 한다",
                "링크는 일단 눌러본다"
            ),
            answer = 1,
            explanation = "'끊고, 직접, 공식 번호로 확인'이 모든 보이스피싱 예방의 기본 원칙입니다."
        ),
        SeedQuiz(
            question = "가족 목소리로 급하게 송금을 요청하는 전화를 받았을 때 가장 올바른 행동은?",
            options = listOf(
                "목소리가 맞으니 바로 송금한다",
                "상대방이 알려준 번호로 다시 통화한다",
                "통화를 끊고 가족의 기존 번호로 직접 확인한다",
                "계좌 잔액부터 확인한다"
            ),
            answer = 2,
            explanation = "AI 음성합성(딥보이스)으로 가족 목소리를 흉내낼 수 있습니다. 목소리만 믿지 말고 기존 연락처로 직접 확인하세요."
        )
    )

    /**
     * Quiz 와 Quiz_Option 테이블에 시드 데이터를 모두 삽입한다.
     * 호출 전에 Quiz 테이블이 비어있는지 검사하는 책임은 호출자(VoiceApp)에 있다.
     */
    suspend fun insertAll(dao: QuizDao) {
        for (seed in seeds) {
            val quizId = dao.insertQuiz(
                Quiz(
                    question = seed.question,
                    explanation = seed.explanation
                )
            )
            val options = seed.options.mapIndexed { idx, content ->
                QuizOption(
                    quizId = quizId,
                    content = content,
                    isCorrect = (idx == seed.answer),
                    optionOrder = idx + 1
                )
            }
            dao.insertOptions(options)
        }
        android.util.Log.e(
            "QUIZ",
            "seed finished"
        )
    }
}