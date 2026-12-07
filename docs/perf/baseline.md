# 性能基线与回归记录

同一台设备、同一构建类型（debug）前后各测一次，做**相对**比较。绝对值只用于判断量级。

## 环境

| 项 | 值 |
| --- | --- |
| 设备 | Android 15 / API 35 / x86_64 模拟器（ABR-AL80，1080x1920，280dpi） |
| 构建 | `:app:assembleDebug`（debuggable，含 Compose debug 开销与日志） |
| 包名 | `com.bilibili.pure` |
| 样本 | 搜索列表滚动、播放器 1080P 弹幕播放、进度条拖动预览 |

## 采集命令

```powershell
./tools/perf/measure.ps1 -Serial emulator-5554 -Command coldstart -Runs 5
./tools/perf/measure.ps1 -Command gfx-reset
./tools/perf/measure.ps1 -Command gfx -Runs 30
./tools/perf/measure.ps1 -Command mem
```

## 基线（改动前，2026-12-07）

### 冷启动（`am start -W` TotalTime）

| run1 | run2 | run3 | run4 | run5 | median | p90 |
| --- | --- | --- | --- | --- | --- | --- |
| 1486 | 1007 | 954 | 1068 | 990 | **1007 ms** | 1486 ms |

> run1 含安装后首次启动的系统预热，比较时以 median 为准。

### 搜索列表连续滚动 12 次

| 指标 | 值 |
| --- | --- |
| Total frames | 329 |
| Janky frames | 30（9.12%） |
| p50 / p90 / p95 / p99 | 7 / 29 / 42 / 73 ms |
| Slow UI thread | 30 |

### 播放器播放 30s（无弹幕，1080P）

| 指标 | 值 |
| --- | --- |
| Total frames | 1826 |
| Janky frames | 1（0.05%） |
| p50 / p90 / p99 | 5 / 5 / 7 ms |
| 进程 CPU | 43.3–44.0% |
| TOTAL PSS | 191 MB |

### 播放器播放 30s（弹幕开启，分段 1：2505 条 / 291KB）

| 指标 | 值 |
| --- | --- |
| Total frames | 1808 |
| Janky frames | 3（0.17%） |
| p90 / p95 / p99 | 5 / 6 / 8 ms |
| 进程 CPU | 43.2% |
| TOTAL PSS | 229 MB |

> 这条 CPU 读数是在视频另一个位置（弹幕更稀疏）采的，与优化后的数字不可比。
> 正式对照见 [`optimization.md`](./optimization.md)，那里做了同一位置的前后 A/B。

弹幕分段解析发生在主线程（logcat 线程号 = 主线程）：`getDanmakuSegment ... bytes=291752 items=2505`。

### 进度条拖动预览 15 次（1 张 2400x1350 雪碧图）

| 指标 | 值 |
| --- | --- |
| Total frames | 549 |
| Janky frames | 6（1.09%），legacy 16.76% |
| p90 / p95 / p99 | 18 / 19 / 22 ms |
| TOTAL PSS | 240 MB → 279 MB（+38 MB），静置后 262 MB |
| Native Heap | 20.7 MB → 47.0 MB |

### 多视频累计（同进程播放 3 个视频后）

| 指标 | 值 |
| --- | --- |
| TOTAL PSS | 242 MB（首个视频播放时为 191 MB） |

## 关键结论

1. 帧耗时不是本机主要瓶颈（p99 ≤ 8ms），但**主线程反复做无用功**：播放时 `PlayerContent` 以 10Hz 重组，原生控制栏随之 10Hz 写文本。
2. 内存是明确问题：雪碧图按 2400px 全宽解码（6.5MB/张），UI 层 Map 只增不减；拖动预览后 Native Heap 翻倍，静置不回落到基线。
3. 弹幕解析（读 body + protobuf + 排序）跑在主线程；轨道分配与 `Paint.measureText` 在组合阶段同步执行。
4. 冷启动与列表滚动噪声大，不作为主要验收项，只做不劣化校验。
