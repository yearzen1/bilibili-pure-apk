package com.bilibili.pure.data.download

import com.bilibili.pure.domain.download.DownloadStart
import com.bilibili.pure.domain.model.DownloadInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
    private val markFailed: (DownloadInfo) -> Unit,
    private val startService: (List<DownloadInfo>) -> Boolean = { true },
    private val claimResolution: (DownloadInfo, Job) -> Boolean = { _, _ -> true }
) {
    fun enqueue(requests: List<DownloadInfo>): DownloadStart {
        val queued = persistPending(requests)
        if (queued.isEmpty()) return DownloadStart.Skipped
        if (!startService(queued)) return DownloadStart.ServiceUnavailable
        scope.launch {
            for (download in queued) {
                // 每个分 P 单独取消。上一页解析完成后再确认下一页仍属于本次入队。
                ensureActive()
                val resolution = launch(start = CoroutineStart.LAZY) {
                    try {
                        val url = resolveUrl(download)
                        ensureActive()
                        if (url.isNullOrEmpty()) markFailed(download) else startTransfer(download, url)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        markFailed(download)
                    }
                }
                if (claimResolution(download, resolution)) resolution.join() else resolution.cancel()
            }
        }
        return DownloadStart.Queued(queued.size)
    }
}
