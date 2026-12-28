# B 站接口防护

接口有两层结果。HTTP 状态码说明网络请求的处理情况，JSON 中的 `code` 表示业务结果。例如 HTTP 412 和 HTTP 200 响应体中的 `code = -412` 走不同的处理路径。单凭错误码通常无法确定服务端拒绝请求的具体原因。

## 网络组件

| 文件 | 职责 |
| --- | --- |
| `data/api/BilibiliApi.kt`、`PassportApi.kt` | 声明业务和登录接口、路径与参数 |
| `data/api/BilibiliClient.kt` | 创建 Retrofit 与 OkHttp 客户端，配置请求头、WBI、会话读取和请求间隔 |
| `data/api/SessionCookieBoundary.kt` | 在网络层逐跳检查 Cookie 的发送范围 |
| `data/api/RetryInterceptor.kt` | 根据请求方法、HTTP 状态码和等待预算判断是否重试 |
| `data/repository/` | 检查业务码、提取数据并转换成领域模型 |

`BilibiliApp` 从 `bili_prefs` 恢复或生成 `buvid3`，创建 `BilibiliClient` 时传入读取当前会话的函数。主客户端使用 HTTP/1.1 和 TLS 1.2，连接和读取超时各为 15 秒。应用的登录接口、图片、播放和视频下载复用这个客户端。WBI 参数查询使用独立的 `navigationClient`，避免查询本身再次触发签名逻辑。

## Cookie 的发送范围

主客户端执行请求时读取当前 `LoginSession`。进度上报还会携带发起请求时的会话标记。如果此时会话已经变化，客户端终止该次请求。

主客户端和 `navigationClient` 都安装了 `SessionCookieBoundary`。OkHttp 在每次网络请求时检查目标，包括重定向后的地址。只有同时满足以下条件时才保留 Cookie。

- 连接使用 HTTPS，端口是 443。
- 主机名恰好是 `api.bilibili.com` 或 `passport.bilibili.com`。

其他目标会移除 `Cookie` 请求头。共享连接池和图片客户端时，CDN 仍然受这条规则约束。

## 请求头选择

| 主客户端请求 | Referer | User-Agent |
| --- | --- | --- |
| 普通业务和登录接口 | `www.bilibili.com` | Android Chrome 120 |
| 空间接口，包含 `/x/space/` 且排除 `acc/info`，或包含 `/web-space/` | `space.bilibili.com` | 桌面 Safari 15.2 |
| 两个 API 主机之外的地址，如视频和图片 CDN | `www.bilibili.com` | Windows Chrome 120 |

业务与空间接口还设置 `Origin`、`Accept` 和 `Accept-Language`。选择请求头和判断是否需要 WBI 签名是两项独立检查。

## WBI 签名

主客户端在 API 请求中匹配 `/wbi/`、`search/type`、`seasons_series_list` 和 `article/view`。`seasons_archives_list` 本身不在匹配条件内。

1. 从 `x/web-interface/nav` 的 `wbi_img` 获取签名所用的两个值，成功获取后在内存中缓存 24 小时。
2. `wbiSign` 整理请求参数，加入秒级时间戳 `wts`，按参数名排序并编码，计算 `w_rid`。
3. 拦截器用签名结果更新查询串。没有可用的签名参数时保留原请求，由仓库处理实际返回结果。

## 请求间隔与重试

`RateLimitInterceptor` 对两个 API 主机参考上一次响应的完成时间，按 300 ms 目标间隔等待。并发请求可以同时通过检查，该逻辑不保证所有请求严格串行。

`RetryInterceptor` 仅对 GET 和 HEAD 请求的 HTTP 429、412 做有限重试，首次请求之外最多再试三次。短信发送、登录、进度上报等 POST 不参与这套重试。

| 响应 | 处理 |
| --- | --- |
| 429，未给出 `Retry-After` | 依次等待 1、2、4 秒 |
| 412，未给出 `Retry-After` | 依次等待 2、4、8 秒 |
| 提供有效的 `Retry-After` | 支持秒数或 HTTP 日期，按指定时间等待 |
| 等待值无效或需等待超过 30 秒 | 将当前响应直接交给调用方 |

等待前关闭上一次响应，等待期间分段检查取消状态。JSON 中的负业务码由仓库处理，不触发上述 HTTP 重试。

## 快速排查

| 现象 | 优先核对 |
| --- | --- |
| 搜索或空间接口返回 `-352`、`-403` | 实际调用的接口、WBI 参数是否可用、业务错误提示 |
| 图片或视频返回 HTTP 403 | 地址是否仍然有效、目标主机、请求头分支 |
| HTTP 412、429 | 请求频率、`Retry-After` 和重试次数 |
| 登录成功后进度没有同步 | 当前会话是否仍有效、是否进入待补传队列 |

排查时保留请求方法、接口名称、状态码即可。不要输出完整 URL、登录凭证、签名参数、验证结果、请求头和响应正文。

## 延伸阅读

- [B 站 API 清单](../reference/api-endpoints.md)
- [登录与极验](login-and-captcha.md)
- [播放与下载实现](playback-and-downloads.md)
