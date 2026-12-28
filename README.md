# Bilibili Pure APK

BiliPure 是一款轻量级第三方 Bilibili Android 客户端，支持 Android 7.0 及以上版本。打开应用即可搜索视频，点击详情页封面开始播放。没有推荐流和广告。

[下载最新版](https://github.com/yearzen1/bilibili-pure-apk/releases/latest) · [安装与升级](docs/how-to/install-and-update.md) · [问题反馈](https://github.com/yearzen1/bilibili-pure-apk/issues) · [文档导航](docs/README.md)

## 安装或升级到 v2.0.2

- **首次安装**　用 Android 设备下载 [bilibili-pure-apk-v2.0.2.apk](https://github.com/yearzen1/bilibili-pure-apk/releases/download/v2.0.2/bilibili-pure-apk-v2.0.2.apk)，打开文件并按系统提示安装。
- **已有旧版**　在设置中选择「检查更新」，或打开上面的 APK 覆盖安装。请保留原应用，卸载会清除应用私有数据和离线视频。
- **确认版本**　打开「我的 → 设置 → 其他」，「检查更新」右侧应显示 `v2.0.2`。如果看到「界面预览版」，请打开普通版 BiliPure。

## 能做什么

- **导航**：窄屏底部导航，宽屏侧栏与分栏详情
- **搜索**：5 种排序、时长筛选、本地建议、搜索历史与继续观看
- **详情**：多 P 选集、合集、收藏夹选择、关注 UP 主、评论（GIF/表情/图片查看/笔记）
- **播放**：详情页内嵌播放、全屏锁定、DASH 多画质切换、0.5x–3.0x 倍速、手势控制、AI/CC 字幕、全屏状态栏、屏幕常亮开关
- **下载**：多分 P 批量下载、渐进式 MP4、暂停/续传/删除、前台服务通知、应用私有目录免权限、本地播放
- **账号**：扫码/短信/密码登录、观看历史（心跳上报+离线补传）、我的收藏、关注列表
- **其他**：深色模式、应用内更新、用户反馈邮件

完整功能与设置项清单见 [功能清单](docs/reference/features.md)。

## 从源码构建

使用 JDK 17 和 Android SDK 34。先将 `ANDROID_HOME` 指向仓库内的 `android-sdk/`，或在本机 `local.properties` 中指定相同路径。SDK 需自行安装。

| 环境 | 构建命令 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleDebug` |
| Linux / macOS | `./gradlew :app:assembleDebug` |

APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。如需与已安装的发布版并存，可按[构建与安装](docs/how-to/build-and-install.md)生成预览包。

## 开发文档

- [真机调试与日志](docs/how-to/debug-on-device.md)
- [项目结构](docs/reference/project-structure.md)与[架构说明](docs/explanation/architecture.md)
- [B 站 API 清单](docs/reference/api-endpoints.md)
- [播放、下载与进度同步](docs/explanation/playback-and-downloads.md)

## 免责声明

本项目仅供学习与个人使用，与哔哩哔哩官方无关，不得用于商业用途。所有数据来自 B 站公开 Web 接口，接口可能随时变更导致功能失效。

## 许可

[MIT](LICENSE) © 2026 yearzen1
