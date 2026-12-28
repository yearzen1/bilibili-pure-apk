# 真机调试与日志

## 适用场景

App 已安装到设备，需要抓日志定位崩溃、播放失败、接口报错等问题。

## 前置条件

- 设备已连接：`adb devices` 显示 `device`（USB 或 `adb connect` 无线连接）
- 包名：`com.bilibili.pure`

## 常用命令

在 PowerShell 中启动应用后执行以下命令。调试预览版时，把 `$package` 改为 `com.bilibili.pure.preview`。应用重启后重新获取进程号。

```powershell
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
$package = "com.bilibili.pure"
$appPid = & $adb shell pidof -s $package
if (!$appPid) { throw "请先启动应用" }
& $adb logcat -d --pid=$appPid -s BiliPure:V AndroidRuntime:E
```

去掉 `-d` 可持续查看日志。进程已经退出时，使用 `& $adb logcat -b crash -d` 查找对应包名。分享前请删去账号、搜索词等个人信息。

## 关键日志与含义

| 关键字 | 含义 |
| --- | --- |
| `search response: code=0` | 搜索接口成功返回 |
| `Player: ERROR_CODE_` | Media3 播放错误代码 |
| `Player: keepScreenOn=true/false` | 播放器是否保持亮屏 |
| `Gesture: seek commit` | 手势松开后提交的目标位置 |

## 验证一次改动的通用流程

1. `adb logcat -c` 清空日志
2. 在设备上复现操作
3. 抓取对应 TAG 日志，确认无 `FATAL EXCEPTION`、`Player: ERROR_CODE_`
4. 需要复现熄屏类问题时，用 `adb shell settings put system screen_off_timeout 15000` 缩短息屏时间，测完还原（`2147483647` 表示永不熄屏）

## 常见问题

| 现象 | 处理 |
| --- | --- |
| `--pid` 为空导致 logcat 报错 | App 未在前台运行，先 `am start -n com.bilibili.pure/.MainActivity` |
| 日志刷屏难以定位 | 用 `-s BiliPure:V` 或 `*:E` 过滤，必要时再配合 `Select-String` 搜索关键字 |
| 无线调试反复断开 | 重新 `adb connect`，或在开发者选项里重新配对 |

## 下一步

- 复现的是接口类问题：[B 站接口防护](../explanation/bilibili-api-defense.md) 里列了 412/403/-352 的判别方法
- 复现的是播放问题：[播放与下载实现](../explanation/playback-and-downloads.md)
