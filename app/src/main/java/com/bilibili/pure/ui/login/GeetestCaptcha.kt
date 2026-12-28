package com.bilibili.pure.ui.login

import android.annotation.SuppressLint
import android.webkit.JsPromptResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject

data class GeetestResult(
    val challenge: String,
    val validate: String,
    val seccode: String
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GeetestCaptcha(
    gt: String,
    challenge: String,
    onResult: (GeetestResult) -> Unit,
    onDismiss: () -> Unit
) {
    var resultHandled by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "请完成验证",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭")
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (failed) {
                Text("验证失败，请关闭后重试", color = MaterialTheme.colorScheme.error)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                                    return true
                                }
                                override fun onJsPrompt(
                                    view: WebView?,
                                    url: String?,
                                    message: String?,
                                    defaultValue: String?,
                                    result: JsPromptResult?
                                ): Boolean {
                                    if (message != null && !resultHandled) {
                                        val colonIndex = message.indexOf(':')
                                        if (colonIndex > 0) {
                                            val type = message.substring(0, colonIndex)
                                            val jsonStr = message.substring(colonIndex + 1)
                                            when (type) {
                                                "success" -> {
                                                    try {
                                                        val json = JSONObject(jsonStr)
                                                        val gChallenge = json.optString("geetest_challenge", "")
                                                        val validate = json.optString("geetest_validate", "")
                                                        val seccode = json.optString("geetest_seccode", "")
                                                        if (gChallenge.isNotEmpty() && validate.isNotEmpty() && seccode.isNotEmpty()) {
                                                            resultHandled = true
                                                            onResult(GeetestResult(gChallenge, validate, seccode))
                                                        } else {
                                                            failed = true
                                                        }
                                                    } catch (_: org.json.JSONException) {
                                                        failed = true
                                                    }
                                                }
                                                "error" -> failed = true
                                            }
                                        }
                                    }
                                    result?.confirm("")
                                    return true
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                    if (request?.isForMainFrame == true) failed = true
                                }
                            }

                            val html = """
                                <!DOCTYPE html>
                                <html>
                                <head>
                                <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=2.0, user-scalable=yes">
                                <style>
                                    * { margin: 0; padding: 0; box-sizing: border-box; }
                                    body { background: #f5f5f5; display: flex; justify-content: center; align-items: flex-start; padding-top: 20px; min-height: 300px; }
                                    #captcha-box { background: white; border-radius: 8px; padding: 10px; width: 100%; max-width: 340px; }
                                </style>
                                </head>
                                <body>
                                <div id="captcha-box"></div>
                                <script src="https://static.geetest.com/static/tools/gt.js"></script>
                                <script>
                                    function R(type, data) {
                                        try {
                                            prompt(type + ':' + JSON.stringify(data));
                                        } catch(e) {
                                            document.getElementById('captcha-box').textContent = '验证失败，请关闭后重试';
                                        }
                                    }
                                    try {
                                        initGeetest({
                                            gt: "$gt",
                                            challenge: "$challenge",
                                            lang: "zh-cn",
                                            width: "100%",
                                            product: "float",
                                            offline: false
                                        }, function(captchaObj) {
                                            captchaObj.appendTo("#captcha-box");
                                            captchaObj.onSuccess(function() {
                                                try {
                                                    var r = captchaObj.getValidate();
                                                    R("success", r);
                                                } catch(e) {
                                                    R("error", {});
                                                }
                                            });
                                            captchaObj.onError(function() {
                                                R("error", {});
                                            });
                                            captchaObj.onClose(function() {
                                                R("close", {});
                                            });
                                        });
                                    } catch(e) {
                                        R("error", {});
                                    }
                                </script>
                                </body>
                                </html>
                            """.trimIndent()

                            loadDataWithBaseURL("https://www.bilibili.com", html, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        }
    }
}
