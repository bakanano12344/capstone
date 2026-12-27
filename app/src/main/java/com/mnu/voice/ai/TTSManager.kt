package com.mnu.voice.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

/**
 * Android TextToSpeech 래퍼.
 *
 * 사용 흐름:
 *   1) val tts = TTSManager(context) { ok -> if (!ok) ... }
 *   2) tts.speak("안녕하세요") { /* 발화 완료 */ }
 *   3) Activity onDestroy 에서 tts.shutdown()
 *
 * 주의:
 *  - TextToSpeech 초기화는 비동기다. ready 콜백 전에 speak 호출하면
 *    내부에서 pendingText 로 큐잉했다가 ready 되면 자동 재생한다.
 *  - 발화 완료 콜백은 메인 스레드가 아닌 TTS 스레드에서 온다 → UI 갱신 시
 *    runOnUiThread 등으로 옮길 것.
 */
class TTSManager(
    context: Context,
    private val onInit: ((Boolean) -> Unit)? = null
) {

    private var tts: TextToSpeech? = null
    @Volatile private var isReady: Boolean = false

    /** ready 전에 speak 가 호출되면 여기에 보관. ready 되는 순간 재생. */
    private var pendingText: String? = null
    private var pendingDone: (() -> Unit)? = null

    /** 발화 단위로 매번 새 ID 발급 */
    private var utteranceCounter: Long = 0L

    /** utteranceId → 완료 콜백 매핑 */
    private val doneCallbacks = mutableMapOf<String, () -> Unit>()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            if (ok) {
                val locResult = tts?.setLanguage(Locale.KOREAN)
                val supported = (locResult != TextToSpeech.LANG_MISSING_DATA &&
                        locResult != TextToSpeech.LANG_NOT_SUPPORTED)
                if (!supported) {
                    Log.w(TAG, "한국어 미지원, 기본 언어로 진행")
                }
                tts?.setOnUtteranceProgressListener(progressListener)
                isReady = true

                // 큐잉돼 있던 발화 있으면 즉시 처리
                pendingText?.let { txt ->
                    val cb = pendingDone
                    pendingText = null
                    pendingDone = null
                    speakInternal(txt, cb)
                }
                onInit?.invoke(true)
            } else {
                Log.e(TAG, "TTS 초기화 실패: $status")
                onInit?.invoke(false)
            }
        }
    }

    /**
     * 텍스트 발화. ready 전이면 1건만 큐잉(가장 마지막 호출이 우선).
     * @param onDone 발화 완료/실패 시 호출. 백그라운드 스레드에서 호출됨에 유의.
     */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        if (!isReady) {
            pendingText = text
            pendingDone = onDone
            return
        }
        speakInternal(text, onDone)
    }

    private fun speakInternal(text: String, onDone: (() -> Unit)?) {
        val id = "utt_${++utteranceCounter}"
        if (onDone != null) doneCallbacks[id] = onDone
        val res = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (res != TextToSpeech.SUCCESS) {
            doneCallbacks.remove(id)
            onDone?.invoke()
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "stop: ${e.message}")
        }
    }

    /** Activity onDestroy 에서 반드시 호출. */
    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "shutdown: ${e.message}")
        }
        tts = null
        isReady = false
        doneCallbacks.clear()
        pendingText = null
        pendingDone = null
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}
        override fun onDone(utteranceId: String?) {
            val cb = utteranceId?.let { doneCallbacks.remove(it) }
            cb?.invoke()
        }
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            val cb = utteranceId?.let { doneCallbacks.remove(it) }
            cb?.invoke()
        }
        override fun onError(utteranceId: String?, errorCode: Int) {
            val cb = utteranceId?.let { doneCallbacks.remove(it) }
            cb?.invoke()
        }
    }

    companion object {
        private const val TAG = "TTSManager"
    }
}
