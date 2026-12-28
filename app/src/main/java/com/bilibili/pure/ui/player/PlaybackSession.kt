package com.bilibili.pure.ui.player

import com.bilibili.pure.domain.model.VideoPage
import com.bilibili.pure.domain.player.BoundEpisode

internal val PlayerUiState.episode: BoundEpisode?
    get() = currentPage?.let { BoundEpisode(videoInfo?.aid ?: localAid, it.cid) }

internal fun PlayerUiState.loadingEpisode(page: VideoPage) =
    PlayerUiState(
        videoInfo = videoInfo,
        pages = pages,
        currentPage = page,
        title = title,
        localFiles = localFiles,
        localAid = localAid
    )
