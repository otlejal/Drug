package com.example.hellocompose.speech

/**
 * Catalogue of selectable speech-recognition models (Vosk, Kaldi format).
 * All URLs are Hugging Face mirrors because alphacephei.com is unreachable
 * from some networks.
 */
data class SpeechModel(
    val id: String,
    val title: String,
    val details: String,
    val url: String,
    val approxMb: Int,
    /** When set, the model is downloaded file-by-file from this base URL instead of an archive. */
    val fileBaseUrl: String? = null,
    val files: List<String> = emptyList()
) {
    val isSevenZip: Boolean get() = url.endsWith(".7z", ignoreCase = true)
    val isFileBased: Boolean get() = fileBaseUrl != null && files.isNotEmpty()
}

object SpeechModels {

    const val DEFAULT_ID = "small-ru-0.22"

    /**
     * Wake word always uses the compact model: it stays in memory 24/7 and must be fast.
     * The selected model is used for the actual query transcription.
     */
    const val WAKE_WORD_MODEL_ID = "small-ru-0.22"

    private const val RU042_BASE =
        "https://huggingface.co/Derur/vosk-models/resolve/main/stt/ru/vosk-model-ru-0.42/"

    /**
     * Only runtime files. rescore/ and rnnlm/ are not used by Vosk and would double the size.
     */
    private val RU042_FILES = listOf(
        "am/final.mdl",
        "am/tree",
        "am/frame_subsampling_factor",
        "conf/mfcc.conf",
        "conf/online.conf",
        "conf/model.conf",
        "conf/ivector_extractor.conf",
        "graph/HCLG.fst",
        "graph/words.txt",
        "graph/num_pdfs",
        "graph/disambig_tid.int",
        "graph/phones.txt",
        "graph/phones/align_lexicon.int",
        "graph/phones/align_lexicon.txt",
        "graph/phones/disambig.int",
        "graph/phones/disambig.txt",
        "graph/phones/optional_silence.csl",
        "graph/phones/optional_silence.int",
        "graph/phones/optional_silence.txt",
        "graph/phones/silence.csl",
        "graph/phones/word_boundary.int",
        "graph/phones/word_boundary.txt",
        "ivector/final.ie",
        "ivector/final.mat",
        "ivector/final.dubm",
        "ivector/splice.conf",
        "ivector/global_cmvn.stats",
        "ivector/online_cmvn.conf"
    )

    val ALL: List<SpeechModel> = listOf(
        SpeechModel(
            id = "small-ru-0.22",
            title = "Русский · компактная",
            details = "44 МБ · быстрая, средняя точность",
            url = "https://huggingface.co/rhasspy/vosk-models/resolve/main/ru/vosk-model-small-ru-0.22.zip",
            approxMb = 44
        ),
        SpeechModel(
            id = "ru-0.42",
            title = "Русский · полная",
            details = "~1,3 ГБ · медленнее, заметно точнее",
            url = "",
            approxMb = 1254,
            fileBaseUrl = RU042_BASE,
            files = RU042_FILES
        )
    )

    fun byId(id: String): SpeechModel = ALL.firstOrNull { it.id == id } ?: ALL.first()
}
