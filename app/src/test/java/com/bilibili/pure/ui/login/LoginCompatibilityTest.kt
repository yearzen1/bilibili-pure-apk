package com.bilibili.pure.ui.login

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginCompatibilityTest {
    private val sources = File("src/main/java/com/bilibili/pure")
    private val login = sources.resolve("ui/login")

    @Test fun captchaAndLoginCodeDoNotWriteRawDiagnostics() {
        val files = login.listFiles().orEmpty().filter { it.extension == "kt" } +
            sources.resolve("data/repository/AuthRepository.kt")
        assertTrue(files.any { it.name == "GeetestCaptcha.kt" })
        val logging = Regex("""\b(console\.|Log\.|println\(|printStackTrace\()""")
        files.forEach { file ->
            assertFalse("Unexpected logging in ${file.name}", logging.containsMatchIn(file.readText()))
        }
    }

    @Test fun passwordEncodingAvoidsApi26OnlyBase64() {
        val code = login.resolve("LoginViewModel.kt").readText()
        assertFalse(code.contains("java.util.Base64"))
        assertTrue(code.contains("android.util.Base64"))
    }
}
