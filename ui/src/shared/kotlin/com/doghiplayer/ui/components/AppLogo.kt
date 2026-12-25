package com.doghiplayer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doghiplayer.ui.theme.Tone

/**
 * The app's mark: a dog on a blue tile. The Android app draws the photo its launcher icon is made
 * of ([picture]); [Mark] is the same dog as a flat drawing, for the places that have no Android
 * resources.
 */
object AppLogo {

    /** The picture drawn in place of [Mark], set once at start-up; null draws [Mark]. */
    @kotlin.concurrent.Volatile
    var picture: (@Composable () -> Painter)? = null

    /** What the app draws as its tile: [picture] when it has one, else [Mark]. */
    @Composable
    fun painter(): Painter = picture?.invoke() ?: rememberVectorPainter(Mark)

    val Mark: ImageVector by lazy {
        ImageVector.Builder(
            name = "AppLogo",
            defaultWidth = 192.dp,
            defaultHeight = 192.dp,
            viewportWidth = 1024f,
            viewportHeight = 1024f,
        ).apply {
            addPath(PathParser().parsePathString(TILE).toNodes(), fill = SolidColor(Color(GROUND)))
            // Even odd: the eyes, the nose and the mouth are openings in the head.
            addPath(PathParser().parsePathString(DOG).toNodes(), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.White))
        }.build()
    }

    /** The blue behind the dog, as in the launcher icon. */
    const val GROUND = 0xFF2AABEE

    private const val TILE =
        "M512,0 C830,0 926,16 968,58 C1008,98 1024,194 1024,512 C1024,830 1008,926 968,968 C926,1008 830,1024 512,1024 " +
            "C194,1024 98,1008 58,968 C16,926 0,830 0,512 C0,194 16,98 58,58 C98,16 194,0 512,0 Z"

    /** Traced from the launcher's one colour icon (drawable-nodpi/doghi_monochrome.webp). */
    private const val DOG =
            "M460.1,152 C453,153.3 458.9,185.8 451.6,189.4 C444.3,193.1 425.1,174.8 416.5,174 C407.9,173.2 408.9,180.2 399.9,184.8 " +
            "C390.9,189.4 375.2,198.4 362.5,201.4 C349.7,204.4 336.5,201.1 323.5,202.9 C310.5,204.7 297.2,208.5 284.5,212.2 " +
            "C271.9,215.9 260.2,222.4 247.5,225.3 C234.8,228.2 217.5,223.6 208.5,229.6 C199.5,235.5 191.4,249.5 193.5,261.2 " +
            "C195.5,272.9 217.2,287.6 220.9,299.8 C224.5,311.9 217.2,322.2 215.5,334.1 C213.7,346.1 211,358.8 210.5,371.5 " +
            "C209.9,384.3 209.3,397.9 212.4,410.9 C215.5,424 226.4,436.9 229,449.9 C231.5,462.9 227.9,475.9 227.8,488.8 " +
            "C227.8,501.8 226.6,514.8 228.6,527.8 C230.6,540.8 236.2,553.8 239.8,566.8 C243.4,579.8 248.1,592.8 250.2,605.8 " +
            "C252.3,618.8 250.4,631.7 252.1,644.7 C253.9,657.7 258.2,670.7 260.6,683.7 C263.1,696.7 262,709.7 266.8,722.7 " +
            "C271.6,735.6 283,750.5 289.6,761.3 C296.1,772 297.1,781.2 306.1,787.1 C315.2,793 331.7,790.6 344,796.8 C356.2,802.9 " +
            "370.4,818.9 379.5,823.8 C388.5,828.7 388.8,822.7 398.4,826.1 C407.9,829.5 424,841.3 437,844.2 C449.9,847.2 465.4,842.5 " +
            "475.9,843.8 C486.5,845.2 497,847.8 500.2,852.3 C503.5,856.8 491.4,871 495.6,870.8 C499.8,870.7 515.5,855.6 525.7,851.5 " +
            "C535.9,847.5 545.2,848 557,846.5 C568.7,845.1 583.1,846.7 595.9,842.7 C608.8,838.6 621.4,828.4 634.1,822.2 " +
            "C646.9,816.1 660.3,811 672.3,805.6 C684.3,800.2 696.6,799 706.3,789.8 C716,780.6 724.3,763.5 730.6,750.5 C736.8,737.4 " +
            "739.1,724.5 743.7,711.5 C748.3,698.5 755,685.5 758,672.5 C761,659.5 760.1,646.5 761.8,633.5 C763.6,620.6 763.4,607.3 " +
            "768.4,595 C773.4,582.6 787.8,571.9 791.5,559.5 C795.3,547 792.8,533.5 791.2,520.5 C789.6,507.5 780.4,493.6 781.9,481.5 " +
            "C783.4,469.4 796.4,460 800,447.9 C803.7,435.9 802.5,422 803.9,409 C805.2,396 803.7,383 808.1,370 C812.6,357 " +
            "826.9,344.1 830.5,331 C834.2,318 833.6,304.7 830.1,291.7 C826.7,278.6 818.5,264.9 809.7,252.7 C800.9,240.6 789.2,228.6 " +
            "777.3,218.8 C765.4,208.9 751.3,202.4 738.3,193.7 C725.3,184.9 712.3,173 699.3,166.3 C686.3,159.6 673.4,155.4 " +
            "660.4,153.5 C647.4,151.7 634.4,150.5 621.4,155.1 C608.4,159.7 595.4,171.1 582.4,180.9 C569.4,190.8 556.4,204.5 " +
            "543.4,214.1 C530.5,223.7 513.9,237.3 504.5,238.4 C495.1,239.5 488.8,230.1 487.1,220.7 C485.4,211.2 498.9,193.2 " +
            "494.4,181.7 C489.9,170.3 467.2,150.7 460.1,152 Z M519.5,535.5 C524,535.3 528.3,535.9 532.6,536.7 C537,537.5 " +
            "541.3,538.6 545.8,540.6 C550.2,542.5 555.2,544.8 559.3,548.3 C563.3,551.7 567.7,557 570.1,561.4 C572.5,565.8 " +
            "573.4,570.5 573.5,574.9 C573.7,579.3 573.1,583.6 571.2,588 C569.4,592.4 566.1,597.4 562.4,601.1 C558.6,604.9 " +
            "553.3,608.1 548.8,610.4 C544.4,612.7 539.1,612.6 535.7,615 C532.3,617.5 529.6,621.2 528.4,625.1 C527.2,628.9 " +
            "528.3,633.8 528.4,638.2 C528.5,642.5 526.9,647 528.8,651.3 C530.6,655.6 535.6,661.8 539.6,664 C543.6,666.3 548.3,666.1 " +
            "552.7,664.8 C557.1,663.5 563.4,655.9 566.2,656.3 C569,656.7 570.8,663.6 569.3,667.1 C567.8,670.6 561.3,675.2 557,677.1 " +
            "C552.6,679.1 547.9,679.4 543.4,678.7 C539,678 534.7,674.4 530.3,672.9 C526,671.4 521.6,668.6 517.2,669.4 C512.8,670.3 " +
            "508.5,676.4 504.1,677.9 C499.7,679.4 495,679.5 490.6,678.3 C486.1,677.1 480.3,674.3 477.5,671 C474.6,667.6 472.1,659.7 " +
            "473.6,658.2 C475.2,656.8 482.4,660.8 486.7,662.1 C491.1,663.4 495.5,667 499.8,666 C504.2,664.9 509.9,659.8 512.6,655.9 " +
            "C515.2,652.1 515.2,647.2 515.7,642.8 C516.2,638.4 516.1,634.1 515.7,629.7 C515.3,625.3 515.9,619.4 513.4,616.6 " +
            "C510.8,613.7 504.7,614.6 500.2,612.7 C495.8,610.8 490.9,608.7 486.7,605.4 C482.5,602.1 477.9,597.3 475.2,593 " +
            "C472.4,588.8 470.6,584.3 470.1,579.9 C469.6,575.5 470.5,570.8 472.1,566.4 C473.6,562 475.9,557.2 479.4,553.3 " +
            "C482.9,549.4 488.5,545.4 492.9,542.9 C497.3,540.4 501.6,539.5 506,538.2 C510.5,537 515.1,535.8 519.5,535.5 Z " +
            "M412.6,454.9 C417.1,454.1 421.4,454 425.8,455.3 C430.1,456.6 435.2,459.2 438.9,462.6 C442.6,466 446.3,471.4 " +
            "448.1,475.7 C450,480.1 450.4,484.5 450.1,488.8 C449.7,493.2 448.7,497.8 446.2,502 C443.7,506.1 439.1,511 435,513.9 " +
            "C431,516.8 426.3,518.6 421.9,519.3 C417.5,520 413.2,519.6 408.8,518.2 C404.4,516.8 399.4,514.2 395.7,510.8 " +
            "C391.9,507.5 388.2,502.4 386.4,498.1 C384.6,493.8 384.5,489.4 384.9,485 C385.2,480.6 386,476.1 388.3,471.9 " +
            "C390.7,467.7 395.1,462.7 399.1,459.9 C403.2,457.1 408.2,455.7 412.6,454.9 Z M615.6,446.4 C620,445.9 624.3,446.3 " +
            "628.7,447.9 C633.1,449.6 638.3,452.5 641.8,456.1 C645.4,459.6 648.3,464.8 649.9,469.2 C651.6,473.5 652.3,477.9 " +
            "651.9,482.3 C651.4,486.7 649.9,491.3 647.2,495.4 C644.5,499.5 639.8,504.3 635.7,507 C631.5,509.6 626.9,510.7 " +
            "622.5,511.2 C618.2,511.7 613.8,511.5 609.4,510.1 C605.1,508.6 599.9,505.8 596.3,502.4 C592.7,498.9 589.4,493.6 " +
            "587.8,489.2 C586.2,484.9 586.2,480.5 586.7,476.1 C587.1,471.7 587.9,467.2 590.5,463 C593.1,458.8 597.9,453.8 602.1,451 " +
            "C606.3,448.3 611.2,446.9 615.6,446.4 Z"
}

