package com.bilibili.pure.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.domain.model.NavInfo
import com.bilibili.pure.domain.model.RelationStat
import com.bilibili.pure.domain.port.ChannelPort
import com.bilibili.pure.domain.port.FavoritePort
import com.bilibili.pure.domain.port.SessionPort
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val uid: String?,
    val nav: NavInfo? = null,
    val stats: RelationStat? = null,
    val folderCount: Int? = null
)

class ProfileViewModel(
    private val repository: ChannelPort,
    private val sessions: SessionPort,
    private val favorites: FavoritePort
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileUiState(sessions.uid))
    val state = _state.asStateFlow()
    private var profileRequest: Job? = null

    // 导航返回时重新核对账号，避免登录或退出后仍显示前一个账号的内容。
    fun refresh() {
        val uid = sessions.uid
        if (uid == _state.value.uid && profileRequest?.isActive == true) return
        profileRequest?.cancel()
        if (_state.value.uid != uid) _state.value = ProfileUiState(uid)
        val mid = uid?.toLongOrNull() ?: return
        profileRequest = viewModelScope.launch {
            launch {
                repository.getNavInfo().onSuccess { nav ->
                    if (sessions.uid == uid && nav.isLogin && nav.mid == mid) {
                        _state.update { it.copy(nav = nav.copy(face = nav.face.replace("http://", "https://"))) }
                    }
                }
            }
            launch {
                repository.getRelationStat(mid).onSuccess { stats ->
                    if (sessions.uid == uid && stats.mid == mid) _state.update { it.copy(stats = stats) }
                }
            }
            launch {
                favorites.getFavFolders(mid).onSuccess { folders ->
                    if (sessions.uid == uid) _state.update { it.copy(folderCount = folders.size) }
                }
            }
        }
    }

    fun logout() {
        profileRequest?.cancel()
        sessions.logout()
        _state.value = ProfileUiState(null)
    }
}
