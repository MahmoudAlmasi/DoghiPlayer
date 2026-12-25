package com.doghiplayer.player

/** What was asked for aloud. */
sealed interface VoiceCommand {
    /** Play the video called [title], or carry on with the one at hand when none is named. */
    data class Play(val title: String? = null) : VoiceCommand
    data object Pause : VoiceCommand

    /** Forward, or back when below zero. */
    data class Jump(val ms: Long) : VoiceCommand
    data class GoTo(val ms: Long) : VoiceCommand
    data object StartOver : VoiceCommand
    data class Volume(val up: Boolean) : VoiceCommand
    data class Mute(val on: Boolean) : VoiceCommand
    data class Subtitles(val on: Boolean) : VoiceCommand

    /** The Persian dub, or the original sound. */
    data class Sound(val dubbed: Boolean) : VoiceCommand
    data object Back : VoiceCommand
    data object Home : VoiceCommand
    data object MyList : VoiceCommand
    data class Find(val title: String) : VoiceCommand

    /** The videos of a kind: [genre] is TMDB's number of it. */
    data class Browse(val genre: Int? = null, val year: Int? = null, val dubbed: Boolean = false) : VoiceCommand
}

/**
 * Reads a sentence the device's speech service wrote down, in Persian first, with the English words
 * people mix into it ("پلی کن", "stop"). Pure, so every sentence can be checked without a microphone.
 *
 * A name can hold any word, so a control is only taken for one when the sentence has nothing in it
 * but words of that control: "صدا را زیاد کن" is the volume, "صدای سکوت را پخش کن" is a name.
 */
object VoiceCommands {

    /** The command in [heard], or null when it is none: then it may be a name by itself ([title]). */
    fun parse(heard: String): VoiceCommand? {
        val words = wordsOf(heard)
        if (words.isEmpty() || words.size > MOST_WORDS) return null
        val bare = words.filterNot { it in FILLERS }
        return control(bare) ?: jump(words) ?: named(words)
    }

    /** What is left of [heard] once the words of asking are taken off its ends; blank when nothing is. */
    fun title(heard: String): String = strip(wordsOf(heard)).first.joinToString(" ")

    // ---- one word of control and nothing else --------------------------------------------------

    private fun control(bare: List<String>): VoiceCommand? {
        fun only(vararg sets: Set<String>) = bare.isNotEmpty() && bare.all { word -> sets.any { word in it } }
        fun has(set: Set<String>) = bare.any { it in set }
        val asking = PLAY + SHOW + AUXILIARY
        return when {
            has(SUBTITLE) && only(SUBTITLE, ON, OFF, LANGUAGE, asking) && (has(ON) || has(OFF) || has(PLAY) || has(SHOW)) ->
                VoiceCommand.Subtitles(on = !has(OFF))
            has(SILENT) && only(SILENT, SOUND, AUXILIARY) -> VoiceCommand.Mute(true)
            has(SOUND) && has(OFF) && only(SOUND, OFF, AUXILIARY) -> VoiceCommand.Mute(true)
            has(SOUND) && has(ON) && only(SOUND, ON, AUXILIARY) -> VoiceCommand.Mute(false)
            has(SOUND) && has(LOUDER) && only(SOUND, LOUDER, LITTLE, AUXILIARY) -> VoiceCommand.Volume(up = true)
            has(SOUND) && has(QUIETER) && only(SOUND, QUIETER, LITTLE, AUXILIARY) -> VoiceCommand.Volume(up = false)
            has(ORIGINAL) && only(ORIGINAL, SOUND, LANGUAGE, asking) -> VoiceCommand.Sound(dubbed = false)
            has(DUB) && only(DUB, SOUND, LANGUAGE, ON, asking) -> VoiceCommand.Sound(dubbed = true)
            has(START) && only(START, asking, setOf("از", "دوباره", "برو", "به", "شروع")) -> VoiceCommand.StartOver
            has(PAUSE) && only(PAUSE, LITTLE, AUXILIARY, setOf("دار", "پخش", "دیگه")) -> VoiceCommand.Pause
            has(MINE) && has(LIST) && only(MINE, LIST, SHOW, AUXILIARY, setOf("برو", "به", "باز")) -> VoiceCommand.MyList
            has(OWN_LIST) && only(OWN_LIST, SHOW, AUXILIARY, setOf("برو", "به", "باز")) -> VoiceCommand.MyList
            has(HOME) && only(HOME, SHOW, AUXILIARY, setOf("برو", "به", "برگرد", "صفحه")) && !(bare.size == 1 && bare[0] == "اصلی") -> VoiceCommand.Home
            has(BACK) && only(BACK, AUXILIARY, setOf("برو", "بیا", "از")) -> VoiceCommand.Back
            else -> null
        }
    }

