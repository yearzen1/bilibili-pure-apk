package com.bilibili.pure.ui.login

import com.bilibili.pure.domain.model.QRLoginData
import com.bilibili.pure.domain.model.QRPollData
import com.bilibili.pure.domain.port.AuthPort
import com.bilibili.pure.domain.port.SessionPort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private val sessions = object : SessionPort {
        override var uid: String? = null
        var writes = 0
        override fun logout() { uid = null }
        override fun login(cookies: Map<String, String?>): Boolean {
            writes++
            uid = cookies["DedeUserID"]
            return cookies["SESSDATA"] == "fake=value" && cookies["bili_jct"] == "fake"
        }
    }

    private class FakeAuth(private val slowGeneration: Boolean = false) : AuthPort {
        var generations = 0
        lateinit var generationJob: Job
        val polls = mutableListOf<Job>()
        val releaseFirstPoll = CompletableDeferred<Unit>()
        override suspend fun generateQRCode(): Result<QRLoginData> {
            generations++
            generationJob = currentCoroutineContext().job
            if (slowGeneration) withContext(NonCancellable) { delay(500) }
            return Result.success(QRLoginData("qr", generations.toString()))
        }

        override suspend fun pollQRCode(key: String): Result<Pair<Int, QRPollData?>> {
            polls += currentCoroutineContext().job
            if (polls.size == 1) withContext(NonCancellable) { releaseFirstPoll.await() }
            val url = "https://example.invalid/?SESSDATA=fake%3Dvalue&bili_jct=fake&DedeUserID=$key"
            return Result.success(0 to QRPollData(url = url))
        }

        override suspend fun getCaptcha() = error("unexpected captcha")
        override suspend fun getWebKey() = error("unexpected key")
        override suspend fun sendSmsCode(tel: String, token: String, challenge: String, validate: String, seccode: String) = error("unexpected SMS")
        override suspend fun smsLoginRaw(tel: String, code: String, captchaKey: String) = error("unexpected SMS")
        override suspend fun passwordLoginRaw(username: String, password: String, token: String, challenge: String, validate: String, seccode: String) = error("unexpected password")
    }

    @Test fun leavingQrCancelsGenerationBeforeItCanStartPolling() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val auth = FakeAuth(slowGeneration = true)
        val vm = LoginViewModel(auth, sessions)
        try {
            runCurrent()
            assertTrue(auth.generationJob.isActive)
            vm.selectMethod(LoginMethod.PASSWORD)
            advanceTimeBy(3000)
            assertTrue(auth.generationJob.isCancelled)
            assertTrue(auth.polls.isEmpty())
            assertEquals(LoginUiState.Idle, vm.state.value)
        } finally {
            vm.cancelAttempt()
            Dispatchers.resetMain()
        }
    }

    @Test fun latePollCannotLogInAfterSwitchingAndOnlyOneNewPollCanSucceed() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val auth = FakeAuth()
        val vm = LoginViewModel(auth, sessions)
        try {
            advanceTimeBy(1501)
            assertTrue(auth.polls.single().isActive)
            vm.selectMethod(LoginMethod.SMS)
            assertTrue(auth.polls.single().isCancelled)
            vm.selectMethod(LoginMethod.PASSWORD)
            vm.selectMethod(LoginMethod.QR)
            vm.selectMethod(LoginMethod.QR)
            runCurrent()
            auth.releaseFirstPoll.complete(Unit)
            runCurrent()
            assertEquals(0, sessions.writes)
            assertFalse(vm.consumeSuccess())
            assertTrue(vm.state.value is LoginUiState.QRReady)
            advanceTimeBy(5000)
            assertEquals(LoginUiState.Success, vm.state.value)
            vm.retry()
            runCurrent()
            assertEquals(2, auth.generations)
            assertEquals(2, auth.polls.size)
            assertTrue(auth.polls.none { it.isActive })
            assertEquals(1, sessions.writes)
            assertEquals("2", sessions.uid)
            assertTrue(vm.consumeSuccess())
            assertFalse(vm.consumeSuccess())
        } finally {
            auth.releaseFirstPoll.complete(Unit)
            vm.cancelAttempt()
            Dispatchers.resetMain()
        }
    }
}
