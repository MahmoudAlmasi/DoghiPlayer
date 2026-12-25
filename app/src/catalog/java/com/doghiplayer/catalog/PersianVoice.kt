package com.doghiplayer.catalog

import android.app.ActivityManager
import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.doghiplayer.platform.Logger
import com.doghiplayer.player.SpokenVoice
import com.doghiplayer.player.SpokenVoiceSource
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/**
 * Two Persian voices run on the device by sherpa-onnx (Apache 2.0, github.com/k2-fsa/sherpa-onnx): a
 * man's, "ganji_adabi" (recordings CC0), and a woman's, "haaniye" (Mycroft's mimic3 voices, CC BY-SA
 * 4.0). The engine is in the app; the voices are fetched once from that project's own release,
 * checked against the hashes pinned here, and unpacked.
 *
 * Of the Persian voices there these were understood best by a speech recogniser, and lost least
 * when hurried, which short subtitle lines ask for.
 */
object PersianVoice : SpokenVoiceSource {
    private const val TAG = "DoghiPlayer"
    private const val RELEASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

    internal class Pack(val folder: String, val archive: String, val model: String, val sha256: String, val bytes: Long)

    internal val MAN = Pack(
        "ganji_adabi-1", "vits-piper-fa_IR-ganji_adabi-medium", "fa_IR-ganji_adabi-medium.onnx",
        "c2c64b5b6e6f2a68b5e5e566ba7d0c87932b5b110ae98ad8c865774263a1155c", 67_221_431L,
    )
    internal val WOMAN = Pack(
        "haaniye-1", "vits-mimic3-fa-haaniye_low", "fa-haaniye_low.onnx",
        "2fc02aecf286e999222b7f4736b565ab288c0240aa17df0d7a78e20ad5ed4ec4", 67_093_314L,
    )

    /** What an archive and its unpacked files need for a moment, with some to spare. */
    private const val ROOM = 170_000_000L

    /** Two voices are held in memory at once only where there is plenty. */
    private const val ENOUGH_FOR_TWO = 2_800_000_000L

    private fun memory(context: Context) = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

    override fun usable(context: Context): Boolean = memory(context)?.isLowRamDevice != true

    private fun packs(context: Context): List<Pack> {
        val total = ActivityManager.MemoryInfo().also { memory(context)?.getMemoryInfo(it) }.totalMem
        return if (total >= ENOUGH_FOR_TWO) listOf(MAN, WOMAN) else listOf(MAN)
    }

    internal fun folder(context: Context, pack: Pack) = File(context.filesDir, "voices/${pack.folder}")

    /** The folder takes its name only once everything is in it, so its being there is enough. */
    internal fun has(context: Context, pack: Pack): Boolean = File(folder(context, pack), pack.model).isFile

    private fun missing(context: Context) = packs(context).filterNot { has(context, it) }

    override fun ready(context: Context): Boolean = missing(context).isEmpty()

    override fun megabytes(context: Context): Int = (missing(context).sumOf { it.bytes } / 1_000_000).toInt()

    override suspend fun fetch(context: Context, progress: (Int) -> Unit): Boolean {
        val wanted = missing(context)
        val all = wanted.sumOf { it.bytes }
        var before = 0L
        for (pack in wanted) {
            val fetched = fetch(context, pack) { done -> progress(((before + done) * 100 / all).toInt()) }
            // The man's voice alone is enough to go on with.
            if (!fetched) return has(context, MAN)
            before += pack.bytes
        }
        return true
    }