    // ---- how far -------------------------------------------------------------------------------

    private fun jump(words: List<String>): VoiceCommand? {
        var left = words.filterNot { it in FILLERS && it != "و" }
        var ms = 0L
        var place: Boolean? = null
        val rest = ArrayList<String>()
        while (left.isNotEmpty()) {
            val unit = UNITS[left[0]]
            // "دقیقه چهل": a place in the video. "چهل دقیقه": how far to go.
            if (unit != null && place != false) {
                val (count, taken) = number(left.drop(1)) ?: return null
                ms += count * unit
                place = true
                left = left.drop(1 + taken)
                continue
            }
            val part = PARTS.entries.firstOrNull { left.take(it.key.size) == it.key }
            if (part != null && place != true) {
                ms += part.value
                place = false
                left = left.drop(part.key.size)
                continue
            }
            val counted = number(left)
            val of = counted?.let { left.getOrNull(it.second) }?.let(UNITS::get)
            if (counted != null && of != null && place != true) {
                ms += counted.first * of
                place = false
                left = left.drop(counted.second + 1)
                continue
            }
            rest += left[0]
            left = left.drop(1)
        }
        val moves = rest.filterNot { it == "و" }
        val forward = moves.any { it in FORWARD }
        val back = moves.any { it in BACKWARD }
        if (moves.any { it !in FORWARD && it !in BACKWARD && it !in MOVE && it !in LITTLE && it !in AUXILIARY }) return null
        return when {
            ms > MOST_MS -> null
            place == true -> VoiceCommand.GoTo(ms)
            forward == back -> null
            // "برگرد" alone is the way back out of a page: only with a length is it a jump.
            ms == 0L && back && moves.none { it.startsWith("عقب") || it == "rewind" } -> null
            else -> VoiceCommand.Jump((if (ms > 0L) ms else STEP_MS) * if (forward) 1 else -1)
        }
    }

    /** The number [words] begin with and how many of them it takes: "۲۵", "بیست و پنج", "دو هزار و چهارده". */
    private fun number(words: List<String>): Pair<Long, Int>? {
        words.firstOrNull()?.toLongOrNull()?.let { return if (it in 0..MOST_NUMBER) it to 1 else null }
        var total = 0L
        var part = 0L
        var taken = 0
        var at = 0
        while (at < words.size) {
            val word = words[at]
            if (word == "و" && taken > 0) {
                at++
                continue
            }
            if (word == "هزار") {
                total += (if (part == 0L) 1L else part) * 1000L
                part = 0L
            } else {
                part += NUMBERS[word] ?: break
            }
            at++
            taken = at
        }
        return if (taken == 0) null else (total + part) to taken
    }

    // ---- a name, a kind or a year --------------------------------------------------------------

    private fun named(words: List<String>): VoiceCommand? {
        val (rest, eaten) = strip(words)
        kind(rest, eaten)?.let { return it }
        val name = rest.joinToString(" ")
        return when {
            eaten.any { it in FIND } -> if (name.isEmpty()) null else VoiceCommand.Find(name)
            eaten.any { it in PLAY || it in CARRY_ON } -> VoiceCommand.Play(name.ifEmpty { null })
            else -> null
        }
    }

