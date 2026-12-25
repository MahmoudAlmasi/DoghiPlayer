package com.doghiplayer.player

import com.doghiplayer.i18n.Translator

/** The words around the microphone, in the languages the DoghiPlayer build is used in; anything else reads English. */
class VoiceWords private constructor(
    val speak: String,
    val prompt: String,
    val playerPrompt: String,
    /** There is no speech service on the device. */
    val missing: String,
    val noOtherSound: String,
    private val nothingForm: (String) -> String,
    private val unclearForm: (String) -> String,
) {
    /** The catalog has nothing by that name. */
    fun nothing(said: String): String = nothingForm(said)

    /** Heard, and no command. */
    fun unclear(said: String): String = unclearForm(said)

    companion object {
        /** What is spoken: Persian, with the English words people mix into it. */
        const val LANGUAGE = "fa-IR"

        val now: VoiceWords get() = of(Translator.messages.tag)

        fun of(tag: String): VoiceWords = when (tag.substringBefore('-').lowercase()) {
            "de" -> German
            "fa" -> Persian
            else -> English
        }

        private val English = VoiceWords(
            speak = "Speak",
            prompt = "Say it in Persian: \u2067«گلادیاتور رو پخش کن»\u2069",
            playerPrompt = "Say it in Persian: \u2067«ده دقیقه برو جلو»\u2069",
            missing = "This device has no speech service. Install “Speech Recognition & Synthesis” by Google and try again.",
            noOtherSound = "This video has no other sound.",
            nothingForm = { "Nothing found for “$it”." },
            unclearForm = { "Not understood: “$it”" },
        )

        private val German = VoiceWords(
            speak = "Sprechen",
            prompt = "Sag es auf Persisch: \u2067«گلادیاتور رو پخش کن»\u2069",
            playerPrompt = "Sag es auf Persisch: \u2067«ده دقیقه برو جلو»\u2069",
            missing = "Auf diesem Gerät fehlt die Spracherkennung. Installiere „Spracherkennung und Sprachsynthese“ von Google und versuch es noch einmal.",
            noOtherSound = "Dieses Video hat keinen anderen Ton.",
            nothingForm = { "Nichts gefunden zu „$it“." },
            unclearForm = { "Nicht verstanden: „$it“" },
        )

        private val Persian = VoiceWords(
            speak = "بگو",
            prompt = "مثلاً بگو: «گلادیاتور رو پخش کن»",
            playerPrompt = "مثلاً بگو: «ده دقیقه برو جلو»",
            missing = "این دستگاه سرویس تشخیص گفتار ندارد. برنامه‌ی «Speech Recognition & Synthesis» گوگل را نصب کن و دوباره امتحان کن.",
            noOtherSound = "این ویدیو صدای دیگری ندارد.",
            nothingForm = { "برای «$it» چیزی پیدا نشد." },
            unclearForm = { "متوجه نشدم: «$it»" },
        )
    }
}
