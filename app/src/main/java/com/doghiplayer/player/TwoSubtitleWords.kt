package com.doghiplayer.player

import com.doghiplayer.i18n.Translator

/** The words of the two subtitles and of the other voice, in the languages the DoghiPlayer build is used in; anything else reads English. */
class TwoSubtitleWords private constructor(
    val heading: String,
    private val findForm: (String, String) -> String,
    val findDetail: String,
    val languages: String,
    private val pairForm: (String, String) -> String,
    val asSecond: String,
    val swap: String,
    val earlier: String,
    val later: String,
    val off: String,
    val every: String,
    val searching: String,
    val both: String,
    private val onlyForm: (String) -> String,
    val none: String,
    val noSearch: String,
    val unreadable: String,
    val persianVoice: String,
    val originalVoice: String,
    val voiceDetail: String,
    val noAnswer: String,
    private val anotherForm: (String) -> String,
    val fitListening: String,
    val fitDone: String,
    val fitDoubtful: String,
    val dub: String,
    val dubDetail: String,
    private val dubFirstForm: (Int) -> String,
    val dubStarting: String,
    val dubOn: String,
    private val dubFetchingForm: (Int) -> String,
    val dubNoSubtitle: String,
    val dubFetchFailed: String,
    val dubFailed: String,
) {
    fun another(language: String): String = anotherForm(language)

    fun dubFirst(megabytes: Int): String = dubFirstForm(megabytes)

    fun dubFetching(percent: Int): String = dubFetchingForm(percent)

    fun find(first: String, second: String): String = findForm(first, second)

    fun pair(first: String, second: String): String = pairForm(first, second)

    fun only(language: String): String = onlyForm(language)

    companion object {
        val now: TwoSubtitleWords get() = of(Translator.messages.tag)

        fun of(tag: String): TwoSubtitleWords = when (tag.substringBefore('-').lowercase()) {
            "de" -> German
            "fa" -> Persian
            else -> English
        }

        private val English = TwoSubtitleWords(
            heading = "Two subtitles", findForm = { a, b -> "Find $a and $b" }, findDetail = "Shows both at once",
            languages = "Languages", pairForm = { a, b -> "$a + $b" }, asSecond = "Show as second subtitle", swap = "Swap places",
            earlier = "Both earlier", later = "Both later", off = "Turn both off", every = "For every video",
            searching = "Looking for two subtitles", both = "Two subtitles on", onlyForm = { "Only $it was found" },
            none = "No subtitles found for this video", noSearch = "This build has no subtitle search", unreadable = "This subtitle file could not be read",
            persianVoice = "Persian dub", originalVoice = "Original sound", voiceDetail = "Another file of this video, from the same moment",
            noAnswer = "The subtitle service did not answer", anotherForm = { "Another $it subtitle" },
            fitListening = "Listening to the video to match their timing", fitDone = "The subtitles match the video's sound", fitDoubtful = "These do not match the video's sound",
            dub = "Persian voice (artificial)", dubDetail = "Reads the Persian subtitle over the original sound",
            dubFirstForm = { "The first time fetches $it MB" }, dubStarting = "Getting the Persian voice ready", dubOn = "Persian voice on",
            dubFetchingForm = { "Fetching the Persian voice: $it%" }, dubNoSubtitle = "No Persian subtitle was found to read",
            dubFetchFailed = "The Persian voice could not be fetched", dubFailed = "The Persian voice does not run on this device",
        )

        private val German = TwoSubtitleWords(
            heading = "Zwei Untertitel", findForm = { a, b -> "$a und $b suchen" }, findDetail = "Zeigt beide gleichzeitig",
            languages = "Sprachen", pairForm = { a, b -> "$a + $b" }, asSecond = "Als zweiten Untertitel zeigen", swap = "Plätze tauschen",
            earlier = "Beide früher", later = "Beide später", off = "Beide aus", every = "Bei jedem Video",
            searching = "Zwei Untertitel werden gesucht", both = "Zwei Untertitel an", onlyForm = { "Nur $it wurde gefunden" },
            none = "Keine Untertitel für dieses Video gefunden", noSearch = "Diese Version hat keine Untertitelsuche", unreadable = "Diese Untertiteldatei ist nicht lesbar",
            persianVoice = "Persisch synchronisiert", originalVoice = "Originalton", voiceDetail = "Andere Datei dieses Videos, ab derselben Stelle",
            noAnswer = "Der Untertiteldienst hat nicht geantwortet", anotherForm = { "Anderer Untertitel: $it" },
            fitListening = "Hört zu, um die Zeiten anzupassen", fitDone = "Die Untertitel passen zum Ton des Videos", fitDoubtful = "Diese passen nicht zum Ton des Videos",
            dub = "Persische Stimme (künstlich)", dubDetail = "Liest den persischen Untertitel über dem Originalton vor",
            dubFirstForm = { "Beim ersten Mal werden $it MB geladen" }, dubStarting = "Persische Stimme wird vorbereitet", dubOn = "Persische Stimme an",
            dubFetchingForm = { "Persische Stimme wird geladen: $it %" }, dubNoSubtitle = "Kein persischer Untertitel zum Vorlesen gefunden",
            dubFetchFailed = "Die persische Stimme konnte nicht geladen werden", dubFailed = "Die persische Stimme läuft auf diesem Gerät nicht",
        )

        private val Persian = TwoSubtitleWords(
            heading = "دو زیرنویس", findForm = { a, b -> "پیدا کردن $a و $b" }, findDetail = "هر دو با هم نشان داده می‌شوند",
            languages = "زبان‌ها", pairForm = { a, b -> "$a + $b" }, asSecond = "نمایش به‌عنوان زیرنویس دوم", swap = "عوض کردن جای دو زیرنویس",
            earlier = "زیرنویس‌ها زودتر", later = "زیرنویس‌ها دیرتر", off = "خاموش کردن زیرنویس‌ها", every = "برای همه‌ی ویدئوها",
            searching = "در حال پیدا کردن دو زیرنویس", both = "دو زیرنویس روشن شد", onlyForm = { "فقط $it پیدا شد" },
            none = "برای این ویدئو زیرنویسی پیدا نشد", noSearch = "این نسخه جستجوی زیرنویس ندارد", unreadable = "این فایل زیرنویس خوانده نشد",
            persianVoice = "دوبله‌ی فارسی", originalVoice = "صدای اصلی", voiceDetail = "فایل دیگری از همین ویدئو، از همین لحظه",
            noAnswer = "سرویس زیرنویس جواب نداد", anotherForm = { "زیرنویس $it دیگر" },
            fitListening = "برای هماهنگی به صدای ویدئو گوش می‌دهد", fitDone = "زیرنویس با صدای ویدئو هماهنگ شد", fitDoubtful = "این زیرنویس با صدای ویدئو نمی‌خورد",
            dub = "صدای فارسی هوشمند", dubDetail = "زیرنویس فارسی را روی صدای اصلی می‌خواند",
            dubFirstForm = { "بار اول $it مگابایت دانلود می‌شود" }, dubStarting = "صدای فارسی آماده می‌شود", dubOn = "صدای فارسی روشن شد",
            dubFetchingForm = { "دانلود صدای فارسی: $it٪" }, dubNoSubtitle = "زیرنویس فارسی برای خواندن پیدا نشد",
            dubFetchFailed = "صدای فارسی دانلود نشد", dubFailed = "صدای فارسی روی این دستگاه اجرا نمی‌شود",
        )
    }
}
