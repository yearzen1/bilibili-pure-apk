package com.bilibili.pure.ui.login

import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.domain.auth.LoginAttempts
import com.bilibili.pure.domain.port.AuthPort
import com.bilibili.pure.domain.port.SessionPort
import com.bilibili.pure.domain.requestResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

enum class LoginMethod { QR, SMS, PASSWORD }

sealed class LoginUiState {
    data object Idle : LoginUiState()
    data object Loading : LoginUiState()
    data class QRReady(val url: String) : LoginUiState()
    data class Scanned(val url: String) : LoginUiState()
    data object Expired : LoginUiState()
    data object Success : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}

class LoginViewModel(
    private val repository: AuthPort,
    sessions: SessionPort
) : ViewModel() {
    private val attempts = LoginAttempts(sessions)
    private val _state = MutableStateFlow<LoginUiState>(LoginUiState.Loading)
    val state: StateFlow<LoginUiState> = _state.asStateFlow()
    private val _method = MutableStateFlow(LoginMethod.QR)
    val method = _method.asStateFlow()
    private var qrJob: Job? = null

    init {
        retry()
    }

    fun cancelAttempt() {
        attempts.invalidate()
        qrJob?.cancel()
    }

    fun selectMethod(method: LoginMethod) {
        if (_method.value == method || _state.value == LoginUiState.Success) return
        cancelAttempt()
        _method.value = method
        _state.value = LoginUiState.Idle
        if (method == LoginMethod.QR) retry()
    }

    fun retry() {
        if (_method.value != LoginMethod.QR || _state.value == LoginUiState.Success) return
        cancelAttempt()
        val attempt = attempts.current
        qrJob = viewModelScope.launch {
            _state.value = LoginUiState.Loading
            val response = repository.generateQRCode()
            ensureActive()
            val data = response.getOrElse {
                _state.value = LoginUiState.Error(it.message ?: "生成二维码失败")
                return@launch
            }
            _state.value = LoginUiState.QRReady(data.url)
            // 生成和轮询属于同一任务，切换登录方式时一起取消。
            while (true) {
                delay(1500)
                val (code, pollData) = repository.pollQRCode(data.qrcodeKey).getOrNull() ?: continue
                ensureActive()
                when (code) {
                    0 -> {
                        requestResult {
                            val uri = Uri.parse(requireNotNull(pollData?.url))
                            commit(attempt, mapOf(
                                "SESSDATA" to uri.getQueryParameter("SESSDATA"),
                                "bili_jct" to uri.getQueryParameter("bili_jct"),
                                "DedeUserID" to uri.getQueryParameter("DedeUserID")
                            ))
                        }.onFailure { _state.value = LoginUiState.Error("登录成功但无法获取凭证") }
                        return@launch
                    }
                    86038 -> {
                        _state.value = LoginUiState.Expired
                        return@launch
                    }
                    86090 -> _state.value = LoginUiState.Scanned(data.url)
                }
            }
        }
    }

    suspend fun getCaptcha() = repository.getCaptcha()

    suspend fun sendSmsCode(phone: String, token: String, captcha: GeetestResult) =
        repository.sendSmsCode(phone, token, captcha.challenge, captcha.validate, captcha.seccode)

    suspend fun loginWithSms(phone: String, code: String, captchaKey: String) = requestResult {
        if (_method.value != LoginMethod.SMS) throw CancellationException("短信登录已取消")
        val attempt = attempts.current
        commit(attempt, repository.smsLoginRaw(phone, code, captchaKey).getOrThrow())
    }

    suspend fun loginWithPassword(
        username: String, password: String, token: String, captcha: GeetestResult
    ) = requestResult {
        if (_method.value != LoginMethod.PASSWORD) throw CancellationException("密码登录已取消")
        val attempt = attempts.current
        val key = repository.getWebKey().getOrThrow()
        val encrypted = withContext(Dispatchers.Default) {
            try {
                encryptPassword(key.hash, key.key, password)
            } catch (e: GeneralSecurityException) {
                throw IllegalStateException("密码加密失败", e)
            } catch (e: IllegalArgumentException) {
                throw IllegalStateException("登录密钥无效", e)
            }
        }
        val cookies = repository.passwordLoginRaw(
            username, encrypted, token, captcha.challenge, captcha.validate, captcha.seccode
        ).getOrThrow()
        commit(attempt, cookies)
    }

    private suspend fun commit(attempt: Long, cookies: Map<String, String?>) {
        currentCoroutineContext().ensureActive()
        if (!attempts.commit(attempt, cookies)) {
            throw CancellationException("登录方式已切换或登录已完成")
        }
        _state.value = LoginUiState.Success
    }
}

private fun encryptPassword(salt: String, publicKeyPem: String, password: String): String {
    val pem = publicKeyPem
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
    val keySpec = X509EncodedKeySpec(Base64.decode(pem, Base64.DEFAULT))
    val publicKey = KeyFactory.getInstance("RSA").generatePublic(keySpec)
    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, publicKey)
    val encrypted = cipher.doFinal((salt + password).toByteArray())
    return Base64.encodeToString(encrypted, Base64.NO_WRAP)
}
