package com.example.hellocompose.voice

/**
 * Каталог офлайн-голосов. Модели лежат на GitHub релизов sherpa-onnx и
 * скачиваются по запросу: в APK они не входят.
 *
 * Piper ru — VITS, 22 кГц, лицензия MIT. Один голос ~63 МБ.
 */
data class VoiceModel(
    val id: String,
    val name: String,
    val details: String,
    val url: String,
    val approxMb: Int
) {
    /** Имя голоса, которое видит система и «Друг». */
    val voiceName: String get() = "ru-ru-$id"
}

object VoiceModels {

    private const val BASE =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

    val ALL: List<VoiceModel> = listOf(
        VoiceModel(
            id = "piper-dmitri",
            name = "Дмитрий",
            details = "Мужской · 22 кГц · ~63 МБ",
            url = "$BASE/vits-piper-ru_RU-dmitri-medium.tar.bz2",
            approxMb = 63
        ),
        VoiceModel(
            id = "piper-denis",
            name = "Денис",
            details = "Мужской · 22 кГц · ~63 МБ",
            url = "$BASE/vits-piper-ru_RU-denis-medium.tar.bz2",
            approxMb = 63
        ),
        VoiceModel(
            id = "piper-irina",
            name = "Ирина",
            details = "Женский · 22 кГц · ~63 МБ",
            url = "$BASE/vits-piper-ru_RU-irina-medium.tar.bz2",
            approxMb = 63
        ),
        VoiceModel(
            id = "piper-ruslan",
            name = "Руслан",
            details = "Мужской · 22 кГц · ~63 МБ",
            url = "$BASE/vits-piper-ru_RU-ruslan-medium.tar.bz2",
            approxMb = 63
        )
    )

    fun byId(id: String): VoiceModel? = ALL.firstOrNull { it.id == id }

    fun byVoiceName(voiceName: String): VoiceModel? =
        ALL.firstOrNull { it.voiceName == voiceName }
}
