# B 站 API 清单

以下清单按 `BilibiliApi`、`PassportApi` 和 `AuthRepository` 整理。域名缩写：`api` = `api.bilibili.com`，`passport` = `passport.bilibili.com`。

## 视频与搜索

搜索选择「全部时长」时省略 `duration`。值 1–4 依次对应 10 分钟以内、10–30 分钟、30–60 分钟、60 分钟以上。翻页沿用筛选条件。本地建议和访客历史不调用搜索接口。

| 用途 | 端点 | 鉴权/参数 |
| --- | --- | --- |
| 视频搜索 | `api/x/web-interface/search/type` | `search_type=video`、`keyword`、`page`、可选 `order` 和 `duration`，使用 `buvid3` Cookie |
| 视频详情 | `api/x/web-interface/view` | — |
| UP 主视频列表 | `api/x/space/wbi/arc/search` | WBI 签名 |
| 空间合集列表 | `api/x/polymer/web-space/seasons_series_list` | `mid`、`page_num`、`page_size` |
| 合集视频 | `api/x/polymer/web-space/seasons_archives_list` | `mid`、`season_id`、分页与排序 |
| 进度条预览图 | `api/x/player/videoshot` | `cid` 与视频标识 |
| 播放地址（MP4） | `api/x/player/playurl` | `fnval=1` |
| 播放地址（DASH） | `api/x/player/playurl` | `fnval=16` |
| 字幕轨道 | `api/x/player/wbi/v2` | 登录态 |
| 弹幕分段 | `api/x/v2/dm/web/seg.so` | protobuf，`segment_index` 从 1 开始、每段 6 分钟 |
| UP 主信息 | `api/x/web-interface/card` | 弱反爬 |
| UP 主空间（备用） | `api/x/space/acc/info` | 备用接口，优先使用 `card` |

## 评论与笔记

| 用途 | 端点 | 鉴权/参数 |
| --- | --- | --- |
| 笔记正文 | `api/x/article/view` | `id` 为文章编号 |
| 评论列表 | `api/x/v2/reply/main` | 游标分页 |
| 评论回复 | `api/x/v2/reply/reply` | 最多 20 条 |
| 点赞/踩评论 | `api/x/v2/reply/action` | 需 `csrf` |

## 登录与账号

| 用途 | 端点 | 鉴权/参数 |
| --- | --- | --- |
| 二维码生成 | `passport/x/passport-login/web/qrcode/generate` | — |
| 二维码轮询 | `passport/x/passport-login/web/qrcode/poll` | — |
| 极验参数 | `passport/x/passport-login/captcha` | 返回 `gt`/`challenge` |
| 发送短信验证码 | `passport/x/passport-login/web/sms/send` | 手机号与极验结果 |
| 短信登录 | `passport/x/passport-login/web/login/sms` | `tel`、字符串验证码 `code` 和 `captcha_key` |
| 登录公钥 | `passport/x/passport-login/web/key` | 密码登录前获取 |
| 密码登录 | `passport/x/passport-login/web/login` | RSA 加密密码 |
| 设备标识初始化 | `api/x/internal/gaia-gateway/ExClimbWuzhi` | 由 `BilibiliClient` 在初始化时调用 |
| 当前用户信息 | `api/x/web-interface/nav` | 登录态，含 WBI 密钥 |

## 历史、收藏、关注

| 用途 | 端点 | 鉴权/参数 |
| --- | --- | --- |
| 进度上报 | `api/x/v2/history/report` | 登录 + `csrf`，`progress` 单位秒 |
| 观看历史 | `api/x/v2/history` | 登录态 |
| 历史搜索 | `api/x/web-interface/history/search` | 登录态 |
| 收藏夹列表 | `api/x/v3/fav/folder/created/list` | `up_mid`、`pn`、`ps` |
| 收藏夹详情 | `api/x/v3/fav/folder/info` | `media_id` |
| 新建收藏夹 | `api/x/v3/fav/folder/add` | POST，标题、简介、可见性和 `csrf` |
| 编辑收藏夹 | `api/x/v3/fav/folder/edit` | POST，含 `media_id` 与 `csrf` |
| 删除收藏夹 | `api/x/v3/fav/folder/del` | POST，含 `media_ids` 与 `csrf` |
| 收藏夹内容 | `api/x/v3/fav/resource/list` | 登录态 |
| 收藏状态 | `api/x/v2/fav/video/favoured` | 登录态 |
| 收藏/取消收藏 | `api/x/v3/fav/resource/deal` | POST + `csrf` |
| 关注状态 | `api/x/relation` | `attribute`：0 未关注 / 2 已关注 / 6 互粉 |
| 关注/取关 | `api/x/relation/modify` | POST + `csrf` |
| 关注统计 | `api/x/relation/stat` | `vmid` |
| 搜索关注 | `api/x/relation/followings/search` | 关键词与分页 |
| 关注列表 | `api/x/relation/followings` | 分页，仅登录 |

## 约定

- `BilibiliApi` 和 `PassportApi` 定义 Retrofit 接口。`BilibiliClient` 配置共享的 OkHttp 客户端，按目标地址处理请求头。短信和密码登录由 `AuthRepository` 构造表单。
- 需要 `csrf` 的写接口，其值必须等于 `bili_jct` Cookie。
- 需要 WBI 签名的接口路径含 `/wbi/`，拦截器自动注入 `w_rid`/`wts`。
- 本表列出客户端业务接口，未逐一验证线上可用性。

## 相关文档

- 反爬与签名原理：[B 站接口防护](../explanation/bilibili-api-defense.md)
- 登录链路：[登录与极验](../explanation/login-and-captcha.md)