    private fun kind(rest: List<String>, eaten: Set<String>): VoiceCommand? {
        var genre: Int? = null
        var year: Int? = null
        var left = rest.filterNot { it in PLURAL }
        if (left.isEmpty()) return null
        while (left.isNotEmpty()) {
            val said = (3 downTo 1).firstNotNullOfOrNull { size -> GENRES[left.take(size).joinToString(" ")]?.let { it to size } }
            if (said != null && genre == null) {
                genre = said.first
                left = left.drop(said.second)
                continue
            }
            val counted = number(left)
            if (counted != null && counted.first in 1920..2040 && year == null) {
                year = counted.first.toInt()
                left = left.drop(counted.second)
                continue
            }
            return null
        }
        // A year is a name too ("1917"): only beside "سال" or a kind is it surely a year.
        if (genre == null && "سال" !in eaten) return null
        return VoiceCommand.Browse(genre, year, dubbed = eaten.any { it in DUB })
    }

    /** [words] without the asking at both ends, and which words those were. */
    private fun strip(words: List<String>): Pair<List<String>, Set<String>> {
        val eaten = HashSet<String>()
        var left = words
        while (left.isNotEmpty() && left.first() in FRONT) {
            eaten += left.first()
            left = left.drop(1)
        }
        while (left.isNotEmpty() && (left.last() in END || left.last() in LANGUAGE && left.getOrNull(left.size - 2).let { it in DUB || it in SUBTITLE })) {
            eaten += left.last()
            left = left.dropLast(1)
        }
        // "... سال ۲۰۱۴" and "... سال ۲۰۱۴ را": the word itself says nothing more.
        if ("سال" in left && left.last() != "سال") {
            val at = left.indexOf("سال")
            val counted = number(left.drop(at + 1))
            if (counted != null && at + 1 + counted.second == left.size && counted.first in 1920..2040) {
                eaten += "سال"
                left = left.filterIndexed { index, _ -> index != at }
            }
        }
        return left to eaten
    }

    // ---- words as they are compared ------------------------------------------------------------

    internal fun wordsOf(heard: String): List<String> {
        val plain = StringBuilder()
        for (letter in heard.lowercase()) {
            when (letter) {
                'ي', 'ى', 'ئ' -> plain.append('ی')
                'ك' -> plain.append('ک')
                'أ', 'إ', 'آ', 'ٱ' -> plain.append('ا')
                'ة', 'ۀ' -> plain.append('ه')
                'ؤ' -> plain.append('و')
                in '۰'..'۹' -> plain.append('0' + (letter - '۰'))
                in '٠'..'٩' -> plain.append('0' + (letter - '٠'))
                in '\u064b'..'\u0655', '\u0640', '\u0670' -> Unit
                else -> plain.append(if (letter.isLetterOrDigit()) letter else ' ')
            }
        }
        val spaced = plain.toString()
            .replace(Regex("(\\d)([\u0600-\u06ff])"), "$1 $2")
            .replace(Regex("([\u0600-\u06ff])(\\d)"), "$1 $2")
        val words = spaced.split(' ').filter { it.isNotEmpty() }
        // The words that are written both as one and as two.
        val joined = ArrayList<String>()
        for (word in words) {
            val pair = joined.lastOrNull()?.let { JOINED["$it $word"] }
            if (pair != null) joined[joined.lastIndex] = pair else joined += word
        }
        return joined
    }

    /** A sentence longer than this is talk in the room, not a command. */
    private const val MOST_WORDS = 16
    private const val MOST_NUMBER = 9_999L
    private const val MOST_MS = 12 * 3_600_000L

    /** "برو جلو" with no length said. */
    const val STEP_MS = 30_000L

