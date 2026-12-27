package com.doghiplayer.catalog

import java.util.Locale

/** The catalog's own words, in the three languages this build is used in; anything else reads English. */
class CatalogWords(
    val tag: String,
    val home: String,
    val films: String,
    val search: String,
    val searchHint: String,
    val settings: String,
    val downloads: String,
    val play: String,
    val details: String,
    val trailer: String,
    val back: String,
    val continueWatching: String,
    val newest: String,
    val similar: String,
    val cast: String,
    val director: String,
    val versions: String,
    val genre: String,
    val genres: String,
    val year: String,
    val country: String,
    val quality: String,
    val audio: String,
    val sort: String,
    val all: String,
    val clear: String,
    val sortNewest: String,
    val sortRating: String,
    val sortYear: String,
    val sortTitle: String,
    val nothing: String,
    val failed: String,
    val retry: String,
    val noVideo: String,
    val gone: String,
    val opening: String,
    val untitled: String,
    val myList: String,
    val addList: String,
    val inList: String,
    val listEmpty: String,
    val seen: String,
    val markSeen: String,
    val resume: String,
    val download: String,
    val downloaded: String,
    val noDownload: String,
    val allFilms: String,
    val info: String,
    val dubShort: String,
    val subShort: String,
    val update: String,
    private val leftForm: (String) -> String,
    private val boxOfficeForm: (Int) -> String,
    private val loadingForm: (Int) -> String,
    private val minutes: String,
    private val hours: String,
    private val dub: String,
    private val sub: String,
    private val decadeForm: (String) -> String,
    private val countForm: (Int) -> String,
) {
    private val locale: Locale get() = Locale.forLanguageTag(tag)

    fun title(movie: Movie): String = if (movie.nameless) untitled else movie.title

    fun runtime(min: Int): String = if (min < 60) "$min $minutes" else "${min / 60} $hours ${min % 60} $minutes"

    /** "1 h 12 min left". */
    fun left(ms: Long): String = leftForm(runtime((ms / 60_000L).toInt().coerceAtLeast(1)))

    /** The ten films that earned most in [year]. */
    fun boxOffice(year: Int): String = boxOfficeForm(year)

    fun loading(percent: Int): String = loadingForm(percent)

    /** "15 Dec 2026" of "2026-12-15". */
    fun day(iso: String): String = runCatching {
        val (year, month, day) = iso.split('-').map(String::toInt)
        val date = java.util.GregorianCalendar(year, month - 1, day).apply { isLenient = false }.time
        java.text.SimpleDateFormat("d MMM yyyy", locale).format(date)
    }.getOrDefault(iso)

    fun decade(key: String): String = decadeForm(key)

    fun count(films: Int): String = countForm(films)

    fun country(code: String): String = runCatching { Locale.Builder().setRegion(code).build().getDisplayCountry(locale) }.getOrNull()?.ifBlank { null } ?: code

    fun audio(key: String): String = when (key) {
        "fa_dub" -> dub
        "fa_sub" -> sub
        else -> key
    }

    fun sort(by: MovieSort): String = when (by) {
        MovieSort.Newest -> sortNewest
        MovieSort.Rating -> sortRating
        MovieSort.Year -> sortYear
        MovieSort.Title -> sortTitle
    }

    companion object {
        fun of(tag: String): CatalogWords = when (tag.substringBefore('-').lowercase()) {
            "de" -> German
            "fa" -> Persian
            else -> English
        }

        /** The language the catalog is asked in: it has German and English texts. */
        fun catalogLanguage(tag: String): String = if (tag.substringBefore('-').equals("de", ignoreCase = true)) "de" else "en"

        private val English = CatalogWords(
            tag = "en", home = "Home", films = "Films", search = "Search", searchHint = "Title, actor or director",
            settings = "Settings", downloads = "Downloads", play = "Play", details = "Details", trailer = "Trailer", back = "Back",
            continueWatching = "Continue watching", newest = "Newest releases worldwide", similar = "Similar films",
            cast = "Cast", director = "Director", versions = "Versions", genre = "Genre", genres = "Genres", year = "Year", country = "Country",
            quality = "Quality", audio = "Audio", sort = "Sort", all = "All", clear = "Clear filters",
            sortNewest = "Recently added", sortRating = "Best rated", sortYear = "Year", sortTitle = "Title A to Z",
            nothing = "No film matches. Try fewer filters.", failed = "The catalog could not be reached. Check your connection.",
            retry = "Try again", noVideo = "This film has no video in the channel yet.", gone = "This film was removed from the channel.", opening = "Opening…", untitled = "Unknown film",
            myList = "My list", addList = "Add to my list", inList = "In my list", listEmpty = "Your list is empty. Press + on a film to keep it here.", seen = "Watched", markSeen = "Mark as watched", resume = "Resume", download = "Download", downloaded = "Downloaded", noDownload = "This film cannot be downloaded.", allFilms = "All films", info = "Info",
            dubShort = "FA", subShort = "FA SUB", update = "Update",
            leftForm = { "$it left" }, boxOfficeForm = { "Box office top 10 of $it" }, loadingForm = { "Downloading $it%" },
            minutes = "min", hours = "h", dub = "Persian dub", sub = "Persian subtitles",
            decadeForm = { if (it == "classic") "Classics" else it }, countForm = { if (it == 1) "1 film" else "$it films" },
        )

        private val German = CatalogWords(
            tag = "de", home = "Start", films = "Filme", search = "Suche", searchHint = "Titel, Schauspieler oder Regie",
            settings = "Einstellungen", downloads = "Downloads", play = "Abspielen", details = "Details", trailer = "Trailer", back = "Zurück",
            continueWatching = "Weiterschauen", newest = "Weltweit neu erschienen", similar = "Ähnliche Filme",
            cast = "Besetzung", director = "Regie", versions = "Versionen", genre = "Genre", genres = "Genres", year = "Jahr", country = "Land",
            quality = "Qualität", audio = "Ton", sort = "Sortieren", all = "Alle", clear = "Filter löschen",
            sortNewest = "Neu hinzugefügt", sortRating = "Beste Bewertung", sortYear = "Jahr", sortTitle = "Titel A bis Z",
            nothing = "Kein Film passt dazu. Versuch es mit weniger Filtern.", failed = "Der Katalog ist nicht erreichbar. Prüfe deine Verbindung.",
            retry = "Erneut versuchen", noVideo = "Für diesen Film gibt es noch kein Video im Kanal.", gone = "Dieser Film wurde aus dem Kanal entfernt.", opening = "Wird geöffnet…", untitled = "Unbekannter Film",
            myList = "Meine Liste", addList = "Zur Liste hinzufügen", inList = "In meiner Liste", listEmpty = "Deine Liste ist leer. Drück bei einem Film auf +, um ihn hier zu merken.", seen = "Gesehen", markSeen = "Als gesehen markieren", resume = "Fortsetzen", download = "Herunterladen", downloaded = "Heruntergeladen", noDownload = "Dieser Film kann nicht heruntergeladen werden.", allFilms = "Alle Filme", info = "Info",
            dubShort = "FA", subShort = "FA UT", update = "Aktualisieren",
            leftForm = { "noch $it" }, boxOfficeForm = { "Kino-Top-10 von $it" }, loadingForm = { "Lädt $it %" },
            minutes = "Min.", hours = "Std.", dub = "Persisch synchronisiert", sub = "Persische Untertitel",
            decadeForm = { if (it == "classic") "Klassiker" else it.removeSuffix("s") + "er" }, countForm = { if (it == 1) "1 Film" else "$it Filme" },
        )

        private val Persian = CatalogWords(
            tag = "fa", home = "خانه", films = "فیلم‌ها", search = "جستجو", searchHint = "نام فیلم، بازیگر یا کارگردان",
            settings = "تنظیمات", downloads = "دانلودها", play = "پخش", details = "جزئیات", trailer = "تریلر", back = "بازگشت",
            continueWatching = "ادامه‌ی تماشا", newest = "تازه‌ترین فیلم‌های دنیا", similar = "فیلم‌های مشابه",
            cast = "بازیگران", director = "کارگردان", versions = "نسخه‌ها", genre = "ژانر", genres = "ژانرها", year = "سال", country = "کشور",
            quality = "کیفیت", audio = "صدا", sort = "مرتب‌سازی", all = "همه", clear = "پاک کردن فیلترها",
            sortNewest = "تازه اضافه‌شده", sortRating = "بهترین امتیاز", sortYear = "سال", sortTitle = "نام فیلم",
            nothing = "فیلمی پیدا نشد. فیلترها را کمتر کنید.", failed = "کاتالوگ در دسترس نیست. اتصال اینترنت را بررسی کنید.",
            retry = "تلاش دوباره", noVideo = "این فیلم هنوز ویدئویی در کانال ندارد.", gone = "این فیلم از کانال حذف شده است.", opening = "در حال باز کردن…", untitled = "فیلم ناشناس",
            myList = "لیست من", addList = "افزودن به لیست من", inList = "در لیست من", listEmpty = "لیست شما خالی است. روی فیلم‌ها دکمه‌ی + را بزنید تا اینجا بمانند.", seen = "دیده‌شده", markSeen = "علامت دیده‌شده", resume = "ادامه", download = "دانلود", downloaded = "دانلود شده", noDownload = "این فیلم قابل دانلود نیست.", allFilms = "همه‌ی فیلم‌ها", info = "اطلاعات",
            dubShort = "دوبله", subShort = "زیرنویس", update = "به‌روزرسانی",
            leftForm = { "$it مانده" }, boxOfficeForm = { "ده فیلم پرفروش سینما، $it" }, loadingForm = { "در حال دانلود $it٪" },
            minutes = "دقیقه", hours = "ساعت و", dub = "دوبله‌ی فارسی", sub = "زیرنویس فارسی",
            decadeForm = { if (it == "classic") "کلاسیک" else "دهه‌ی " + it.removeSuffix("s") }, countForm = { "$it فیلم" },
        )
    }
}
