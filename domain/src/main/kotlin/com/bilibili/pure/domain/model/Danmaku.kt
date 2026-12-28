package com.bilibili.pure.domain.model

/**
 * 一条弹幕。
 *
 * @param color RGB 颜色（不含 alpha），直接来自 B 站弹幕的 p 字段。
 */
data class DanmakuItem(
    val id: Long = 0L,
    val timeMs: Long,
    val mode: Int,
    val fontSize: Int,
    val color: Int,
    val text: String
)
