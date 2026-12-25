package com.doghiplayer.player

/** A subtitle over the video, with where it was laid on it. */
class ShownSubtitle(
    var subtitle: SecondSubtitle,
    /** The language it was looked for in; null for a file of the viewer's own, which has no others to try. */
    val language: String? = null,
    /** The listed file it is ([OpenSubtitleSource.Entry.id]). */
    var id: String? = null,
) {
    enum class Fit {
        /** As the file has it: not enough has been heard yet. */
        Unknown,

        /** Laid on the voices in the video. */
        Matched,

        /** Enough was heard, and neither it nor the others tried agree with it. */
        Doubtful,
    }

    /** Where the video's voices say it belongs, once they have ([place] until then is as the file has it). */
    val placer = SubtitlePlacer()
    val place: SubtitleFit.Place get() = placer.place ?: AS_IT_IS
    var fit = Fit.Unknown

    /** The viewer's own correction. While there is one, the place is left alone. */
    var delayMs = 0L

    /** Not judged again before this much has been heard. */
    var judgeAfterMs = 0L

    var said: String? = null

    fun timeOf(videoMs: Long): Long = place.toSubtitle(videoMs - delayMs)

    fun textAt(videoMs: Long): String? = subtitle.textAt(timeOf(videoMs))

    /** Another file in its place, laid at [at] when that is known. */
    fun change(to: SecondSubtitle, id: String?, at: SubtitleFit.Place? = null) {
        subtitle = to
        this.id = id
        placer.startAt(at)
        fit = if (at == null) Fit.Unknown else Fit.Matched
        delayMs = 0
        judgeAfterMs = 0
    }

    private companion object {
        val AS_IT_IS = SubtitleFit.Place(0)
    }
}
