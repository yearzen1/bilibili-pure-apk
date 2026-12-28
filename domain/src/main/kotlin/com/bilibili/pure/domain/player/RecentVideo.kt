package com.bilibili.pure.domain.player

data class RecentVideo(
    val bvid: String, val title: String, val cover: String, val author: String,
    val progress: Long, val duration: Long, val watchedAt: Long
)

fun List<RecentVideo>.afterPlayback(video: RecentVideo): List<RecentVideo> {
    if (video.bvid.isBlank() || video.duration <= 0 || video.progress < 5) return this
    return (listOf(video) + filterNot { it.bvid == video.bvid }).take(30)
}

fun List<RecentVideo>.continuing() = filter { it.progress < it.duration * 0.95 }.take(2)
