package com.temzit.quran

import android.media.MediaDataSource
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * One surah being fetched once: the bytes land in a file on disk as they arrive, and the player reads them from that
 * same file through [GrowingFileSource]. So a listen starts as soon as the first bytes are there, and the file it plays
 * from is the file that stays on the phone - one fetch, not two, and still offline next time.
 *
 * The download is sequential from the first byte, which is all sequential playback needs. A seek past what has arrived
 * waits for it (up to [READ_TIMEOUT_MS]) instead of failing straight away.
 */
internal class AudioFetch(val file: File, @Volatile var totalSize: Long = -1L, val finalFile: File? = null) {
    /** Set to stop the download early: the partial file is deleted and the fetch counts as failed. */
    val cancelled = AtomicBoolean(false)
    val downloaded = AtomicLong(0)
    val failed = AtomicBoolean(false)
    val finished = AtomicBoolean(false)
}

internal class GrowingFileSource(
    private val fetch: AudioFetch,
    private val timeoutMs: Long = 30_000,
) : MediaDataSource() {

    @Volatile private var closed = false
    private var raf: RandomAccessFile? = null

    override fun getSize(): Long = if (fetch.totalSize > 0) fetch.totalSize else -1L

    override fun close() {
        closed = true
        synchronized(this) { runCatching { raf?.close() }; raf = null }
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed) throw IOException("closed")
        val deadline = System.currentTimeMillis() + timeoutMs
        // Wait for the bytes this read needs; the whole body is not required, only up to position + size.
        while (true) {
            val have = fetch.downloaded.get()
            // A finished download is complete even when the server never said how long the body is: a response with no
            // Content-Length (a chunked or close-delimited one) leaves totalSize at -1, and waiting for a size that will
            // never arrive made the player stall for the whole timeout and then fail on such a server.
            val complete = fetch.finished.get() || (fetch.totalSize > 0 && have >= fetch.totalSize)
            if (have >= position + size || complete) break
            if (fetch.failed.get() || fetch.cancelled.get()) throw IOException("download failed")
            if (System.currentTimeMillis() > deadline) throw IOException("timed out waiting for audio")
            if (closed) throw IOException("closed")
            Thread.sleep(10)
        }
        val have = fetch.downloaded.get()
        val available = (if (fetch.totalSize > 0) minOf(have, fetch.totalSize) else have) - position
        if (available <= 0) return -1
        val wanted = minOf(size.toLong(), available).toInt()
        // One handle, kept open: the download renames the file into place when the body is complete, and an open handle
        // still reads the same bytes afterwards. If the download finished before the first read, the .part has already
        // been renamed into place, which is why the fetch carries the final file.
        val raf = synchronized(this) {
            raf ?: run {
                val source = if (fetch.file.exists()) fetch.file else (fetch.finalFile ?: fetch.file)
                RandomAccessFile(source, "r")
            }.also { raf = it }
        }
        synchronized(this) {
            raf.seek(position)
            var read = 0
            while (read < wanted) {
                val n = raf.read(buffer, offset + read, wanted - read)
                if (n < 0) break
                read += n
            }
            return if (read == 0) -1 else read
        }
    }
}

/**
 * Downloads [url] into [target] once, reporting each byte to [fetch] as it lands, and renames the file into place when
 * the body is complete. Returns true only when the whole body arrived.
 */
internal fun fetchAudio(url: String, target: File, fetch: AudioFetch): Boolean {
    // The fetch names its own temporary file, so two fetches of the same surah can never write over each other.
    val tmp = fetch.file
    return try {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            if (c.responseCode != 200) { fetch.failed.set(true); return false }
            val expected = c.contentLengthLong
            fetch.totalSize = expected
            var total = 0L
            c.inputStream.use { input -> tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (fetch.cancelled.get()) { fetch.failed.set(true); return@use }
                    out.write(buf, 0, n)
                    out.flush()
                    total += n
                    fetch.downloaded.set(total)
                }
            } }
            if (fetch.cancelled.get() || total <= 0 || (expected > 0 && total != expected)) {
                fetch.failed.set(true); tmp.delete(); return false
            }
            target.delete()
            if (!tmp.renameTo(target)) { fetch.failed.set(true); tmp.delete(); return false }
            fetch.finished.set(true)
            true
        } finally { c.disconnect() }
    } catch (_: Exception) {
        fetch.failed.set(true)
        tmp.delete()
        false
    }
}
