package com.bilibili.pure.ui.profile

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.data.model.NavInfo
import com.bilibili.pure.data.repository.BilibiliRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProfileUiState(
    val isLoggedIn: Boolean = false,
    val uid: String = ""
)

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val sessions = BilibiliApp.instance.sessions
    private val repository = BilibiliRepository()

    private val _navInfo = MutableStateFlow<NavInfo?>(null)
    val navInfo: StateFlow<NavInfo?> = _navInfo.asStateFlow()

    init {
        val session = sessions.current
        if (session != null) {
            viewModelScope.launch {
                repository.getNavInfo()
                    .onSuccess {
                        if (sessions.current !== session || !it.isLogin) return@onSuccess
                        _navInfo.value = it.copy(face = it.face.replace("http://", "https://"))
                    }
            }
        }
    }

    fun getState(): ProfileUiState {
        val session = sessions.current
        return ProfileUiState(isLoggedIn = session != null, uid = session?.uid.orEmpty())
    }

    fun logout() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        sessions.logout()
        _navInfo.value = null
    }
}
