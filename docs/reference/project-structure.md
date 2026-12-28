# 项目结构

根目录的 `settings.gradle.kts` 包含 Android 应用 `:app` 和 Kotlin/JVM 模块 `:domain`。两者使用包名前缀 `com.bilibili.pure`，`app/build.gradle.kts` 通过 `implementation(project(":domain"))` 声明依赖。

## 包结构

```text
domain/src/main/kotlin/com/bilibili/pure/domain/
├── model/              # 搜索、视频、评论、下载等领域模型
├── port/               # 业务仓库、会话、设置和网络状态接口
├── auth/               # 扫码回调解析、登录尝试管理
├── search/             # 最近搜索、搜索历史接口
├── lists/              # 历史查询与可播放记录转换、收藏夹封面
├── detail/             # 评论分页、收藏规则
├── player/             # 播放列表、画质、请求归属、本地播放与偏好接口
├── progress/           # 进度同步、待补传队列规则
├── download/           # 下载用例、队列接口与任务状态
├── update/             # 更新检查和下载接口
└── RequestResult.kt    # 异常转 Result，保留协程取消语义

app/src/main/java/com/bilibili/pure/
├── BilibiliApp.kt      # 应用级依赖、网络监听、Coil、进度同步
├── AppGraph.kt         # 仓库和用例装配、ViewModel 和更新流程工厂
├── MainActivity.kt     # Compose 导航、依赖提供、延迟补传
├── data/
│   ├── api/            # Retrofit 接口、HTTP 客户端、Cookie 边界、重试
│   ├── model/          # Models.kt 接口模型与各业务的 *Mapping.kt
│   ├── repository/     # 业务接口实现、响应检查和数据转换
│   ├── local/          # 会话、偏好、搜索历史、续播、补传和 WiFi 监听
│   ├── player/         # 本地文件与播放偏好适配器
│   ├── danmaku/        # 弹幕协议解析、离线文件读写
│   ├── download/       # 下载队列、文件传输、前台服务与通知
│   └── update/         # 版本检查、APK 下载和安装
├── ui/
│   ├── navigation/     # Screen、Routes
│   ├── common/         # AdaptiveUi.kt、依赖提供与共享组件
│   ├── search/ detail/ channel/ history/ favorites/ following/
│   ├── player/         # 播放页、Media3、控制栏、手势、字幕和弹幕
│   ├── login/          # 扫码、短信、密码和极验
│   ├── downloads/ profile/ settings/ theme/
│   └── update/         # 更新流程状态和对话框
└── util/               # 字幕查找、文本和时长格式化
```

## 从哪里开始读

以下路径分别相对于上面的 `domain/` 包和应用包。跨层改动可以沿着「页面 → 接口 → 实现」查看，依赖装配统一从 `AppGraph.kt` 进入。

| 功能 | 领域模块 | 应用模块 |
| --- | --- | --- |
| 网络与会话 | `port/SessionPort.kt`、`auth/LoginAttempts.kt` | `data/api/BilibiliClient.kt`、`data/api/SessionCookieBoundary.kt`、`data/local/SessionStore.kt` |
| 搜索与历史 | `search/RecentSearches.kt`、`lists/LoadHistoryPage.kt` | `ui/search/SearchPager.kt`、`ui/history/HistoryViewModel.kt` |
| 详情与评论 | `detail/DetailPolicy.kt`、`port/CommentPort.kt` | `ui/detail/DetailViewModel.kt`、`data/repository/CommentRepository.kt` |
| 播放 | `player/PlaybackPolicy.kt`、`player/PlaybackPorts.kt` | `ui/player/PlayerViewModel.kt`、`ui/player/Media3Playback.kt`、`data/player/LocalPlaybackAdapter.kt` |
| 进度 | `progress/ProgressSync.kt`、`progress/PendingReportLogic.kt` | `data/player/PlaybackPreferencesAdapter.kt`、`data/local/PendingReportManager.kt` |
| 下载 | `download/DownloadActions.kt`、`download/DownloadPolicy.kt` | `data/download/DownloadManager.kt`、`data/download/DownloadQueueCoordinator.kt`、`data/download/DownloadTransfer.kt` |
| 应用内更新 | `update/UpdateContracts.kt` | `ui/update/UpdateFlow.kt`、`data/update/UpdateChecker.kt`、`data/update/UpdateDownloader.kt` |

## 关键数据流

### 搜索 → 详情 → 播放

```text
SearchScreen → SearchViewModel → SearchPager → SearchPort
    → SearchRepository → BilibiliApi → 接口模型 → toDomain()
点击结果 → Routes.detail → DetailViewModel
点击详情页封面 → DetailScreen → PlayerScreen → PlayerViewModel → PlaybackPort
    → selectMedia → Media3Playback.bind → ExoPlayer
```

`data/repository` 中的 Auth、Search、Playback、History、Comment、Channel、Favorite 七个仓库分别实现对应的 `*Port`。修改接口返回字段时，先看 `data/model/Models.kt` 和对应的 `*Mapping.kt`。页面使用的 `QualityOption` 和任务记录 `DownloadInfo` 位于 `domain.model`。

### 下载与本地播放

```text
详情页 → DownloadActions → DownloadQueue.startBatchDownload()
    → DownloadManager → DownloadQueueCoordinator
    → 持久化任务 → 启动前台服务 → 解析地址 → 校验响应并写文件
我的下载 → Routes.downloadPlay → LocalPlaybackAdapter → Media3Playback
```

### 观看进度

```text
Media3Playback.reportBoundPosition() → PlayerViewModel.reportProgress()
    → PlaybackPreferencesAdapter
        ├── PlaybackProgressManager 保存本地续播位置
        └── BilibiliApp → ProgressSync → HistoryRepository.reportProgress()
                                       → PendingReportManager 管理待补传记录
```

### 应用内更新

`UpdateFlowState` 通过更新接口检查版本。`UpdateDownloader` 按发布版本定位安装包，检查文件大小、包名和版本名。需要下载时写入应用专属的 `updates/` 目录，安装前再次检查本地包和安装权限，通过 FileProvider 交给系统安装器。

## 自适应导航与本机历史

`AdaptiveUi.kt` 根据窗口宽度选择导航布局。`Navigation.kt` 定义底栏和侧栏入口。`AppGraph` 创建 `RecentVideoStore`，按当前用户读写本机观看记录，供搜索首页、历史页和「我的」使用。

## 测试

- `domain/src/test/kotlin/` 覆盖业务规则、请求归属、选集、下载与补传等逻辑。
- `app/src/test/java/` 覆盖依赖边界、字段转换、ViewModel、网络和文件适配器等。真实播放、WebView、系统通知和安装流程仍需在 Android 环境验证。

在仓库根目录运行 JVM 测试，Windows 使用 `gradlew.bat`。

```bash
./gradlew :domain:test :app:testDebugUnitTest
```

## 相关文档

- [架构说明](../explanation/architecture.md)
- [B 站 API 清单](api-endpoints.md)
- [播放与下载实现](../explanation/playback-and-downloads.md)
