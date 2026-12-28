# 播放与下载实现

## 为什么播放用 DASH、下载用渐进式

`x/player/playurl` 在项目里有两种用法。

| 形态 | 参数 | 使用的数据 | 用途 |
| --- | --- | --- | --- |
| DASH | `fnval=16` | `dash.video`、`dash.audio` 等轨道和画质标签 | 在线播放、准备下载画质选项 |
| 渐进式 | `fnval=1` | `durl` 的首个地址 | 下载 MP4，省去转封装 |

`PlaybackRepository` 负责请求和数据转换。`domain.player` 中的 `VideoQualities` 只列出有可用地址的视频轨，优先沿用服务端画质排序，同一画质选择码率较低的轨道。`selectMedia` 优先选择 DASH 视频和可用音轨，常规音频为空时尝试 FLAC。没有可用视频轨时可以回退到响应里的渐进式地址。

`Media3Playback` 用 `ProgressiveMediaSource` 创建媒体源，有独立音轨时交给 `MergingMediaSource` 合并。切换画质从已有轨道中选择，重建媒体源时保留同一分 P 的播放位置。

## 选集和播放页状态

在详情页点击封面后，`DetailScreen` 嵌入 `PlayerScreen`。切换全屏时保留播放会话。在线媒体时长已知且播放位置达到 5 秒后，本机记录按 BVID 去重并置顶。清空本机列表会保留分 P 续播位置和云端历史。

1. `PlayerViewModel.load()` 建立播放列表。在线由 `onlinePlaylist` 依次查找指定的 `cid`、上次观看的分 P 和首集。离线由 `localPlaylist` 筛选同一 BVID 的已完成记录并按分 P 排序。用户点选的本地记录已删除时显示错误，避免误播其他集。
2. `selectPage()` 读取目标分 P 的续播位置。在线加载播放地址、字幕轨和缩略图，离线通过 `LocalPlaybackAdapter` 打开文件。`PlaybackRequests` 为分 P 和字幕分别记录请求代次，即使按 A → B → A 切换，第一次 A 的迟到响应也不能覆盖当前结果。
3. `Media3Playback.bind()` 记录实际绑定的 `BoundEpisode(aid, cid)`。同一分 P 重载沿用播放器当前位置，切换分 P 则使用目标分 P 的续播位置。加载失败保留选集和重试目标。
4. 播放结束时核对绑定的分 P 和媒体地址，再决定是否自动进入下一 P。播放页销毁时提交最后的位置并释放播放器。

`PlayerScreen` 根据 `inlineLayout` 决定初始布局。详情页传入内嵌布局，进入全屏后按返回键可回到详情页。全屏锁定时，第一次返回先解锁。独立播放页未传入内嵌布局，默认横屏全屏，隐藏系统栏。`rememberMedia3Playback` 在页面内复用播放器，切换全屏不需要新建 Activity。

## 网络与播放控制

`PlaybackAccess` 管理本次播放的移动网络确认。启用「仅 WiFi 播放」后，在线播放在离开 WiFi 且未获确认时暂停并停止预缓冲。按钮、双击、重试和自动切 P 都会检查网络，硬件播放键也会触发检查。恢复 WiFi 会清除临时授权，因网络暂停的播放可以继续，手动暂停的播放保持暂停。本地视频无需移动网络确认。

| 操作 | 行为 |
| --- | --- |
| 单击 | 显示或隐藏控制栏 |
| 双击 | 左侧 30% 快退 10 秒，中间播放或暂停，右侧 30% 快进 15 秒 |
| 水平拖动 | 整屏宽度对应 90 秒，松手时提交目标位置 |
| 长按 | 临时倍速，松手恢复按钮选择的倍速 |
| 左侧或右侧竖滑 | 分别调整亮度和媒体音量 |

`PlayerControlBar` 管理控制栏按钮，`SpeedController` 区分常用倍速和长按临时倍速。`KeepScreenOnLogic.kt` 中的 `shouldKeepScreenOn` 仅在常亮开关开启、有播放意图且状态既非空闲也非结束时返回真。默认关闭，开启后缓冲时仍常亮。实现使用 `PlayerView.keepScreenOn`。

## 字幕和弹幕

- **在线字幕**  `getPlayerInfo(aid, cid)` 返回 `subtitle.subtitles`。以 `//` 开头的地址补上 `https:`。字幕正文 `body` 里的 `from` 和 `to` 以秒计，`SubtitleOverlay` 通过 `SubtitleParser.findCurrentCue` 二分查找当前字幕。
- **字幕偏好**  语言、开关和拖拽偏移通过 `PlaybackPreferencesAdapter` 交给 `SubtitlePreferenceManager`，按视频和分 P 保存。
- **在线弹幕**  按分段请求，`DanmakuProtoParser` 解析响应。同一 `cid` 和分段的重复请求会去重。
- **离线播放**  `DownloadSidecars` 保存字幕和弹幕附属文件。`LocalPlaybackAdapter` 打开本地视频时读取附属文件，切换字幕复用已读内容。缺少附属文件时仍可播放视频。

