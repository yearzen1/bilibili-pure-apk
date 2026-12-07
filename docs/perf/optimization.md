# 播放器与全应用性能优化（改动 + 回归）

对应基线：[`baseline.md`](./baseline.md)。

## 对照方法

优化前把改动 `git commit` 成检查点，然后 `git checkout <基线提交>` 重新构建安装，
在**同一台设备、同一个视频、同一播放位置（01:10）、弹幕开启**的条件下各测一次，
再切回优化分支重复同一命令。只有同一轮 A/B 的数字才做对比。

> 基线文档里第一次记录的 `CPU 43.2%` 是在视频另一个位置（弹幕更稀疏）采的，
> 与优化后的数字不可比。下表的 `改动前` 列是本轮重新采的。

采集命令（只依赖 adb）：

```powershell
adb -s emulator-5554 shell "dumpsys gfxinfo com.bilibili.pure reset"
# 等 30s
adb -s emulator-5554 shell "top -b -n 3 -d 10 -o PID,%CPU,ARGS | grep com.bilibili.pure"
adb -s emulator-5554 shell "dumpsys gfxinfo com.bilibili.pure"
adb -s emulator-5554 shell "dumpsys meminfo com.bilibili.pure"
```

## 改动清单

### 播放器（P0）

| 改动 | 文件 | 说明 |
| --- | --- | --- |
| 播放位置不再驱动整页重组 | `PlayerScreen.kt` | `observedPositionMs` 改为 `State<Long>` 对象，10Hz 写入只通知订阅者；`SubtitleOverlay` 用 `derivedStateOf` 只在「当前字幕」变化时重组 |
| 缩略图按需解码 | `ThumbnailLoader.kt`、`PlayerScreen.kt` | 不再把 2400x1350 雪碧图整张解码进内存，改为缓存压缩字节 + `BitmapRegionDecoder` 只解当前帧 480x270；decoder 按 URL 复用（避免每次重新解析 JPEG），解码串行化 |
| 拖动预览防抖 | `PlayerScreen.kt` | 目标帧变化后等 100ms 再解码，拖动过程中的中间帧不再各解一次 |
| 控制栏减少无效布局 | `PlayerControlBar.kt` | `setText`/`setVisibility` 只在值变化时写，避免每次 update 触发 `requestLayout` |
| 弹幕渲染计划移出主线程 | `DanmakuOverlay.kt` | 轨道分配 + `Paint.measureText`（2505 条/段）改到 `Dispatchers.Default` |
| 弹幕绘制不再每帧分配 | `DanmakuOverlay.kt` | 文字基线偏移在构建计划时算好，`drawScroll`/`drawFixed` 不再每帧读 `fontMetrics` |
| 弹幕 segment 解析离开主线程 | `BilibiliRepository.kt` | `body.bytes()` → `Dispatchers.IO`，protobuf 解析 → `Dispatchers.Default` |
| 本地字幕/弹幕读文件离开主线程 | `PlayerViewModel.kt` | 本地分 P 的字幕 sidecar 扫描与弹幕 JSON 读取整体在 `Dispatchers.IO` |
| protobuf 解析零拷贝 | `DanmakuProtoParser.kt` | 嵌套消息用「原数组 + 窗口」游标，文本按 offset 直接解码，不再每个元素 `copyOfRange` |

### 全应用（P1）

| 改动 | 文件 | 说明 |
| --- | --- | --- |
| 表情正则提常量 | `CommentText.kt` | 原每次重组都 `Regex("\\[[^\\]]+\\]")` |
| 日期格式化缓存 | `TextUtils.kt` | `SimpleDateFormat`/`Calendar` 按线程缓存，列表里每条卡片不再 new 两个对象 |
| 图片淡入关闭 | `BilibiliApp.kt` | 全局 Coil `crossfade(true)` → `false`，列表滚动不再持续申请淡入动画帧 |
| 启动任务延后 | `MainActivity.kt` | 补报进度延迟 1.5s 并放到 IO 线程，不再与首帧抢主线程/网络 |
| 常用模型标记不可变 | `Models.kt`、`Danmaku.kt`、`PlayerViewModel.kt` | `DanmakuItem`/`SubtitleCue`/`VideoShot`/`PlayerUiState` 加 `@Immutable`，减少无谓重组 |