/**
 * A word set beside the logo where this build is a preview: "Beta" in the browser build, nothing
 * in the apps. Each place that draws the logo draws [BrandBadge] beside it.
 */
val LocalBrandBadge = staticCompositionLocalOf<String?> { null }

/** [LocalBrandBadge] as a small outlined label in the accent, or nothing when the build has none. */
@Composable
fun BrandBadge(modifier: Modifier = Modifier) {
    val text = LocalBrandBadge.current ?: return
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = Tone.accent,
        maxLines = 1,
        modifier = modifier
            .border(1.dp, Tone.accent.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** The app's name beside its mark. A brand, never translated. */
val BRAND_NAME: String = com.doghiplayer.i18n.Brand.NAME

/**
 * How large a [BrandLockup] is drawn: the mark's side, the name's type to go with it, and the
 * room between them. [Small] for bars and corners, [Medium] for sign in, the lock and setup,
 * [Large] for About and the start-up loader, [Desktop] for the computer's Home corner.
 */
class BrandSize(val mark: Dp, val name: TextUnit, val gap: Dp) {
    companion object {
        val Small = BrandSize(26.dp, 18.sp, 10.dp)
        val Medium = BrandSize(44.dp, 26.sp, 14.dp)
        val Large = BrandSize(64.dp, 36.sp, 18.dp)

        /**
         * The desktop's corner lockup over Home: a step above [Small] (which read smaller than the
         * row headings on a computer screen, 2026-11-01) and well under the 40 dp, 28 sp it was
         * drawn at, which was too big (HX60), most of all at 150% and 200% scale where a small
         * window has few dp to give.
         */
        val Desktop = BrandSize(32.dp, 22.sp, 12.dp)
    }
}

/** Whether a [BrandLockup] sets the name beside the mark, under it, or whichever fits. */
enum class BrandLayout { Auto, Row, Stacked }

/**
 * The mark and the name "DoghiPlayer" together, so whoever is looking knows which app this is
 * (user, 2026-10-22): side by side when the row fits in the width given, otherwise the name
 * centred under the mark. [BrandBadge] ("Beta" in the browser) follows the name, under it when
 * even that line has no room. The name is never cut short.
 *
 * Read out once, as the name: the mark is the name's picture. [mark] replaces the drawn mark
 * (the start-up loader's [LogoMark]); it gets the side to draw at. [color] is the name's, for a
 * lockup over a picture ([com.doghiplayer.ui.theme.Tone.onArt]).
 */
@Composable
fun BrandLockup(
    modifier: Modifier = Modifier,
    size: BrandSize = BrandSize.Small,
    layout: BrandLayout = BrandLayout.Auto,
    color: Color = com.doghiplayer.ui.theme.Tone.text,
    badge: Boolean = true,
    mark: (@Composable (Dp) -> Unit)? = null,
) {
    val badgeText = if (badge) LocalBrandBadge.current else null
    Layout(
        contents = listOf(
            {
                if (mark != null) {
                    mark(size.mark)
                } else {
                    Image(
                        AppLogo.painter(),
                        contentDescription = null,
                        modifier = Modifier.size(size.mark).clip(LogoSquircleShape),
                    )
                }
            },
            {
                Text(
                    BRAND_NAME,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = size.name,
                        lineHeight = size.name * 1.2f,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                )
            },
            { if (badge) BrandBadge() },
        ),
        modifier = modifier.clearAndSetSemantics {
            contentDescription = listOfNotNull(BRAND_NAME, badgeText).joinToString(" ")
        },
    ) { (markM, nameM, badgeM), constraints ->
        // Measured at their own widths: the name never wraps or shortens.
        val loose = Constraints()
        val markP = markM.single().measure(loose)
        val nameP = nameM.single().measure(loose)
        val badgeP = badgeM.firstOrNull()?.measure(loose)
        val gap = size.gap.roundToPx()
        val badgeGap = (size.gap * 0.7f).roundToPx()
        val badgeW = badgeP?.let { it.width + badgeGap } ?: 0
        val rowW = markP.width + gap + nameP.width + badgeW
        val asRow = when (layout) {
            BrandLayout.Row -> true
            BrandLayout.Stacked -> false
            BrandLayout.Auto -> !constraints.hasBoundedWidth || rowW <= constraints.maxWidth
        }
        if (asRow) {
            val h = maxOf(markP.height, nameP.height, badgeP?.height ?: 0)
            layout(rowW.coerceAtLeast(constraints.minWidth), h.coerceAtLeast(constraints.minHeight)) {
                markP.placeRelative(0, (h - markP.height) / 2)
                val nameX = markP.width + gap
                nameP.placeRelative(nameX, (h - nameP.height) / 2)
                badgeP?.placeRelative(nameX + nameP.width + badgeGap, (h - badgeP.height) / 2)
            }
        } else {
            val under = (size.gap * 0.6f).roundToPx()
            val nameLine = nameP.width + badgeW
            // The badge stays on the name's line while that fits, else it takes a line of its own.
            val badgeBeside = badgeP != null && (!constraints.hasBoundedWidth || nameLine <= constraints.maxWidth)
            val badgeBelow = badgeP != null && !badgeBeside
            val lineW = if (badgeBeside) nameLine else nameP.width
            val lineH = maxOf(nameP.height, if (badgeBeside) badgeP!!.height else 0)
            val w = maxOf(markP.width, lineW, if (badgeBelow) badgeP!!.width else 0)
                .coerceAtLeast(constraints.minWidth)
            val h = markP.height + under + lineH + (if (badgeBelow) badgeGap + badgeP!!.height else 0)
            layout(w, h.coerceAtLeast(constraints.minHeight)) {
                markP.placeRelative((w - markP.width) / 2, 0)
                val lineY = markP.height + under
                val lineX = (w - lineW) / 2
                nameP.placeRelative(lineX, lineY + (lineH - nameP.height) / 2)
                if (badgeP != null) {
                    if (badgeBeside) {
                        badgeP.placeRelative(lineX + nameP.width + badgeGap, lineY + (lineH - badgeP.height) / 2)
                    } else {
                        badgeP.placeRelative((w - badgeP.width) / 2, lineY + lineH + badgeGap)
                    }
                }
            }
        }
    }
}

