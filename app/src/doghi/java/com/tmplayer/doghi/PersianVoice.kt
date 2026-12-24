package com.tmplayer.doghi

import android.app.ActivityManager
import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.tmplayer.platform.Logger
import com.tmplayer.player.SpokenVoice
import com.tmplayer.player.SpokenVoiceSource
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
 * The Persian voice "ganji_adabi" (its recordings are CC0) run on the device by sherpa-onnx
 * (Apache 2.0, github.com/k2-fsa/sherpa-onnx). The engine is in the app; the voice is fetched once
 * from that project's own release, checked against the hash pinned here, and unpacked.
 *
 * Of the five Persian voices there it was understood best by a speech recogniser, and lost least
 * when hurried, which short subtitle lines ask for.
 */
object PersianVoice : SpokenVoiceSource {
    private const val TAG = "TMPlayer"
    private const val NAME = "vits-piper-fa_IR-ganji_adabi-medium"
    private const val ADDRESS = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$NAME.tar.bz2"
    private const val SHA256 = "c2c64b5b6e6f2a68b5e5e566ba7d0c87932b5b110ae98ad8c865774263a1155c"
    private const val BYTES = 67_221_431L

    /** What the archive and its unpacked files need for a moment, with some to spare. */
    private const val ROOM = 170_000_000L
    private const val MODEL = "fa_IR-ganji_adabi-medium.onnx"

    override val megabytes = 67

    private fun folder(context: Context) = File(context.filesDir, "voices/ganji_adabi-1")

    override fun usable(context: Context): Boolean =
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice != true

    /** The folder takes its name only once everything is in it, so its being there is enough. */
    override fun ready(context: Context): Boolean = File(folder(context), MODEL).isFile

    override suspend fun fetch(context: Context, progress: (Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val home = folder(context)
        val parent = home.parentFile ?: return@withContext false
        val archive = File(parent, "voice.part")
        val unpacking = File(parent, "voice.unpacking")
        try {
            parent.mkdirs()
            if (parent.usableSpace < ROOM) throw IOException("not enough room for the voice")
            download(archive) { ensureActive(); progress(it) }
            unpacking.deleteRecursively()
            BZip2CompressorInputStream(BufferedInputStream(archive.inputStream())).use { Tar.unpack(it, unpacking, ::wanted) { ensureActive() } }
            if (!File(unpacking, MODEL).isFile || !File(unpacking, "tokens.txt").isFile || !File(unpacking, "espeak-ng-data/fa_dict").isFile) {
                throw IOException("the voice is not whole")
            }
            home.deleteRecursively()
            unpacking.renameTo(home)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "the Persian voice could not be fetched", e)
            false
        } finally {
            archive.delete()
            unpacking.deleteRecursively()
        }
    }

    private fun download(into: File, progress: (Int) -> Unit) {
        val connection = URL(ADDRESS).openConnection() as HttpURLConnection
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
                        if (done > BYTES) throw IOException("the voice is larger than it should be")
                        digest.update(chunk, 0, read)
                        out.write(chunk, 0, read)
                        progress((done * 100 / BYTES).toInt())
                    }
                }
            }
            if (digest.digest().joinToString("") { "%02x".format(it) } != SHA256) throw IOException("the voice is not the one expected")
        } finally {
            connection.disconnect()
        }
    }

    /** The other languages' dictionaries stay out: 15 MB nothing here reads. English is kept for names. */
    internal fun wanted(path: String): Boolean = !path.endsWith("_dict") || path.endsWith("/fa_dict") || path.endsWith("/en_dict")

    override fun open(context: Context): SpokenVoice? {
        if (!ready(context)) return null
        val home = folder(context)
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = File(home, MODEL).path,
                    tokens = File(home, "tokens.txt").path,
                    dataDir = File(home, "espeak-ng-data").path,
                ),
                numThreads = threads,
            ),
        )
        val engine = try {
            OfflineTts(config = config)
        } catch (e: UnsatisfiedLinkError) {
            Logger.w(TAG, "the voice engine does not run on this device", e)
            return null
        }
        return object : SpokenVoice {
            override val sampleRate = engine.sampleRate()

            override fun speak(text: String, speed: Float): FloatArray? = engine.generate(text, 0, speed).samples.takeIf { it.isNotEmpty() }

            override fun close() = engine.release()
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