    private val JOINED = mapOf(
        "زیر نویس" to "زیرنویس", "زیر نویسو" to "زیرنویس", "نگه دار" to "نگهدار", "می خوام" to "میخوام", "می خواهم" to "میخواهم",
        "بی صدا" to "بیصدا", "جست و" to "جستو", "جستو جو" to "جستجو", "جستو جوی" to "جستجو", "وای سا" to "وایسا", "وای ستا" to "وایستا",
        "عقب تر" to "عقبتر", "جلو تر" to "جلوتر", "پخش کن" to "پخش", "پلی کن" to "پلی",
    )

    private val FILLERS = setOf("رو", "را", "و", "کن", "کنید", "بکن", "لطفا", "لطفن", "فیلم", "فیلمو", "فیلمه", "فیلمرو", "ویدیو", "ویدئو", "برام", "واسم", "برای", "من", "خب", "حالا", "the", "please", "movie", "film", "a")
    private val AUXILIARY = setOf("بده", "بشه", "شو", "شه", "باشه", "بیار", "تو", "روی", "کردن", "it", "to", "خواهش", "میکنم")
    private val PLAY = setOf("پخش", "پلی", "پلیر", "play", "بذار", "بزار", "بگذار", "بزن", "شروع", "ببینم", "ببینیم", "اجرا")
    private val SHOW = setOf("نشون", "نشان", "بده", "show", "بیار", "میخوام", "میخواهم")
    private val FIND = setOf("جستجو", "جستجوی", "سرچ", "search", "پیدا", "بگرد", "دنبال", "find")
    private val CARRY_ON = setOf("ادامه", "resume", "continue")

    private val SUBTITLE = setOf("زیرنویس", "زیرنویسو", "زیرنویسها", "زیرنویسهارو", "زیرنویسش", "subtitle", "subtitles", "ساب")
    private val LANGUAGE = setOf("فارسی", "پارسی", "ایرانی", "persian", "farsi")
    private val ON = setOf("روشن", "فعال", "وصل", "on", "باز")
    private val OFF = setOf("خاموش", "قطع", "بردار", "حذف", "غیرفعال", "ببند", "off", "نباشه", "نمیخوام", "نده")
    private val SOUND = setOf("صدا", "صدای", "صداش", "صداشو", "صدارو", "صداو", "صداتو", "ولوم", "volume", "sound")
    private val SILENT = setOf("بیصدا", "ساکت", "mute", "میوت", "سایلنت")
    private val LOUDER = setOf("زیاد", "زیادتر", "بلند", "بلندتر", "بالا", "بالاتر", "بیشتر", "ببر", "up", "louder")
    private val QUIETER = setOf("کم", "کمتر", "پایین", "پایینتر", "اروم", "ارومتر", "ارام", "ارامتر", "یواش", "بیار", "down", "quieter")
    private val LITTLE = setOf("یه", "یک", "یکم", "کمی", "یکمی", "ذره", "خیلی", "دیگه", "کم", "لحظه")
    private val DUB = setOf("دوبله", "دوبلش", "دوبلشو", "dubbed", "dub")
    private val ORIGINAL = setOf("اصلی", "original")
    private val PAUSE = setOf("نگهدار", "نگه", "وایسا", "وایستا", "وایسه", "بایست", "ایست", "استاپ", "استوپ", "استپ", "stop", "پاز", "پاوز", "pause", "مکث", "توقف", "متوقف", "صبر")
    private val START = setOf("اول", "ابتدا", "اولش", "beginning")
    private val MINE = setOf("من", "خودم", "علاقه", "مندی", "my")
    private val LIST = setOf("لیست", "list")
    private val OWN_LIST = setOf("لیستم", "لیستمو", "لیست")
    private val HOME = setOf("خانه", "خونه", "اصلی", "home")
    private val BACK = setOf("برگرد", "بازگشت", "خارج", "خروج", "بیرون", "ببند", "back", "exit", "close")

