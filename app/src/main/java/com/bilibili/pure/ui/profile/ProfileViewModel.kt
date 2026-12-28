package com.bilibili.pure.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.domain.model.NavInfo
import com.bilibili.pure.domain.port.ChannelPort
import com.bilibili.pure.domain.port.SessionPort
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProfileUiState(
    val isLoggedIn: Boolean = false,
    val uid: String = ""
)

class ProfileViewModel(
    private val repository: ChannelPort,
    private val sessions: SessionPort
) : ViewModel() {

    private val _navInfo = MutableStateFlow<NavInfo?>(null)
    val navInfo: StateFlow<NavInfo?> = _navInfo.asStateFlow()

    private val profileRequest: Job? = sessions.uid?.let { uid ->
        viewModelScope.launch {
            repository.getNavInfo().onSuccess {
                if (sessions.uid != uid || !it.isLogin || it.mid.toString() != uid) return@onSuccess
                _navInfo.value = it.copy(face = it.face.replace("http://", "https://"))
            }
        }
    }

    fun getState(): ProfileUiState {
        val uid = sessions.uid
        return ProfileUiState(isLoggedIn = uid != null, uid = uid.orEmpty())
    }

    fun logout() {
        profileRequest?.cancel()
        sessions.logout()
        _navInfo.value = null
    }
}
