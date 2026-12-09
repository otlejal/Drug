package com.example.hellocompose.speech

/**
 * Адаптивный детектор речи (VAD) по энергии сигнала.
 *
 * В отличие от простого порога RMS, VAD сам оценивает шумовой пол: тишина в
 * комнате, вентилятор или улица дают разный уровень. Порог начала речи
 * привязан к шумовому полу, а не к абсолютному числу, поэтому тихая речь не
 * теряется, а фоновый шум не считается речью.
 *
 * Гистерезис (два порога) и короткое удержание (hangover) не дают речи
 * дёргаться на паузах между словами. Чистый Kotlin — покрывается JVM-тестами.
 *
 * Это энергетический VAD без нейросетей: он не различает речь и громкий
 * неречевой шум (ТВ, музыка). Для нейросетевого VAD (Silero/WebRTC) интерфейс
 * [feed] остаётся тем же.
 */
class VoiceActivityDetector(
    /** Во сколько раз речь громче шумового пола, чтобы начать сегмент. */
    private val startFactor: Double = 2.5,
    /** Во сколько раз тише речи должен стать сигнал, чтобы закончить сегмент. */
    private val stopFactor: Double = 1.5,
    /** Сколько тишины пережить внутри речи, прежде чем закрыть сегмент. */
    private val hangoverMs: Long = 300L,
    initialFloor: Double = 150.0,
    private val minFloor: Double = 50.0
) {
    var noiseFloor: Double = initialFloor
        private set

    var isSpeech: Boolean = false
        private set

    private var silenceMs = 0L

    /** Скармливает уровень (RMS) одного чанка. Возвращает «сейчас идёт речь». */
    fun feed(level: Double, chunkMs: Long): Boolean {
        val startThreshold = maxOf(noiseFloor * startFactor, minFloor)
        val stopThreshold = maxOf(noiseFloor * stopFactor, minFloor * 0.6)

        if (isSpeech) {
            if (level < stopThreshold) {
                silenceMs += chunkMs
                if (silenceMs >= hangoverMs) isSpeech = false
            } else {
                silenceMs = 0
            }
        } else if (level > startThreshold) {
            isSpeech = true
            silenceMs = 0
        }

        // Шумовой пол учим только на тишине: речь не должна задирать порог.
        if (!isSpeech) adapt(level)
        return isSpeech
    }

    fun reset() {
        isSpeech = false
        silenceMs = 0
    }

    private fun adapt(level: Double) {
        val alpha = if (level < noiseFloor) 0.10 else 0.004
        noiseFloor = (noiseFloor + alpha * (level - noiseFloor)).coerceAtLeast(minFloor)
    }
}
