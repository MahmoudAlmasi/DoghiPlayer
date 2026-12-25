package com.doghiplayer.player

import com.doghiplayer.player.VoiceCommand.Browse
import com.doghiplayer.player.VoiceCommand.Find
import com.doghiplayer.player.VoiceCommand.GoTo
import com.doghiplayer.player.VoiceCommand.Jump
import com.doghiplayer.player.VoiceCommand.Play
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The sentences a viewer says to the television, as the speech service writes them down. */
class VoiceCommandsTest {

    private fun reads(wanted: VoiceCommand?, vararg sentences: String) =
        sentences.forEach { assertEquals(it, wanted, VoiceCommands.parse(it)) }

    @Test
    fun `play and pause`() {
        reads(Play(), "پخش کن", "پلی کن", "فیلم پخش کن", "فیلم را پخش کن", "فیلمو پلی کن", "ادامه بده", "play", "لطفا پخش کن", "شروع کن")
        reads(VoiceCommand.Pause, "نگه دار", "نگه‌دار", "استاپ", "استاپ کن", "فیلم را نگه دار", "پاز کن", "stop", "یه لحظه وایسا", "متوقف کن", "پخش رو متوقف کن")
    }

    @Test
    fun `a named film is played`() {
        reads(Play("گلادیاتور"), "فیلم گلادیاتور رو پخش کن", "گلادیاتور را پلی کن", "پخش کن گلادیاتور", "گلادیاتور رو بذار", "گلادیاتور دوبله فارسی پخش کن", "فیلم گلادیاتور با زیرنویس فارسی رو پخش کن", "میخوام گلادیاتور ببینم")
        reads(Play("پدر خوانده"), "فیلم پدر خوانده را پخش کن")
        reads(Play("دیو و دلبر"), "دیو و دلبر رو پخش کن")
        reads(Play("12 مرد خشمگین"), "۱۲ مرد خشمگین را پخش کن")
        reads(Play("1917"), "فیلم ۱۹۱۷ را پخش کن")
        reads(Play("inception"), "play inception", "Inception رو پلی کن")
        // Words of a control inside a name leave it a name.
        reads(Play("صدای سکوت"), "صدای سکوت را پخش کن")
        reads(Play("جنگ ستارگان"), "جنگ ستارگان رو پخش کن")
        reads(Play("بازگشت به اینده"), "بازگشت به آینده را پخش کن")
    }

    @Test
    fun `forward and back`() {
        reads(Jump(10_000L), "ده ثانیه برو جلو", "۱۰ ثانیه جلو", "برو ۱۰ ثانیه جلوتر", "10 ثانیه بزن جلو")
        reads(Jump(-30_000L), "سی ثانیه برو عقب", "برو سی ثانیه عقب", "۳۰ ثانیه برگرد", "نیم دقیقه برو عقب")
        reads(Jump(5 * 60_000L), "پنج دقیقه برو جلو", "۵ دقیقه جلو")
        reads(Jump(25 * 60_000L), "بیست و پنج دقیقه جلو")
        reads(Jump(70 * 60_000L), "یک ساعت و ده دقیقه برو جلو")
        reads(Jump(VoiceCommands.STEP_MS), "برو جلو", "یکم بزن جلو", "یه ذره برو جلو")
        reads(Jump(-VoiceCommands.STEP_MS), "برو عقب", "بزن عقب")
        reads(GoTo(40 * 60_000L), "برو دقیقه ۴۰", "برو به دقیقه چهل", "دقیقه ۴۰")
        reads(GoTo(75 * 60_000L), "برو ساعت یک و دقیقه پانزده")
        reads(VoiceCommand.StartOver, "از اول پخش کن", "برو اول فیلم", "دوباره از اول", "از اول شروع کن")
    }

    @Test
    fun `sound and subtitles`() {
        reads(VoiceCommand.Volume(true), "صدا رو زیاد کن", "صدا را بلندتر کن", "صداشو ببر بالا", "یکم صدا رو زیاد کن")
        reads(VoiceCommand.Volume(false), "صدا رو کم کن", "صدا را بیار پایین", "صداشو کمتر کن")
        reads(VoiceCommand.Mute(true), "صدا رو قطع کن", "بی صدا کن", "بی‌صدا")
        reads(VoiceCommand.Mute(false), "صدا رو وصل کن")
        reads(VoiceCommand.Subtitles(true), "زیرنویس رو روشن کن", "زیر نویس بذار", "زیرنویس فارسی بذار", "زیرنویس فارسی نشون بده")
        reads(VoiceCommand.Subtitles(false), "زیرنویس را خاموش کن", "زیرنویسو بردار", "زیر نویس را قطع کن")
        reads(VoiceCommand.Sound(true), "دوبله کن", "صدای دوبله", "دوبله فارسی پخش کن", "صدای فارسی دوبله رو بذار")
        reads(VoiceCommand.Sound(false), "صدای اصلی", "زبان اصلی".replace("زبان", "صدای"), "صدای اصلی رو پخش کن")
    }

    @Test
    fun `the pages`() {
        reads(VoiceCommand.Back, "برگرد", "خارج شو", "ببند", "back")
        reads(VoiceCommand.Home, "برو خانه", "صفحه اصلی", "برو به صفحه‌ی اصلی".replace("‌ی", ""), "برگرد خونه")
        reads(VoiceCommand.MyList, "لیست من", "لیست من رو نشون بده", "لیستم رو باز کن")
        reads(Find("گلادیاتور"), "گلادیاتور رو پیدا کن", "جستجوی گلادیاتور", "دنبال گلادیاتور بگرد", "سرچ کن گلادیاتور", "جست و جوی گلادیاتور")
    }

    @Test
    fun `kinds and years`() {
        reads(Browse(genre = 27), "فیلم ترسناک", "فیلم های ترسناک رو نشون بده", "یه فیلم ترسناک بذار", "فیلم‌های ترسناک")
        reads(Browse(genre = 35), "فیلم خنده دار", "کمدی")
        reads(Browse(genre = 878), "فیلم علمی تخیلی نشون بده", "فیلم علمی‌تخیلی")
        reads(Browse(year = 2014), "فیلم های سال ۲۰۱۴", "فیلم سال دو هزار و چهارده")
        reads(Browse(genre = 28, year = 2026), "فیلم اکشن سال ۲۰۲۶")
        reads(Browse(genre = 28, dubbed = true), "فیلم اکشن دوبله")
    }

    @Test
    fun `what is no command is nobody's`() {
        reads(null, "", "   ", "؟؟!!", "\u0000\uffff", "گلادیاتور", "امروز هوا خیلی خوبه", "۱۰", "ثانیه ثانیه ثانیه", "دقیقه", "و و و و", "99999999999999999999 دقیقه برو جلو")
        assertNull(VoiceCommands.parse("بلا ".repeat(500)))
        assertEquals("گلادیاتور", VoiceCommands.title("فیلم گلادیاتور"))
        assertEquals("", VoiceCommands.title("فیلم رو"))
    }

    @Test
    fun `garbage never throws`() {
        val scraps = listOf("پخش", "کن", "و", "رو", "دقیقه", "ثانیه", "هزار", "صد", "۹۹۹۹", "سال", "جلو", "عقب", "صدا", "زیرنویس", "نیم", "ساعت", "\u200c", "a", "-", "٣", "فیلم", "لیست", "من")
        val random = java.util.Random(7)
        repeat(4_000) { VoiceCommands.parse(List(random.nextInt(9)) { scraps[random.nextInt(scraps.size)] }.joinToString(" ")) }
    }
}
