package com.bilibili.pure.domain

import kotlinx.coroutines.CancellationException

/** 取消属于调用方的生命周期，不应触发失败回调或重试。 */
inline fun <T> requestResult(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
