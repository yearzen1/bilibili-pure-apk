# 登录与极验

## 三种登录方式

登录页默认打开扫码标签。`LoginViewModel` 通过 `AuthPort` 发起请求，`AppGraph` 注入 `AuthRepository` 和实现 `SessionPort` 的 `SessionStore`。

| 方式 | 入口 | 需要的操作 |
| --- | --- | --- |
| 扫码 | `qrcode/generate`、`qrcode/poll` | 用已登录设备扫码并确认 |
| 短信 | `sms/send`、`login/sms` | 完成极验，获取并输入短信验证码 |
| 密码 | `web/key`、`web/login` | 完成极验，客户端按接口要求加密密码后提交 |

`PassportApi` 负责申请二维码、轮询、获取极验参数、发送短信和获取登录公钥。短信和密码的最终表单由 `AuthRepository` 用 OkHttp 提交，以便同时读取响应正文和 `Set-Cookie`。

## 三条链路的共同终点

| Cookie | 用途 |
| --- | --- |
| `SESSDATA` | 会话凭证 |
| `bili_jct` | 写接口使用的 CSRF 令牌 |
| `DedeUserID` | 用户 UID |

扫码从回调 URL 读取这三个值，短信和密码从响应头读取。提交前，`LoginViewModel` 检查协程仍有效，`LoginAttempts` 核对尝试代次，`SessionStore` 检查三个值都非空白后才写入 `bili_prefs`。同一登录页只提交一次成功结果，`LoginScreen` 通过 `consumeSuccess()` 消费跳转，避免页面重建时重复跳转。

每次登录都会创建新的 `LoginSession`，即使重新登录同一账号，旧会话的进度请求也不能修改新会话的补传队列。切换账号时清除原账号待补传记录。退出登录会清除本地登录凭证、待补传记录和 WebView Cookie。

## 扫码登录时序

```text
generateQRCode() → 用返回的 url 生成二维码
   ↓ 等待 1500 ms 后使用 qrcodeKey 轮询
0      → 从回调 URL 读取凭证，尝试提交会话
86090  → 显示已扫码，等待确认并继续轮询
86038  → 显示二维码过期，等待用户重试
```

二维码生成和轮询属于同一协程。切换标签、点击返回或重试时，旧尝试失效并取消二维码任务。重新进入扫码标签会申请新的二维码。`qrLoginCookies` 先拆分原始查询串，再对选中的字段解码一次，保留凭证中经过编码的分隔符。

## 极验（Geetest）集成

1. 通过 `x/passport-login/captcha` 获取本次验证的 `token`、`gt` 和 `challenge`。
2. `GeetestCaptcha` 使用 `loadDataWithBaseURL` 加载内嵌 HTML，用接口返回的 `gt` 和 `challenge` 初始化验证。
3. 验证成功时，网页通过 `prompt` 将结果交给 `WebChromeClient.onJsPrompt`。原生侧按首个冒号分开消息类型和 JSON，读取 `geetest_challenge`、`geetest_validate` 和 `geetest_seccode`。
4. 三个字段齐全后才回调。发短信或提交密码时使用极验完成后返回的 `geetest_challenge`，初始化参数只用于发起挑战。

**短信验证码**从输入框到表单 `code` 字段始终按字符串传递，以保留前导零。发送短信返回的 `captcha_key` 随验证码一起提交。

**密码登录**先获取本次登录的公钥和前缀，在后台完成加密。公钥解码和密文编码使用 `android.util.Base64`，兼容项目最低支持的 API 24。密钥无效或加密失败时向用户提示错误。

## 失败处理和日志

即使响应的业务码为零，服务端也可能因为登录环境需要进一步验证而没有下发完整凭证。`AuthRepository` 会把缺少凭证的响应视为失败，优先使用可用的业务提示。用户可以重试或改用扫码登录。

极验组件对解析失败、验证失败和主页面加载失败显示固定提示。登录页面和仓库不向控制台或应用日志输出验证码、手机号、密码、验证参数和完整响应。排查时记录操作、状态码和错误发生阶段即可，避免分享回调 URL、Cookie 或请求正文。

## 相关文档

- [B 站 API 清单](../reference/api-endpoints.md)
- [B 站接口防护](bilibili-api-defense.md)
- [播放与下载实现](playback-and-downloads.md)
