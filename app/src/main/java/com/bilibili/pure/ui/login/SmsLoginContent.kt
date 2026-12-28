package com.bilibili.pure.ui.login

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SmsLoginContent(
    viewModel: LoginViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var phone by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    var captchaToken by remember { mutableStateOf("") }
    var captchaGt by remember { mutableStateOf("") }
    var captchaChallenge by remember { mutableStateOf("") }
    var showCaptcha by remember { mutableStateOf(false) }
    var captchaKey by remember { mutableStateOf("") }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            countdown--
        }
    }

    if (showCaptcha) {
        GeetestCaptcha(
            gt = captchaGt,
            challenge = captchaChallenge,
            onResult = { result ->
                showCaptcha = false
                scope.launch {
                    isLoading = true
                    try {
                        viewModel.sendSmsCode(phone, captchaToken, result).onSuccess {
                            countdown = 60
                            captchaKey = it.captchaKey
                            Toast.makeText(context, "验证码已发送", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, "发送失败: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        isLoading = false
                    }
                }
            },
            onDismiss = { showCaptcha = false }
        )
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TextField(
            colors = loginFieldColors(),
            shape = RoundedCornerShape(12.dp),
            value = phone,
            onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
            prefix = { Text("+86   ") },
            placeholder = { Text("请输入手机号") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        val requestCode: @Composable () -> Unit = {
            TextButton(
                onClick = {
                    if (phone.length < 11) {
                        Toast.makeText(context, "请输入正确的手机号", Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    scope.launch {
                        isLoading = true
                        try {
                            val captchaResult = viewModel.getCaptcha()
                            captchaResult.onSuccess {
                                captchaToken = it.token
                                captchaGt = it.geetest?.gt ?: ""
                                captchaChallenge = it.geetest?.challenge ?: ""
                                showCaptcha = true
                            }.onFailure {
                                Toast.makeText(context, "获取验证失败: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading && countdown == 0 && phone.length == 11,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (countdown > 0) "${countdown}s" else "获取验证码",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 290.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f
            Column(horizontalAlignment = Alignment.End) {
                TextField(
                    value = smsCode,
                    onValueChange = { smsCode = it.filter { c -> c.isDigit() }.take(6) },
                    colors = loginFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("请输入验证码") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = if (stacked) null else requestCode
                )
                if (stacked) requestCode()
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = {
                if (smsCode.length < 4) {
                    Toast.makeText(context, "请输入验证码", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                scope.launch {
                    isLoading = true
                    try {
                        viewModel.loginWithSms(phone, smsCode, captchaKey)
                            .onSuccess { Toast.makeText(context, "登录成功", Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(context, "登录失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading && smsCode.length >= 4 && captchaKey.isNotEmpty(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Text("登录", style = MaterialTheme.typography.titleMedium)
        }

        if (isLoading) {
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
    }
}