    internal suspend fun fetch(context: Context, pack: Pack, progress: (Long) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val home = folder(context, pack)
        val parent = home.parentFile ?: return@withContext false
        val archive = File(parent, "voice.part")
        val unpacking = File(parent, "voice.unpacking")
        try {
            parent.mkdirs()
            if (parent.usableSpace < ROOM) throw IOException("not enough room for the voice")
            download(pack, archive) { ensureActive(); progress(it) }
            unpacking.deleteRecursively()
            BZip2CompressorInputStream(BufferedInputStream(archive.inputStream())).use { Tar.unpack(it, unpacking, ::wanted) { ensureActive() } }
            if (listOf(pack.model, "tokens.txt", "espeak-ng-data/fa_dict", "espeak-ng-data/phontab").any { !File(unpacking, it).isFile }) {
                throw IOException("the voice is not whole")
            }
            home.deleteRecursively()
            unpacking.renameTo(home)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "a Persian voice could not be fetched", e)
            false
        } finally {
            archive.delete()
            unpacking.deleteRecursively()
        }
    }

    private fun download(pack: Pack, into: File, progress: (Long) -> Unit) {
        val connection = URL("$RELEASE/${pack.archive}.tar.bz2").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            connection.inputStream.use { from ->
                into.outputStream().use { out ->
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        val read = from.read(chunk)
                        if (read < 0) break
                        done += read
                        if (done > pack.bytes) throw IOException("the voice is larger than it should be")
                        digest.update(chunk, 0, read)
                        out.write(chunk, 0, read)
                        progress(done)
                    }
                }
            }
            if (digest.digest().joinToString("") { "%02x".format(it) } != pack.sha256) throw IOException("the voice is not the one expected")
        } finally {
            connection.disconnect()
        }
    }

    /** The other languages' dictionaries stay out: 15 MB nothing here reads. English is kept for names. */
    internal fun wanted(path: String): Boolean = !path.endsWith("_dict") || path.endsWith("/fa_dict") || path.endsWith("/en_dict")

    private fun engine(context: Context, pack: Pack): OfflineTts {
        val home = folder(context, pack)
        val vits = OfflineTtsVitsModelConfig(
            model = File(home, pack.model).path,
            tokens = File(home, "tokens.txt").path,
            dataDir = File(home, "espeak-ng-data").path,
        )
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)
        return OfflineTts(config = OfflineTtsConfig(model = OfflineTtsModelConfig(vits = vits, numThreads = threads)))
    }

    override fun open(context: Context): SpokenVoice? {
        if (!has(context, MAN)) return null
        val engines = try {
            packs(context).filter { has(context, it) }.map { engine(context, it) }
        } catch (e: LinkageError) {
            Logger.w(TAG, "the voice engine does not run on this device", e)
            return null
        }
        return object : SpokenVoice {
            override val voices = engines.size

            override fun sampleRate(voice: Int) = engines[voice].sampleRate()

            override fun speak(text: String, speed: Float, voice: Int): FloatArray? = engines[voice].generate(text, 0, speed).samples.takeIf { it.isNotEmpty() }

            override fun close() = engines.forEach { it.release() }
        }
    }
}

/** Just enough of tar to unpack one archive of plain files and folders. */
internal object Tar {
    private const val BLOCK = 512
    private const val MOST = 300_000_000L

    /** Unpacks the files of [from] that are [wanted] into [into], without the archive's own top folder. */
    fun unpack(from: InputStream, into: File, wanted: (String) -> Boolean, breathe: () -> Unit) {
        val root = into.canonicalFile
        val header = ByteArray(BLOCK)
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (fill(from, header) && header.any { it.toInt() != 0 }) {
            breathe()
            val prefix = text(header, 345, 155)
            val path = (if (prefix.isEmpty()) "" else "$prefix/") + text(header, 0, 100)
            val size = text(header, 124, 12).trim().toLongOrNull(8) ?: throw IOException("not a tar archive")
            total += size
            if (size < 0 || total > MOST) throw IOException("the archive is too large")
            val inside = path.substringAfter('/', "")
            val file = header[156].toInt().let { it == '0'.code || it == 0 }
            val target = if (file && inside.isNotEmpty() && wanted(path)) File(root, inside).canonicalFile else null
            // A path out of the folder is no part of a voice.
            if (target != null && !target.path.startsWith(root.path + File.separator)) throw IOException("a path outside the archive")
            target?.parentFile?.mkdirs()
            val out = target?.outputStream()
            try {
                var left = size
                while (left > 0) {
                    val read = from.read(chunk, 0, minOf(left, chunk.size.toLong()).toInt())
                    if (read < 0) throw IOException("the archive ends early")
                    out?.write(chunk, 0, read)
                    left -= read
                }
            } finally {
                out?.close()
            }
            var rest = ((BLOCK - size % BLOCK) % BLOCK).toInt()
            while (rest > 0) {
                val read = from.read(chunk, 0, rest)
                if (read < 0) return
                rest -= read
            }
        }
    }

    private fun fill(from: InputStream, block: ByteArray): Boolean {
        var at = 0
        while (at < block.size) {
            val read = from.read(block, at, block.size - at)
            if (read < 0) return false
            at += read
        }
        return true
    }

    private fun text(block: ByteArray, from: Int, length: Int): String {
        val end = (from until from + length).firstOrNull { block[it].toInt() == 0 } ?: (from + length)
        return String(block, from, end - from, Charsets.UTF_8)
    }
}
