package com.bilibili.pure

import android.content.Context
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bilibili.pure.data.api.PassportApi
import com.bilibili.pure.data.local.SearchHistoryManager
import com.bilibili.pure.data.player.LocalPlaybackAdapter
import com.bilibili.pure.data.player.PlaybackPreferencesAdapter
import com.bilibili.pure.data.repository.*
import com.bilibili.pure.data.update.UpdateChecker
import com.bilibili.pure.data.update.UpdateDownloader
import com.bilibili.pure.domain.download.DownloadActions
import com.bilibili.pure.domain.port.CommentPort
import com.bilibili.pure.ui.channel.ChannelViewModel
import com.bilibili.pure.ui.detail.CommentImageActions
import com.bilibili.pure.ui.detail.DetailViewModel
import com.bilibili.pure.ui.downloads.DownloadsViewModel
import com.bilibili.pure.ui.favorites.FavoritesViewModel
import com.bilibili.pure.ui.following.FollowingListViewModel
import com.bilibili.pure.ui.history.HistoryViewModel
import com.bilibili.pure.ui.login.LoginViewModel
import com.bilibili.pure.ui.player.PlayerViewModel
import com.bilibili.pure.ui.profile.ProfileViewModel
import com.bilibili.pure.ui.search.SearchViewModel
import com.bilibili.pure.ui.update.UpdateFlowState
import kotlinx.coroutines.CoroutineScope

/** 应用持有共享依赖，导航栈条目持有各自的 ViewModel，页面退出时由系统清理。 */
class AppGraph(private val app: BilibiliApp) {
    private val prefs = app.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    private val sessions = app.sessions
    val recent = com.bilibili.pure.data.local.RecentVideoStore(prefs) { sessions.uid }
    val loggedIn get() = sessions.uid != null
    private val api get() = app.network.api
    private val csrf = { sessions.current?.csrf.orEmpty() }
    private val channel by lazy { ChannelRepository(api, csrf) }
    private val favorites by lazy { FavoriteRepository(api, csrf) }
    val comments: CommentPort by lazy { CommentRepository(api, csrf) }
    val mediaClient get() = app.network.httpClient
    val images by lazy { CommentImageActions(mediaClient) }

    val viewModels = viewModelFactory {
        initializer { SearchViewModel(SearchRepository(api), SearchHistoryManager(prefs)) }
        initializer { HistoryViewModel(HistoryRepository(api)) }
        initializer { ChannelViewModel(channel, sessions) }
        initializer { FollowingListViewModel(channel, sessions) }
        initializer { FavoritesViewModel(favorites, sessions) }
        initializer { ProfileViewModel(channel, sessions, favorites) }
        initializer { LoginViewModel(AuthRepository(PassportApi.create(mediaClient), mediaClient), sessions) }
        initializer { DownloadsViewModel(app.downloads) }
        initializer {
            DetailViewModel(
                app.playback, comments, favorites, channel, sessions,
                DownloadActions(app.downloads, app.playback::getPlayUrlDash)
            )
        }
        initializer {
            PlayerViewModel(
                app.playback,
                LocalPlaybackAdapter { app.downloads.getDownloads() },
                PlaybackPreferencesAdapter(prefs, app::flushProgress, app::reportProgress),
                recent::record
            )
        }
    }

    val createUpdateFlow: (CoroutineScope) -> UpdateFlowState = { scope ->
        UpdateFlowState(
            scope, UpdateDownloader(app), UpdateChecker(),
            promptedTagProvider = { app.settings.updatePromptedTag },
            promptedTagWriter = { app.settings.updatePromptedTag = it }
        )
    }
}
