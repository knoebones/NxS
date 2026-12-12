package com.nuvio.tv.livetv.player

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import java.io.InterruptedIOException

/**
 * A continuous TV transport has no file end to seek to. Some providers nevertheless send a
 * Content-Length, which makes the progressive TS extractor open the stream again at its tail
 * and then its start just to estimate a file duration. Keep the real transport and EOF/error
 * behavior, but leave the length unknown to the loader and extractor for this live-only path.
 *
 * NxS: many providers close a live TS connection now and then (their load balancers rotate, a
 * token runs out). The stream itself is fine: asking again carries straight on. Before, that
 * close ended playback ("Stream ended"), and the player waited two seconds, showed
 * "Reconnecting…" and started over. Now the connection is opened again right here, inside the
 * same read, and the picture carries on (at most a tiny skip). If the provider really refuses
 * (an error answer, or more than a few closes a minute) it fails the old way, so the player's
 * own reconnect and backup channels still take over.
 */
@UnstableApi
internal class ContinuousTsDataSourceFactory(
    private val upstream: HttpDataSource.Factory,
) : HttpDataSource.Factory {
    override fun setDefaultRequestProperties(defaultRequestProperties: Map<String, String>): HttpDataSource.Factory {
        upstream.setDefaultRequestProperties(defaultRequestProperties)
        return this
    }

    override fun createDataSource(): HttpDataSource = ContinuousTsDataSource(upstream.createDataSource())

    private class ContinuousTsDataSource(private val upstream: HttpDataSource) : HttpDataSource by upstream {
        private var spec: DataSpec? = null
        @Volatile private var closed = false
        private var reopens = 0
        private var windowStart = 0L

        override fun open(dataSpec: DataSpec): Long {
            spec = dataSpec
            closed = false
            upstream.open(dataSpec)
            return C.LENGTH_UNSET.toLong()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            while (true) {
                val n = try {
                    upstream.read(buffer, offset, length)
                } catch (e: InterruptedIOException) {
                    throw e // the player stopped loading (channel change, stop): not a dropout
                } catch (e: IOException) {
                    if (!closed && reopen("dropped (${e.javaClass.simpleName})")) continue
                    throw e
                }
                if (n != C.RESULT_END_OF_INPUT) return n
                if (closed || !reopen("closed by the provider")) return n
            }
        }

        override fun close() {
            closed = true
            upstream.close()
        }

        /** Opens the same link again (a fresh token through the provider's redirect, if any). */
        private fun reopen(why: String): Boolean {
            val s = spec ?: return false
            if (Thread.currentThread().isInterrupted) return false
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - windowStart > 60_000L) { windowStart = now; reopens = 0 }
            if (reopens >= 4) return false
            reopens++
            runCatching { upstream.close() }
            return try {
                upstream.open(s.buildUpon().setPosition(0).setLength(C.LENGTH_UNSET.toLong()).build())
                com.nuvio.tv.livetv.model.LiveTvLoadReport.add("Live stream $why: opened again straight away ($reopens this minute)")
                true
            } catch (e: IOException) {
                com.nuvio.tv.livetv.model.LiveTvLoadReport.add("Live stream $why: opening it again failed (${e.javaClass.simpleName})")
                false
            }
        }
    }
}
