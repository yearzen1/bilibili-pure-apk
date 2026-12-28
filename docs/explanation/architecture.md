# 架构说明

## 模块和依赖方向

项目的主链路是「搜索 → 详情 → 播放」。在线和离线播放共用播放器，分别从网络接口和本地下载记录中获取视频。Gradle 工程有两个模块，依赖方向为 `:app → :domain`。

| 模块 | 负责什么 | 依赖边界 |
| --- | --- | --- |
| `:domain` | 领域模型、业务接口、选集与画质规则、下载任务状态、进度补传等 | Kotlin/JVM 和协程，独立于 Android、Compose、Retrofit、OkHttp 和 Gson |
| `:app` | 页面、ViewModel、网络与本地存储、播放器、前台服务，以及这些对象的装配 | 实现领域接口，处理 Android 生命周期和外部数据格式 |

以搜索为例，调用方向和接口实现关系如下。

```text
SearchScreen → SearchViewModel → SearchPager → SearchPort  (:domain)
                                                  ↑ 实现
                          BilibiliApi ← SearchRepository  (:app)
```

- 页面收集状态、发送用户操作。ViewModel 通过构造参数取得业务接口或用例。`ui` 不引用 `data`，`data` 也不引用 `ui`。
- `data/api` 描述接口和网络行为。`data/model` 中的传输模型保留 Gson 字段名、接口包装和兼容解析。仓库检查响应，再通过 `toDomain()` 等转换得到 `domain.model` 对象。例如 `SearchRepository` 将搜索响应转换为视频列表与总页数，页面无需处理 `numPages` 或 `video_review`。
- `requestResult` 将普通异常转为 `Result.failure`，遇到协程取消时继续抛出。`ArchitectureTest` 检查模块和包的依赖边界，`DomainMappingTest` 用 JSON 样例检查字段转换。

## 对象从哪里来

1. `BilibiliApp` 持有应用级的 `SessionStore`、`BilibiliClient`、设置、网络状态、下载管理器和进度同步器。图片加载器也使用应用的网络客户端。
2. `AppGraph` 将仓库、本地适配器、业务用例接到 `viewModelFactory`。例如详情页的 `DownloadActions` 使用下载队列和画质查询函数，播放器使用 `PlaybackPort`、`LocalPlaybackPort` 和 `PlaybackPreferencesPort`。
3. `MainActivity` 建立 Compose 导航，通过 `LocalViewModels` 提供工厂，并提供设置、WiFi 状态、评论图片操作和更新流程工厂。ViewModel 随导航栈条目管理，页面退出后下载与进度同步仍可继续。

## 状态和并发

- **列表**  `QueryRunner` 在提交新查询时取消旧任务，回写前再次检查任务是否有效。`SearchPager` 分开保存输入框和已提交关键词，翻页沿用已提交条件。`HistoryPager` 单独保存普通历史，`LoadHistoryPage` 根据关键词选择接口。
- **详情**  评论翻页按当前视频、排序和请求代次判断结果归属，`domain.detail.CommentPageState` 表示翻页状态。自动加载失败后等待用户手动重试。
- **登录**  `LoginAttempts` 限制同一登录页只有当前有效尝试可以提交一次。`SessionStore` 持久化凭证，每次登录建立新的会话对象。
- **播放**  `PlaybackRequests` 区分分 P 和字幕请求。`Media3Playback` 记录真正交给播放器的 `BoundEpisode`，切换期间仍按原媒体归属保存位置。
- **下载与补传**  下载任务先入持久化队列，再解析地址和写文件。`ProgressSync` 串行处理上报和补传，使用会话对象身份检查结果归属。

## 技术栈与取舍

| 领域 | 选择 | 考虑 |
| --- | --- | --- |
| UI 与导航 | Jetpack Compose、Material3、Navigation Compose | 单 Activity 路由由 `Routes` 描述，窗口宽度决定导航布局，详情页内嵌与全屏共用播放器 |
| 视频 | Media3 ExoPlayer 1.4.1 | 在线可合并 DASH 音视频轨，下载使用渐进式地址，省去本地转封装 |
| 网络 | Retrofit、OkHttp 4.12 | 集中配置请求头、会话 Cookie 范围和有限重试 |
| 图片 | Coil 2.6、Telephoto 0.12 | 支持评论 GIF、大图缩放和拖拽 |
| 登录 | ZXing 3.5、WebView | 原生生成二维码，短信和密码登录按需打开极验 |
| 下载 | OkHttp、前台服务与通知 | 进程重启后保留任务，用户可以手动恢复 |

## 数据放在哪里

| 位置 | 内容 |
| --- | --- |
| `bili_prefs` | 登录凭证、搜索历史、本地分 P 进度、字幕偏好和待补传队列 |
| `bili_settings` | 外观、播放、弹幕、网络限制等设置，由 `AppSettings` 读写 |
| `bili_downloads` | 下载元数据，由 `DownloadListStore` 管理 |
| 应用专属外部文件目录 | `downloads/` 存视频及附属文件，`updates/` 存安装包，卸载时随应用清理 |

本地续播和服务端历史分别处理。补传由主界面启动后的延迟任务和播放页 ViewModel 初始化触发，未使用 WorkManager。应用进程退出后，队列等到下次触发再处理。

## 延伸阅读

- [项目结构与测试入口](../reference/project-structure.md)
- [登录与极验](login-and-captcha.md)
- [B 站接口防护](bilibili-api-defense.md)
- [播放与下载实现](playback-and-downloads.md)
