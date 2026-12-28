package com.bilibili.pure.domain.model

data class SubtitleTrack(
    val id: Long,
    val lan: String,
    val lanDoc: String,
    val subtitleUrl: String,
    val type: Int,
    val aiStatus: Int = 0
) {
    val isAiSubtitle: Boolean get() = type == 1
    val displayName: String get() = if (isAiSubtitle) "${lanDoc}（AI）" else lanDoc
}

data class SubtitleBody(
    val font_size: Float = 0.4f,
    val font_color: String = "#FFFFFF",
    val body: List<SubtitleCue> = emptyList()
)

data class SubtitleCue(
    val from: Double = 0.0,
    val to: Double = 0.0,
    val content: String = "",
    val sid: Int = 0,
    val location: Int = 2
)

data class VideoShot(
    val spriteUrls: List<String> = emptyList(),
    val cols: Int = 0,
    val rows: Int = 0,
    val tileWidth: Int = 0,
    val tileHeight: Int = 0,
    val frameTimesSec: List<Int> = emptyList()
) {
    /** 每张雪碧图包含的缩略图数量。 */
    val perSheet: Int get() = cols * rows

    val isValid: Boolean
        get() = spriteUrls.isNotEmpty() && cols > 0 && rows > 0 &&
                tileWidth > 0 && tileHeight > 0 && frameTimesSec.isNotEmpty()
}
