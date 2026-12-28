package com.bilibili.pure.domain.lists

import com.bilibili.pure.domain.model.FavFolder

fun extractFolderCovers(folders: List<FavFolder>): Map<Long, String> =
    folders.mapNotNull { folder ->
        val cover = folder.cover?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        folder.id to fixPic(cover)
    }.toMap()

fun fixPic(url: String): String = when {
    url.startsWith("//") -> "https:$url"
    url.startsWith("http://") -> "https:${url.removePrefix("http:")}"
    else -> url
}
