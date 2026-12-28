package com.bilibili.pure.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModelProvider
import com.bilibili.pure.domain.port.SettingsPort
import com.bilibili.pure.domain.port.WifiPort
import com.bilibili.pure.ui.detail.CommentImageActions
import com.bilibili.pure.ui.update.UpdateFlowState
import kotlinx.coroutines.CoroutineScope

val LocalViewModels = staticCompositionLocalOf<ViewModelProvider.Factory> { error("Missing ViewModel factory") }
val LocalSettings = staticCompositionLocalOf<SettingsPort> { error("Missing settings") }
val LocalWifi = staticCompositionLocalOf<WifiPort> { error("Missing Wi-Fi monitor") }
val LocalCommentImages = staticCompositionLocalOf<CommentImageActions> { error("Missing image actions") }
val LocalUpdateFlow = staticCompositionLocalOf<(CoroutineScope) -> UpdateFlowState> { error("Missing update factory") }
