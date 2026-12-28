package com.bilibili.pure.data.download

import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 在打开输出流前校验响应，避免把完整资源追加到断点后面。 */
internal data class TransferPlan(val offset: Long, val total: Long) {
    companion object {
        private val range = Regex("""bytes (\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

        fun fromResponse(
            requested: Long,
            code: Int,
            contentRange: String?,
            length: Long,
            previousTotal: Long
        ): TransferPlan {
            if (code == 200) {
                // 续传被忽略或 416 后全量重试时，分块响应也必须满足已知的总长。
                if (length == 0L || (length > 0 && previousTotal > 0 && length != previousTotal)) {
                    throw IOException("Unexpected full video length")
                }
                return TransferPlan(0, if (length < 0 && previousTotal > 0) previousTotal else length)
            }
            if (code != 206) throw IOException("Unexpected HTTP $code for video transfer")
            val parts = range.matchEntire(contentRange.orEmpty())?.groupValues
                ?: throw IOException("Missing or invalid Content-Range")
            val start = parts[1].toLongOrNull()
            val end = parts[2].toLongOrNull()
            val total = parts[3].toLongOrNull()
            if (start != requested || total == null || total <= requested || end != total - 1 ||
                (length >= 0 && length != total - requested) ||
                (requested > 0 && previousTotal > 0 && total != previousTotal)
            ) {
                throw IOException("Content-Range does not match requested video bytes")
            }
            return TransferPlan(requested, total)
        }
    }

    suspend fun write(file: File, input: InputStream, onProgress: (Long, Long) -> Unit) {
        if (offset > 0 || file.length() == 0L) {
            writeBytes(file, input, onProgress)
            return
        }

        // 服务端返回完整内容时，先确认新文件完整；中断或取消仍能保留原断点。
        val replacement = File(file.parentFile, "${file.name}.restart")
        try {
            writeBytes(replacement, input, onProgress)
            currentCoroutineContext().ensureActive()
            if (!replacement.renameTo(file)) {
                // 某些文件系统不允许 rename 覆盖已有文件，先移开断点以便失败时回滚。
                val backup = File(file.parentFile, "${file.name}.previous")
                if (backup.exists() || !file.renameTo(backup)) throw IOException("Cannot move partial video")
                if (!replacement.renameTo(file)) {
                    if (!backup.renameTo(file)) throw IOException("Cannot restore partial video")
                    throw IOException("Cannot replace partial video")
                }
                backup.delete()
            }
        } finally {
            replacement.delete()
        }
    }

    private suspend fun writeBytes(file: File, input: InputStream, onProgress: (Long, Long) -> Unit) {
        val context = currentCoroutineContext()
        context.ensureActive()
        if (offset > 0 && file.length() != offset) throw IOException("Local file changed")
        var written = offset
        var lastBytes = offset
        var lastTime = System.nanoTime()
        java.io.FileOutputStream(file, offset > 0).use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                context.ensureActive()
                if (count < 0) break
                if (total >= 0 && count > total - written) throw IOException("Too many video bytes")
                output.write(buffer, 0, count)
                written += count
                val now = System.nanoTime()
                val elapsedMs = (now - lastTime) / 1_000_000
                if (elapsedMs >= 1000) {
                    onProgress(written, (written - lastBytes) * 1000 / elapsedMs)
                    lastBytes = written
                    lastTime = now
                }
            }
        }
        if (written == offset || (total >= 0 && written != total) || file.length() != written) {
            throw IOException("Incomplete video: $written/$total")
        }
    }
}
