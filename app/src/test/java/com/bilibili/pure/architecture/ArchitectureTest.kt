package com.bilibili.pure.architecture

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureTest {
    private val app = File("src/main/java/com/bilibili/pure")
    private val domain = File("../domain/src/main/kotlin/com/bilibili/pure/domain")

    private fun File.checkDependencies(vararg forbidden: String) {
        val sources = walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("Missing sources in $this", sources.isNotEmpty())
        val violations = sources.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val code = line.substringBefore("//")
                forbidden.firstOrNull { it in code }?.let { "$file:${index + 1} references $it" }
            }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test fun domainIsIndependentOfAndroidAndAdapters() {
        domain.checkDependencies("import android.", "import androidx.", "import retrofit2.", "import okhttp3.",
            "com.google.gson.", "com.bilibili.pure.data.", "com.bilibili.pure.ui.", "BilibiliApp")
    }

    @Test fun uiNeverConstructsAdaptersOrOpensStorage() {
        app.resolve("ui").checkDependencies("com.bilibili.pure.data.", "getSharedPreferences(", "BilibiliApp.instance")
    }

    @Test fun adaptersDoNotDependOnPresentation() {
        app.resolve("data").checkDependencies("com.bilibili.pure.ui.", "BilibiliApp.instance")
    }

    @Test fun loginTransportDoesNotLogSecretsOrRawExceptions() {
        app.resolve("data/api").checkDependencies("HttpLoggingInterceptor", "printStackTrace(", "println(",
            "img=\$wbiImgKey", "sub=\$wbiSubKey", "failed\", e)")
    }

    @Test fun smsCodeIsNeverDeclaredAsANumber() {
        app.resolve("data/api").checkDependencies("@Field(\"code\") code: Int")
    }
}
