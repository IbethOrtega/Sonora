package com.example

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SonoraPreferences
import com.example.data.network.GitHubRateLimitException
import com.example.data.network.GitHubUpdateChecker
import com.example.data.network.Sha256MismatchException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InAppUpdateTest {

    @Test
    fun `version comparison handles semantic tags versionCode and skipped tags`() {
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("v2.1.0", "2.0"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("2.0.1", "2.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("v2.0", "2.0.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("1.9.9", "2.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("nightly", "2.0"))

        assertTrue(GitHubUpdateChecker.isRemoteVersionCodeNewer(205L, 204L))
        assertFalse(GitHubUpdateChecker.isRemoteVersionCodeNewer(204L, 204L))
        assertFalse(GitHubUpdateChecker.isRemoteVersionCodeNewer(203L, 204L))

        assertTrue(SonoraPreferences.isTagSkipped("v2.1.0", "2.1.0"))
        assertTrue(SonoraPreferences.isTagSkipped("2.1.0", "V2.1.0"))
        assertFalse(SonoraPreferences.isTagSkipped("v2.2.0", "v2.1.0"))
        assertFalse(SonoraPreferences.isTagSkipped("v2.2.0", ""))
    }

    @Test
    fun `six hour automatic update check throttle enforces interval and toggle`() {
        val sixHoursMs = SonoraPreferences.UPDATE_CHECK_INTERVAL_MS
        assertEquals(6L * 60L * 60L * 1000L, sixHoursMs)

        val base = 1_700_000_000_000L
        assertTrue(SonoraPreferences.shouldRunAutomaticUpdateCheck(true, 0L, base))
        assertFalse(SonoraPreferences.shouldRunAutomaticUpdateCheck(false, 0L, base))
        assertFalse(SonoraPreferences.shouldRunAutomaticUpdateCheck(false, base - sixHoursMs - 1000L, base))

        // 1 ms before 6h -> blocked
        assertFalse(SonoraPreferences.shouldRunAutomaticUpdateCheck(true, base, base + sixHoursMs - 1L))
        // Exactly 6h -> allowed
        assertTrue(SonoraPreferences.shouldRunAutomaticUpdateCheck(true, base, base + sixHoursMs))
        // Past 6h -> allowed
        assertTrue(SonoraPreferences.shouldRunAutomaticUpdateCheck(true, base, base + sixHoursMs + 60_000L))
    }

    @Test
    fun `SonoraPreferences defaults and persists update preferences`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = SonoraPreferences(context)

        val initial = prefs.getUpdatePrefs()
        assertTrue(initial.autoCheckOnLaunch)
        assertTrue(initial.wifiOnlyDownload)

        val checkedAt = 1_760_123_456_789L
        prefs.setLastUpdateCheckAtMs(checkedAt)
        prefs.setSkippedUpdateTag("v2.3.0")
        prefs.setAutoCheckUpdates(false)
        prefs.setUpdateWifiOnly(false)

        val updated = prefs.getUpdatePrefs()
        assertEquals(checkedAt, updated.lastCheckAtMs)
        assertEquals("v2.3.0", updated.skippedTag)
        assertFalse(updated.autoCheckOnLaunch)
        assertFalse(updated.wifiOnlyDownload)

        // Restore defaults for clean test isolation
        prefs.setAutoCheckUpdates(true)
        prefs.setUpdateWifiOnly(true)
        prefs.setSkippedUpdateTag("")
        prefs.setLastUpdateCheckAtMs(0L)
    }

    @Test
    fun `sha256 parsing and file verification succeed on match and delete on mismatch`() = runBlocking {
        val payloadBytes = "sonora-apk-binary-payload-v2.1".toByteArray()
        val expectedSha256 = MessageDigest.getInstance("SHA-256")
            .digest(payloadBytes)
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedSha256, GitHubUpdateChecker.parseSha256Digest("sha256:${expectedSha256.uppercase()}"))
        assertNull(GitHubUpdateChecker.parseSha256Digest("sha256:not-a-hash"))
        assertNull(GitHubUpdateChecker.parseSha256Digest(null))

        val tempDir = File.createTempFile("sonora_sha_test", "").apply {
            delete()
            mkdirs()
        }
        try {
            val testFile = File(tempDir, "test.apk")
            testFile.writeBytes(payloadBytes)
            assertTrue(GitHubUpdateChecker.verifyFileSha256(testFile, expectedSha256))
            assertFalse(GitHubUpdateChecker.verifyFileSha256(testFile, "0".repeat(64)))

            // Verify resumable downloader accepts matching SHA-256 and deletes file on mismatch
            val okClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val range = chain.request().header("Range")
                    if (range == "bytes=6-") {
                        Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(206)
                            .message("Partial Content")
                            .body(payloadBytes.copyOfRange(6, payloadBytes.size).toResponseBody("application/vnd.android.package-archive".toMediaType()))
                            .build()
                    } else {
                        Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(payloadBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                            .build()
                    }
                }
                .build()

            val checker = GitHubUpdateChecker(okClient)

            // Pre-seed partial file to verify Range resume
            File(tempDir, "resumed.apk.part").writeBytes(payloadBytes.copyOfRange(0, 6))
            val resumedResult = checker.downloadApkWithResume(
                url = "https://example.com/sonora.apk",
                targetDir = tempDir,
                fileName = "resumed.apk",
                expectedSha256 = expectedSha256
            )
            assertTrue(resumedResult.isSuccess)
            assertTrue(File(tempDir, "resumed.apk").exists())

            // Mismatch must delete target file and fail with Sha256MismatchException
            val mismatchResult = checker.downloadApkWithResume(
                url = "https://example.com/sonora.apk",
                targetDir = tempDir,
                fileName = "bad.apk",
                expectedSha256 = "f".repeat(64)
            )
            assertTrue(mismatchResult.isFailure)
            assertTrue(mismatchResult.exceptionOrNull() is Sha256MismatchException)
            assertFalse(File(tempDir, "bad.apk").exists())
            assertFalse(File(tempDir, "bad.apk.part").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `release payload parser extracts apk digest and 403 throws GitHubRateLimitException`() = runBlocking {
        val expectedHash = "a".repeat(64)
        val releaseJson = """
            {
              "tag_name": "v2.5.0",
              "name": "Sonora 2.5",
              "html_url": "https://github.com/IbethOrtega/Sonora/releases/tag/v2.5.0",
              "body": "- Mejoras de sonido\n- Actualización interna",
              "assets": [
                {
                  "name": "Sonora-v2.5.0.apk",
                  "browser_download_url": "https://github.com/IbethOrtega/Sonora/releases/download/v2.5.0/Sonora-v2.5.0.apk",
                  "digest": "sha256:$expectedHash",
                  "size": 12345678
                }
              ]
            }
        """.trimIndent()

        val checker = GitHubUpdateChecker(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(403)
                        .message("Forbidden")
                        .body("rate limit exceeded".toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()
        )

        val parsed = checker.parseReleasePayload(releaseJson)
        assertEquals("v2.5.0", parsed.release.tagName)
        assertEquals(expectedHash, parsed.apkSha256)
        assertEquals(12345678L, parsed.apkSizeBytes)
        assertTrue(parsed.release.apkDownloadUrl?.endsWith(".apk") == true)

        val rateLimitRes = checker.fetchLatestReleaseWithMeta()
        assertTrue(rateLimitRes.isFailure)
        assertTrue(rateLimitRes.exceptionOrNull() is GitHubRateLimitException)
    }

    @Test
    @Suppress("DEPRECATION")
    fun `signing certificate comparison matches identical signers and rejects mismatched signers`() {
        val sigBytesA = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x22, 0x11, 0x22, 0x33)
        val sigBytesB = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x22, 0x77, 0x88.toByte(), 0x99.toByte())

        val infoA1 = PackageInfo().apply {
            packageName = "com.aistudio.sonora.m7q4kx"
            signatures = arrayOf(Signature(sigBytesA))
        }
        val infoA2 = PackageInfo().apply {
            packageName = "com.aistudio.sonora.m7q4kx"
            signatures = arrayOf(Signature(sigBytesA))
        }
        val infoB = PackageInfo().apply {
            packageName = "com.aistudio.sonora.m7q4kx"
            signatures = arrayOf(Signature(sigBytesB))
        }

        val certsA1 = GitHubUpdateChecker.extractSigningCertSha256s(infoA1)
        val certsA2 = GitHubUpdateChecker.extractSigningCertSha256s(infoA2)
        val certsB = GitHubUpdateChecker.extractSigningCertSha256s(infoB)

        assertTrue(certsA1.isNotEmpty())
        assertTrue(GitHubUpdateChecker.doSigningCertificatesMatch(certsA1, certsA2))
        assertFalse(GitHubUpdateChecker.doSigningCertificatesMatch(certsA1, certsB))
        assertFalse(GitHubUpdateChecker.doSigningCertificatesMatch(emptySet(), certsA1))
        assertFalse(GitHubUpdateChecker.doSigningCertificatesMatch(certsA1, emptySet()))
    }
}
