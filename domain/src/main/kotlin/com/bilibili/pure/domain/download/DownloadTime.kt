package com.bilibili.pure.domain.download

fun formatRemaining(seconds: Long): String {
    if (seconds <= 0) return "剩余 1 秒以下"
    return when {
        seconds < 60 -> "剩余 ${seconds} 秒"
        seconds < 3600 -> {
            val m = seconds / 60
            val s = seconds % 60
            if (s > 0) "剩余 ${m} 分 ${s} 秒" else "剩余 ${m} 分"
        }
        else -> {
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            if (m > 0) "剩余 ${h} 小时 ${m} 分" else "剩余 ${h} 小时"
        }
    }
}
