package com.bilibili.pure.data.download

/**
 * 前台服务启动守卫：
 * - 服务已启动时不重复调用 startForegroundService()，避免 Android 12+ 后台启动限制与竞态。
 * - 启动失败（如 ForegroundServiceStartNotAllowedException）时吞掉异常，交由调用方降级处理，允许后续重试。
 */
internal class ForegroundServiceLauncher(
    private val start: () -> Unit,
    private val onError: (Throwable) -> Unit
) {
    @Volatile
    private var started = false

    @Synchronized
    fun ensureStarted(): Boolean {
        if (started) return true
        return try {
            start()
            started = true
            true
        } catch (e: IllegalStateException) {
            onError(e)
            false
        }
    }

    @Synchronized
    fun markStopped() {
        started = false
    }
}
