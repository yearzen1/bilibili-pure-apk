package com.bilibili.pure.ui.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * 同一列表的查询与翻页共用一个执行入口，由主线程发起并提交结果。
 * 即使数据源把取消包装成 Result.failure，旧任务也不能回写界面。
 */
internal class QueryRunner(private val scope: CoroutineScope) {
    private var current: Job? = null

    fun cancel() {
        current?.cancel()
        current = null
    }

    fun <T> submit(fetch: suspend () -> T, publish: (T) -> Unit) {
        cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val result = fetch()
            ensureActive()
            publish(result)
        }
        current = job
        job.start()
    }
}
