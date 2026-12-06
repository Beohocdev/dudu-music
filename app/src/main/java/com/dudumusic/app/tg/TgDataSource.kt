package com.dudumusic.app.tg

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import android.content.Context
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Plays "tg://msg?c=<chatId>&m=<msgId>" while TDLib downloads it: reads whatever prefix is already on disk
 * and waits for more. Finished files stay in TDLib's cache, so a song heard before plays with no network.
 */
@OptIn(UnstableApi::class)
class TgDataSource : BaseDataSource(/* isNetwork = */ true) {
    private var uri: Uri? = null
    private var raf: RandomAccessFile? = null
    private var fileId = 0
    private var size = 0L
    private var pos = 0L
    private var remaining = 0L
    private var started = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val chatId = dataSpec.uri.getQueryParameter("c")?.toLongOrNull() ?: throw IOException("uri sai")
        val msgId = dataSpec.uri.getQueryParameter("m")?.toLongOrNull() ?: throw IOException("uri sai")
        Tg.waitReady(25_000)
        val f = Tg.audioFileOf(chatId, msgId)
        fileId = f.id
        size = if (f.size > 0) f.size else f.expectedSize
        pos = dataSpec.position
        if (!f.local.isDownloadingCompleted) Tg.download(fileId, 32, pos)
        val path = Tg.waitLocalPath(fileId, 30_000)
        raf = RandomAccessFile(path, "r")
        remaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            size > 0 -> size - pos
            else -> C.LENGTH_UNSET.toLong()
        }
        transferStarted(dataSpec)
        started = true
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val avail = Tg.readableAt(fileId, pos, size, 45_000)
        if (avail <= 0) return C.RESULT_END_OF_INPUT
        var want = minOf(length.toLong(), avail)
        if (remaining > 0) want = minOf(want, remaining)
        val r = raf ?: throw IOException("chưa mở")
        r.seek(pos)
        val n = r.read(buffer, offset, want.toInt())
        if (n <= 0) return C.RESULT_END_OF_INPUT
        pos += n
        if (remaining > 0) remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        try { raf?.close() } finally {
            raf = null
            if (started) { started = false; transferEnded() }
        }
    }
}

/** Sends tg:// to TgDataSource and everything else (files, content://, http) to the default source. */
@OptIn(UnstableApi::class)
class RoutingDataSourceFactory(ctx: Context) : DataSource.Factory {
    private val default = DefaultDataSource.Factory(ctx)
    override fun createDataSource(): DataSource = Routing(default.createDataSource())

    private class Routing(private val def: DataSource) : DataSource {
        private var active: DataSource? = null
        private val listeners = mutableListOf<androidx.media3.datasource.TransferListener>()
        override fun addTransferListener(l: androidx.media3.datasource.TransferListener) {
            listeners += l; def.addTransferListener(l)
        }
        override fun open(dataSpec: DataSpec): Long {
            val ds = if (dataSpec.uri.scheme == "tg") TgDataSource().also { t -> listeners.forEach { t.addTransferListener(it) } } else def
            active = ds
            return ds.open(dataSpec)
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int) = active!!.read(buffer, offset, length)
        override fun getUri() = active?.uri
        override fun getResponseHeaders() = active?.responseHeaders ?: emptyMap()
        override fun close() { try { active?.close() } finally { active = null } }
    }
}
