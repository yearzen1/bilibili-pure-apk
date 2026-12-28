package com.bilibili.pure.ui.login

import com.bilibili.pure.ui.common.LocalViewModels

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import com.bilibili.pure.ui.common.Brand
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

private const val QR_SIZE = 256

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onLoginSuccess: () -> Unit,
    viewModel: LoginViewModel = viewModel(factory = LocalViewModels.current)
) {
    val state by viewModel.state.collectAsState()
    val method by viewModel.method.collectAsState()
    val close = {
        viewModel.cancelAttempt()
        onBack()
    }
    BackHandler(onBack = close)
    LaunchedEffect(state) {
        if (state == LoginUiState.Success && viewModel.consumeSuccess()) onLoginSuccess()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Brand()
                Spacer(Modifier.height(28.dp))
                val methods = listOf(
                    LoginMethod.SMS to "短信登录",
                    LoginMethod.PASSWORD to "密码登录",
                    LoginMethod.QR to "扫码登录"
                )
                val selected = methods.indexOfFirst { it.first == method }
                TabRow(
                    selectedTabIndex = selected, divider = {},
                    indicator = { positions ->
                        Box(Modifier.tabIndicatorOffset(positions[selected]), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(width = 48.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                        }
                    }
                ) {
                    methods.forEach { (type, title) ->
                        Tab(
                            selected = method == type,
                            onClick = { viewModel.selectMethod(type) },
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
                                Text(title, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
                when (method) {
                    LoginMethod.QR -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            when (val s = state) {
                                is LoginUiState.Loading -> {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text("正在生成二维码...")
                                }

                                is LoginUiState.QRReady -> {
                                    QrImage(s.url)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = "请使用哔哩哔哩 App 扫码登录",
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "打开 Bilibili App → 扫一扫",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                is LoginUiState.Scanned -> {
                                    QrImage(s.url)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "已扫描，请在手机上确认登录",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                is LoginUiState.Expired -> {
                                    Text(
                                        text = "二维码已失效",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(onClick = { viewModel.retry() }) {
                                        Text("重新生成")
                                    }
                                }

                                is LoginUiState.Success -> {
                                    Text(
                                        text = "登录成功！",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                }

                                is LoginUiState.Error -> {
                                    Text(
                                        text = s.message,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(onClick = { viewModel.retry() }) {
                                        Text("重试")
                                    }
                                }

                                is LoginUiState.Idle -> {}
                            }
                        }
                    }

                    LoginMethod.SMS -> {
                        SmsLoginContent(
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    LoginMethod.PASSWORD -> {
                        PasswordLoginContent(
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QrImage(content: String) {
    val bitmap = remember(content) { generateQrBitmap(content, QR_SIZE) }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = "QR Code",
            modifier = Modifier.size(QR_SIZE.dp)
        )
    }
}

private fun generateQrBitmap(content: String, size: Int): Bitmap? {
    return try {
        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        val black = android.graphics.Color.BLACK
        val white = android.graphics.Color.WHITE
        for (x in 0 until size) {
            for (y in 0 until size) {
                bitmap.setPixel(x, y, if (bitMatrix[x, y]) black else white)
            }
        }
        bitmap
    } catch (e: Exception) {
        null
    }
}

@Composable
internal fun loginFieldColors(): TextFieldColors {
    val surface = MaterialTheme.colorScheme.surfaceVariant
    return TextFieldDefaults.colors(
        focusedContainerColor = surface, unfocusedContainerColor = surface,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
    )
}
