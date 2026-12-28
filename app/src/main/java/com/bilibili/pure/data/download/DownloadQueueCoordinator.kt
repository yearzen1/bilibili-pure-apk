package com.bilibili.pure.data.download

import com.bilibili.pure.domain.model.DownloadInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal class DownloadTransferGate(private val maxConcurrent: Int) {
    private val semaphore = Semaphore(maxConcurrent)

    suspend fun <T> run(block: suspend () -> T): T = semaphore.withPermit { block() }
}

internal class DownloadQueueCoordinator(
    private val scope: CoroutineScope,
    private val persistPending: (List<DownloadInfo>) -> List<DownloadInfo>,
    private val resolveUrl: suspend (DownloadInfo) -> String?,
    private val startTransfer: (DownloadInfo, String) -> Unit,
    private val markFailed: (DownloadInfo) -> Unit
) {
    fun enqueue(requests: List<DownloadInfo>): Int {
        val queued = persistPending(requests)
        if (queued.isEmpty()) {
            return 0
        }
        scope.launch {
            for (download in queued) {
                try {
                    val url = resolveUrl(download)
                    if (url.isNullOrEmpty()) {
                        markFailed(download)
                    } else {
                        startTransfer(download, url)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    markFailed(download)
                }
            }
        }
        return queued.size
    }
}