    private val FORWARD = setOf("جلو", "جلوتر", "forward")
    private val BACKWARD = setOf("عقب", "عقبتر", "برگرد", "برگردون", "rewind", "backward")
    private val MOVE = setOf("برو", "ببر", "بزن", "بپر", "بیا", "به", "تا", "از", "go", "seconds")
    private val UNITS = mapOf(
        "ثانیه" to 1_000L, "دقیقه" to 60_000L, "دیقه" to 60_000L, "دقه" to 60_000L, "ساعت" to 3_600_000L,
        "second" to 1_000L, "seconds" to 1_000L, "minute" to 60_000L, "minutes" to 60_000L, "hour" to 3_600_000L,
    )
    private val PARTS = mapOf(
        listOf("نیم", "ساعت") to 1_800_000L, listOf("نیم", "دقیقه") to 30_000L, listOf("یه", "ربع") to 900_000L, listOf("یک", "ربع") to 900_000L, listOf("ربع", "ساعت") to 900_000L,
    )
    private val NUMBERS = mapOf(
        "یک" to 1L, "یه" to 1L, "دو" to 2L, "سه" to 3L, "چهار" to 4L, "چار" to 4L, "پنج" to 5L, "شش" to 6L, "شیش" to 6L, "هفت" to 7L, "هشت" to 8L, "نه" to 9L,
        "ده" to 10L, "یازده" to 11L, "دوازده" to 12L, "سیزده" to 13L, "چهارده" to 14L, "پانزده" to 15L, "پونزده" to 15L, "شانزده" to 16L, "شونزده" to 16L,
        "هفده" to 17L, "هیفده" to 17L, "هجده" to 18L, "هیجده" to 18L, "نوزده" to 19L, "بیست" to 20L, "سی" to 30L, "چهل" to 40L, "پنجاه" to 50L,
        "شصت" to 60L, "هفتاد" to 70L, "هشتاد" to 80L, "نود" to 90L, "صد" to 100L, "دویست" to 200L, "سیصد" to 300L, "نهصد" to 900L,
    )

    /** What stands beside a kind without changing it. */
    private val PLURAL = setOf("فیلم", "ها", "های", "هایی", "هارو", "یه", "یک", "چند", "تا", "خوب", "بهترین", "جدید", "جدیدترین")
    private val GENRES = mapOf(
        "اکشن" to 28, "ماجراجویی" to 12, "ماجرایی" to 12, "انیمیشن" to 16, "کارتون" to 16, "کارتونی" to 16, "کمدی" to 35, "خنده دار" to 35, "طنز" to 35,
        "جنایی" to 80, "پلیسی" to 80, "مستند" to 99, "درام" to 18, "خانوادگی" to 10751, "فانتزی" to 14, "تاریخی" to 36, "ترسناک" to 27, "وحشتناک" to 27,
        "موزیکال" to 10402, "معمایی" to 9648, "رازالود" to 9648, "عاشقانه" to 10749, "رمانتیک" to 10749, "علمی تخیلی" to 878, "تخیلی" to 878,
        "هیجان انگیز" to 53, "هیجانی" to 53, "دلهره اور" to 53, "جنگی" to 10752, "وسترن" to 37, "action" to 28, "comedy" to 35, "horror" to 27, "romantic" to 10749,
    )

    private val FRONT = PLAY + FIND + CARRY_ON + SHOW + setOf("رو", "را", "کن", "لطفا", "خب", "حالا", "فیلم", "فیلمو", "سینمایی", "ویدیو", "ویدئو", "برام", "واسم", "the", "movie", "film", "please", "me")
    private val END = PLAY + FIND + SHOW + CARRY_ON + DUB + SUBTITLE + AUXILIARY +
        setOf("رو", "را", "کن", "کنید", "بکن", "لطفا", "لطفن", "برام", "واسم", "با", "ها", "های", "فیلم", "please")
}