## 下载

```text
详情页 → DownloadActions.prepare / submit → DownloadQueue
    → DownloadManager → DownloadQueueCoordinator
    → 保存待处理任务 → 启动 DownloadService
    → 按分 P 解析渐进式地址 → transferVideo → TransferPlan
```

- **入队**  单 P 与批量下载共用队列。`DownloadListStore` 保存任务记录，同一 BVID 与 `cid` 只保留一个任务。恢复断点要求画质一致。前台服务启动失败时，本批任务回到暂停状态。
- **调度**  同一批次依次解析各分 P 的地址，传输由 `DownloadTransferGate` 限制为最多三个并发任务。开启「仅 WiFi 下载」时，失去 WiFi 会暂停任务。
- **文件**  视频存放在应用专属外部文件目录的 `downloads/` 下。新任务使用独立文件名。旧版已完成记录沿用原路径，共用文件保留到最后一个引用删除。无法确定归属的共享断点改为独立路径重新下载。
- **恢复**  进程重启后，待处理和下载中的记录转为暂停。用户从「我的下载」恢复时重新解析播放地址，沿用有效断点。

### 续传响应校验

`DownloadHttpTransfer.kt` 发起请求，`DownloadTransfer.kt` 中的 `TransferPlan` 在写文件前校验响应。明确返回文本、JSON 等错误文档时停止传输。

| 续传响应 | 处理 |
| --- | --- |
| HTTP 206 | 核对 `Content-Range` 起点、终点、长度和已知总长，写入前再次确认本地文件长度 |
| HTTP 200 | 按完整文件处理。已有断点时先写替换文件，校验完成再覆盖 |
| HTTP 416 | 关闭原响应，去掉 `Range` 再请求一次 |
| 其他异常响应 | 标记失败，避免把错误内容追加到视频 |

## 观看进度

`Media3Playback.reportBoundPosition()` 读取当前绑定媒体的位置和时长。播放中每 30 秒提交一次，暂停、手动切 P、播放结束、播放器错误和退出页面也会触发提交。没有绑定媒体、`aid` 为零或位置非正时跳过。`PlayerViewModel` 把毫秒转换为秒，再交给 `PlaybackPreferencesAdapter`。

### 本地续播

时长已知且大于零时，`PlaybackProgressManager` 按 `aid` 和 `cid` 保存位置。进度不足 5 秒不写入，达到时长的 95% 后移除该分 P 的续播位置。读取时兼容旧版单条进度记录。本地续播无需登录。

### 服务端上报和补传

`BilibiliApp` 在应用协程作用域内调度 `ProgressSync`，退出页面后最后一次上报仍可继续。未登录时跳过服务端上报。

1. `ProgressSync` 使用互斥锁串行处理上报和补传。`HistoryRepository` 使用该会话的 CSRF 令牌调用 `POST x/v2/history/report`。
2. 当前会话上报成功时移除对应待补传项，失败时由 `PendingReportManager` 保存。队列按 `aid` 和 `cid` 去重，最多 20 条。
3. `MainActivity` 启动后的延迟任务和 `PlayerViewModel` 初始化都会触发补传。按时间从新到旧发送，遇到首个失败就停止。
4. 请求前后检查会话对象身份。退出或切换账号时清理队列，旧会话的迟到响应不能删除或写入新会话的记录。

## 观看历史和分 P

普通历史中，`duration` 表示视频总时长，`progress` 是当前分 P 内的位置。展示分 P 进度时优先使用 `page.duration` 作为分母。

`LoadHistoryPage` 根据关键词选择普通历史或 `GET x/web-interface/history/search`。搜索返回的 `HistorySearchItem` 通过 `asPlayableHistory()` 过滤缺少 BVID 的记录，并转换为页面使用的 `HistoryItem`。`HistoryPager` 区分两种查询的分页状态，清空关键词后恢复普通历史。

## 图片缓存

`BilibiliApp.newImageLoader()` 配置 Coil 使用共享 OkHttp 客户端，内存缓存上限 16 MiB，磁盘缓存上限 50 MiB。评论 GIF 根据系统版本选择解码器，大图查看使用 Telephoto。

## 相关文档

- [架构说明](architecture.md)
- [B 站接口防护](bilibili-api-defense.md)
- [项目结构](../reference/project-structure.md)
