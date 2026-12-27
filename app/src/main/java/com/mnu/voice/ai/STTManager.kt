package com.mnu.voice.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Android 내장 SpeechRecognizer 래퍼.
 *
 * 사용 흐름:
 *   1) val stt = STTManager(context)
 *   2) stt.setListener(...)
 *   3) RECORD_AUDIO 권한 확보 후 stt.startListening()
 *   4) onResult / onPartial 콜백 처리
 *   5) Activity onDestroy 에서 stt.destroy()
 *
 * 주의:
 *  - SpeechRecognizer.createSpeechRecognizer 는 메인 스레드에서 호출해야 한다.
 *  - 기기에 인식 엔진이 없으면(isRecognitionAvailable=false) 즉시 onError 호출.
 */
class STTManager(private val context: Context) {

    interface Listener {
        /** 부분 인식 결과 (사용자가 말하는 중) */
        fun onPartial(text: String) {}

        /** 최종 인식 결과 */
        fun onResult(text: String)

        /** 입력 시작 (마이크 활성화 등 UI 표시용) */
        fun onReadyForSpeech() {}

        /** 입력 종료 */
        fun onEndOfSpeech() {}

        /** 오류. code 는 SpeechRecognizer.ERROR_* 상수. */
        fun onError(code: Int, message: String)
    }

    private var recognizer: SpeechRecognizer? = null
    private var listener: Listener? = null
    private var isListening: Boolean = false

    fun setListener(l: Listener) { this.listener = l }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * 한국어 음성 인식 시작.
     * @return true 면 정상 시작. false 면 권한 없음 / 인식기 없음 등.
     */
    fun startListening(): Boolean {
        if (!hasPermission()) {
            listener?.onError(ERROR_NO_PERMISSION, "RECORD_AUDIO 권한 필요")
            return false
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener?.onError(ERROR_NOT_AVAILABLE, "음성 인식을 사용할 수 없는 기기")
            return false
        }
        if (isListening) return true

        // 매 호출마다 새 인스턴스를 만드는 게 안정적이지 않다 → 재사용
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
                it.setRecognitionListener(internalListener)
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        return try {
            recognizer?.startListening(intent)
            isListening = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "startListening 실패: ${e.message}")
            listener?.onError(ERROR_START_FAILED, e.message ?: "start failed")
            isListening = false
            false
        }
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
        } catch (e: Exception) {
            Log.w(TAG, "stopListening: ${e.message}")
        }
        isListening = false
    }

    fun cancel() {
        try {
            recognizer?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "cancel: ${e.message}")
        }
        isListening = false
    }

    /** Activity onDestroy 에서 반드시 호출. */
    fun destroy() {
        try {
            recognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "destroy: ${e.message}")
        }
        recognizer = null
        isListening = false
        listener = null
    }

    private val internalListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            listener?.onReadyForSpeech()
        }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            isListening = false
            listener?.onEndOfSpeech()
        }
        override fun onError(error: Int) {
            isListening = false
            listener?.onError(error, mapErrorToMessage(error))
        }
        override fun onResults(results: Bundle?) {
            isListening = false
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = list?.firstOrNull().orEmpty()
            listener?.onResult(text)
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = list?.firstOrNull().orEmpty()
            if (text.isNotEmpty()) listener?.onPartial(text)
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun mapErrorToMessage(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "오디오 오류"
        SpeechRecognizer.ERROR_CLIENT -> "클라이언트 오류"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "권한 부족"
        SpeechRecognizer.ERROR_NETWORK -> "네트워크 오류"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "네트워크 타임아웃"
        SpeechRecognizer.ERROR_NO_MATCH -> "인식 결과 없음"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "인식기 사용 중"
        SpeechRecognizer.ERROR_SERVER -> "서버 오류"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "음성 입력 시간 초과"
        else -> "알 수 없는 오류 ($code)"
    }

    companion object {
        private const val TAG = "STTManager"

        /** 권한 없음 — 시스템 코드와 안 겹치게 음수로. */
        const val ERROR_NO_PERMISSION = -1
        /** 기기에 인식 엔진 없음 */
        const val ERROR_NOT_AVAILABLE = -2
        /** startListening 호출 자체가 실패 */
        const val ERROR_START_FAILED = -3
    }
}