## 结果

### 弹幕播放 30s（同一视频、01:10、2505 条/段）

| 指标 | 改动前 | 改动后 |
| --- | --- | --- |
| 进程 CPU | 49.0 / 50.0 / 52.0 % | 46.4 / 47.9 / 48.0 % |
| Total frames | 1227 | 1226 |
| Janky frames | 0（0%） | 0（0%） |
| p50 / p90 / p99 | 5 / 6 / 8 ms | 5 / 6 / 7 ms |
| TOTAL PSS | 242.8 MB | **232.4 MB** |
| Native Heap | 37.7 MB | **32.3 MB** |
| Java Heap | 32.0 MB | 30.5 MB |

### 进度条拖动预览 15 次

| 指标 | 改动前 | 改动后（初版） | 改动后（加防抖/decoder 复用） |
| --- | --- | --- | --- |
| PSS 变化 | 239.9 → 254.3（+14.4 MB） | 229.8 → 282.0（+52.2 MB） | 232.3 → 247.0（+14.7 MB） |
| Native Heap 峰值 | 41.8 MB | 72.4 MB | 32.3 MB |
| p99 | 22 ms | 23 ms | 22 ms |
| Janky | 1.17% | 1.43% | 1.75% |

初版按需解码把「一张大图」换成了「拖动时每帧解一小块」，短时间产生大量
Bitmap 垃圾，PSS 峰值反而更高；加 100ms 防抖 + decoder 复用后回到基线水平，
且不再有 2400px 整图解码（日志里 `ThumbnailLoader: decoded 2400x1350` 不再出现）。

### 列表滚动 12 次（各 2 轮）

| 轮次 | 改动前 | 改动后 |
| --- | --- | --- |
| 第 1 轮 | 6.78%（p99 53 ms） | 6.76%（p99 48 ms） |
| 第 2 轮 | 0.92%（p99 32 ms） | 3.11%（p99 36 ms） |

两轮方差已经覆盖了两边的差异，**该场景测不出收益**，只用于确认没有劣化。

### 冷启动（`am start -W` TotalTime，5 次）

| 指标 | 改动前 | 改动后 |
| --- | --- | --- |
| median | 1007 ms | 1008 ms |
| p90 | 1486 ms | 1044 ms |

首帧任务延后没有改变冷启动时间，也没有劣化。

## 验证记录

- 弹幕解析线程：`getDanmakuSegment: parsed on DefaultDispatcher-worker-3`（tid ≠ pid），确认不在主线程。
- 雪碧图：进播放页与拖动后日志中不再出现整图解码；预览卡片能正常显示对应帧（截图 `04:02 / 04:26 +20s`）。
- 单元测试：`./gradlew :app:testDebugUnitTest` 全绿（含 `DanmakuProtoParserTest`、`TextUtilsTest`、`ThumbnailLogicTest`）。

## 未验 / 后续

- 真机（非模拟器）：本轮全部数据来自 x86_64 模拟器，帧率噪声大；CPU 绝对值不可外推。
- release 构建：仓库未配置签名，只能比较 debug vs debug；R8 后的真实收益未验。
- 弹幕密集时的「轨道分配」后台线程化只验证了不卡顿，未单独量化 `buildRenderPlan` 的耗时。
- `RateLimitInterceptor` 目前是「上一次请求完成后才开始计时」，并发时仍可能突破 300ms 间隔，未改动。
- 列表滚动没有可测收益，若要继续优化需要先用 Macrobenchmark 建立更稳定的基线。
