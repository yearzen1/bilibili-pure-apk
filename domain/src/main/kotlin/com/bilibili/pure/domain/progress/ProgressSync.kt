package com.bilibili.pure.domain.progress

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** UI 线程接收事件，网络请求可挂起。一次只确认一个快照，避免旧成功删除新进度。 */
class ProgressSync<Owner : Any>(
    private val session: () -> Owner?,
    private val pending: () -> List<PendingReportEntry>,
    private val add: (Long, Long, Long) -> Unit,
    private val remove: (Long, Long) -> Unit,
    private val send: suspend (Owner, Long, Long, Long) -> Boolean
) {
    private val lock = Mutex()

    suspend fun report(aid: Long, cid: Long, progress: Long) {
        val owner = session() ?: return
        lock.withLock {
            if (session() !== owner) return
            val success = send(owner, aid, cid, progress)
            if (session() !== owner) return
            if (success) remove(aid, cid) else add(aid, cid, progress)
        }
    }

    suspend fun flush() {
        val owner = session() ?: return
        lock.withLock {
            if (session() !== owner) return
            for (entry in PendingReportLogic.newestFirst(pending())) {
                if (!send(owner, entry.aid, entry.cid, entry.progress) || session() !== owner) return
                remove(entry.aid, entry.cid)
            }
        }
    }
}
