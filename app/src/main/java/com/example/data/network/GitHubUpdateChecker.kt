package com.example.data.network

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.model.GitHubReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

class GitHubRateLimitException(message: String) : IllegalStateException(message)

class Sha256MismatchException(message: String) : IllegalStateException(message)

sealed interface UpdateInstallBusEvent {
    data class PendingUserAction(val confirmIntent: Intent) : UpdateInstallBusEvent
    data object Success : UpdateInstallBusEvent
    data object Aborted : UpdateInstallBusEvent
    data class Failure(val message: String) : UpdateInstallBusEvent
}

object InAppUpdateInstallBus {
    private val _events = MutableSharedFlow<UpdateInstallBusEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UpdateInstallBusEvent> = _events.asSharedFlow()

    @Volatile
    var foregroundConfirmHandler: ((Intent) -> Unit)? = null

    fun dispatchPendingUserAction(context: Context, confirmIntent: Intent) {
        val handler = foregroundConfirmHandler
        if (handler != null) {
            handler(confirmIntent)
        } else {
            confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(confirmIntent) }
        }
        _events.tryEmit(UpdateInstallBusEvent.PendingUserAction(confirmIntent))
    }

    fun emitSuccess() {
        _events.tryEmit(UpdateInstallBusEvent.Success)
    }

    fun emitAborted() {
        _events.tryEmit(UpdateInstallBusEvent.Aborted)
    }

    fun emitFailure(message: String) {
        _events.tryEmit(UpdateInstallBusEvent.Failure(message))
    }
}

data class FetchedReleasePayload(
    val release: GitHubReleaseInfo,
    val apkSha256: String? = null,
    val apkSizeBytes: Long = 0L
)

sealed interface ApkInspectionResult {
    data class Valid(val versionCode: Long) : ApkInspectionResult
    data object SignatureMismatch : ApkInspectionResult
    data class VersionNotNewer(val downloadedVersionCode: Long, val installedVersionCode: Long) : ApkInspectionResult
    data class Invalid(val message: String) : ApkInspectionResult
}

class GitHubUpdateChecker(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchLatestRelease(
        owner: String = "IbethOrtega",
        repo: String = "Sonora"
    ): Result<GitHubReleaseInfo> = fetchLatestReleaseWithMeta(owner, repo).map { it.release }

    suspend fun fetchLatestReleaseWithMeta(
        owner: String = "IbethOrtega",
        repo: String = "Sonora"
    ): Result<FetchedReleasePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$owner/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Sonora-Android-Updater")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    throw GitHubRateLimitException("Límite temporal de GitHub alcanzado. Inténtalo más tarde.")
                }
                if (resp.code == 404) {
                    throw IllegalStateException("Aún no hay lanzamientos publicados en GitHub.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("No se pudo verificar actualizaciones (${resp.code}).")
                }
                val raw = resp.body?.string().orEmpty()
                parseReleasePayload(raw, owner, repo)
            }
        }
    }

    internal fun parseReleasePayload(
        rawJson: String,
        owner: String = "IbethOrtega",
        repo: String = "Sonora"
    ): FetchedReleasePayload {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val tag = root["tag_name"].asStringOrEmpty()
        val name = root["name"].asStringOrEmpty().ifBlank { tag }
        val htmlUrl = root["html_url"].asStringOrEmpty()
        val body = root["body"].asStringOrEmpty()
        val apkAsset = root["assets"]?.jsonArray
            ?.firstOrNull { elem ->
                val assetName = elem.jsonObject["name"].asStringOrEmpty()
                assetName.endsWith(".apk", ignoreCase = true)
            }
            ?.jsonObject

        val apkUrl = apkAsset?.get("browser_download_url").asStringOrNull()
        val rawDigest = apkAsset?.get("digest").asStringOrNull()
        val apkSha256 = parseSha256Digest(rawDigest)
        val apkSize = (apkAsset?.get("size") as? JsonPrimitive)?.longOrNull ?: 0L

        if (tag.isBlank() && htmlUrl.isBlank()) {
            throw IllegalStateException("Respuesta de GitHub sin versión válida.")
        }

        val release = GitHubReleaseInfo(
            tagName = tag,
            releaseName = name,
            htmlUrl = htmlUrl.ifBlank { "https://github.com/$owner/$repo/releases" },
            apkDownloadUrl = apkUrl,
            notes = body
        )
        return FetchedReleasePayload(
            release = release,
            apkSha256 = apkSha256,
            apkSizeBytes = apkSize.coerceAtLeast(0L)
        )
    }

    suspend fun downloadApkWithResume(
        url: String,
        targetDir: File,
        fileName: String,
        expectedSha256: String? = null,
        expectedSizeBytes: Long = 0L,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        val finalFile = File(targetDir, fileName)
        val partFile = File(targetDir, "$fileName.part")

        try {
            if (finalFile.exists() && finalFile.length() > 0L) {
                if (expectedSha256 != null) {
                    if (verifyFileSha256(finalFile, expectedSha256)) {
                        onProgress(finalFile.length(), finalFile.length())
                        return@withContext Result.success(finalFile)
                    } else {
                        finalFile.delete()
                    }
                } else if (expectedSizeBytes > 0L && finalFile.length() == expectedSizeBytes) {
                    onProgress(finalFile.length(), finalFile.length())
                    return@withContext Result.success(finalFile)
                } else {
                    finalFile.delete()
                }
            }

            var lastError: Throwable? = null
            val maxAttempts = 3
            var completed = false

            for (attempt in 1..maxAttempts) {
                coroutineContext.ensureActive()
                try {
                    val existingBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Sonora-Android-Updater")
                    if (existingBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingBytes-")
                    }

                    okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.code == 416) {
                            partFile.delete()
                            throw IOException("Rango de reanudación inválido; reiniciando descarga.")
                        }
                        if (!resp.isSuccessful && resp.code != 206) {
                            throw IOException("Error al descargar actualización (HTTP ${resp.code}).")
                        }

                        val isResume = resp.code == 206 && existingBytes > 0L
                        val body = resp.body ?: throw IOException("Respuesta vacía al descargar el APK.")
                        val contentLen = body.contentLength().coerceAtLeast(0L)
                        val totalBytes = when {
                            isResume && contentLen > 0L -> existingBytes + contentLen
                            contentLen > 0L -> contentLen
                            expectedSizeBytes > 0L -> expectedSizeBytes
                            else -> -1L
                        }
                        var downloaded = if (isResume) existingBytes else 0L
                        onProgress(downloaded, totalBytes)

                        val buffer = ByteArray(32 * 1024)
                        body.byteStream().use { input ->
                            FileOutputStream(partFile, isResume).use { output ->
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    onProgress(downloaded, totalBytes)
                                }
                                output.flush()
                            }
                        }
                        completed = true
                    }
                    if (completed) break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (io: IOException) {
                    lastError = io
                    if (attempt == maxAttempts) throw io
                }
            }

            if (!completed || !partFile.exists() || partFile.length() <= 0L) {
                throw (lastError ?: IOException("No se pudo completar la descarga del APK."))
            }

            if (finalFile.exists()) {
                finalFile.delete()
            }
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            if (expectedSha256 != null && !verifyFileSha256(finalFile, expectedSha256)) {
                finalFile.delete()
                partFile.delete()
                throw Sha256MismatchException("El hash SHA-256 del APK descargado no coincide con el lanzamiento.")
            }

            Result.success(finalFile)
        } catch (ce: CancellationException) {
            partFile.delete()
            finalFile.delete()
            throw ce
        } catch (err: Throwable) {
            partFile.delete()
            finalFile.delete()
            Result.failure(err)
        }
    }

    companion object {
        const val ACTION_UPDATE_INSTALL_STATUS = "com.example.sonora.ACTION_UPDATE_INSTALL_STATUS"
        private const val UPDATE_INSTALL_RECEIVER_CLASS = "com.example.UpdateInstallReceiver"
        private val SHA256_HEX_REGEX = Regex("^[a-fA-F0-9]{64}$")

        fun isRemoteVersionNewer(remoteTag: String, currentVersionName: String): Boolean {
            val remoteParts = extractNumericParts(remoteTag)
            val localParts = extractNumericParts(currentVersionName)
            if (remoteParts.isEmpty()) return false
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r > l) return true
                if (r < l) return false
            }
            return false
        }

        fun isRemoteVersionCodeNewer(remoteVersionCode: Long, installedVersionCode: Long): Boolean {
            return remoteVersionCode > installedVersionCode
        }

        fun parseSha256Digest(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val cleaned = raw.trim()
                .removePrefix("sha256:")
                .removePrefix("SHA256:")
                .trim()
            return if (SHA256_HEX_REGEX.matches(cleaned)) cleaned.lowercase() else null
        }

        fun computeFileSha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(32 * 1024)
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun verifyFileSha256(file: File, expectedSha256Hex: String): Boolean {
            if (!file.exists() || !file.isFile) return false
            val expected = parseSha256Digest(expectedSha256Hex) ?: return false
            val actual = computeFileSha256Hex(file)
            return actual.equals(expected, ignoreCase = true)
        }

        fun doSigningCertificatesMatch(
            installedCertSha256s: Set<String>,
            downloadedCertSha256s: Set<String>
        ): Boolean {
            if (installedCertSha256s.isEmpty() || downloadedCertSha256s.isEmpty()) return false
            return installedCertSha256s == downloadedCertSha256s
        }

        fun sha256OfBytes(bytes: ByteArray): String {
            return MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
        }

        fun extractSigningCertSha256s(packageInfo: PackageInfo?): Set<String> {
            if (packageInfo == null) return emptySet()
            val out = LinkedHashSet<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = packageInfo.signingInfo
                if (signingInfo != null) {
                    val signers = if (signingInfo.hasMultipleSigners()) {
                        signingInfo.apkContentsSigners
                    } else {
                        signingInfo.apkContentsSigners ?: signingInfo.signingCertificateHistory
                    }
                    signers?.forEach { sig ->
                        out.add(sha256OfBytes(sig.toByteArray()))
                    }
                }
            }
            if (out.isEmpty()) {
                @Suppress("DEPRECATION")
                packageInfo.signatures?.forEach { sig ->
                    out.add(sha256OfBytes(sig.toByteArray()))
                }
            }
            return out
        }

        fun getInstalledPackageInfo(context: Context): PackageInfo? {
            val pm = context.packageManager
            val flags = signingCertFlags()
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, flags)
                }
            }.getOrNull()
        }

        fun getArchivePackageInfo(context: Context, apkFile: File): PackageInfo? {
            if (!apkFile.exists() || !apkFile.isFile) return null
            val pm = context.packageManager
            val flags = signingCertFlags()
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(flags.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
                }
            }.getOrNull()
        }

        fun inspectDownloadedApk(context: Context, apkFile: File): ApkInspectionResult {
            val installedInfo = getInstalledPackageInfo(context)
                ?: return ApkInspectionResult.Invalid("No se pudo leer la información de la app instalada.")
            val archiveInfo = getArchivePackageInfo(context, apkFile)
                ?: return ApkInspectionResult.Invalid("El archivo APK descargado está dañado o incompleto.")

            if (!archiveInfo.packageName.isNullOrBlank() && archiveInfo.packageName != context.packageName) {
                return ApkInspectionResult.Invalid("El APK descargado no pertenece a Sonora.")
            }

            val installedCerts = extractSigningCertSha256s(installedInfo)
            val downloadedCerts = extractSigningCertSha256s(archiveInfo)
            if (!doSigningCertificatesMatch(installedCerts, downloadedCerts)) {
                return ApkInspectionResult.SignatureMismatch
            }

            val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)
            val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
            if (!isRemoteVersionCodeNewer(archiveVersionCode, installedVersionCode)) {
                return ApkInspectionResult.VersionNotNewer(
                    downloadedVersionCode = archiveVersionCode,
                    installedVersionCode = installedVersionCode
                )
            }

            return ApkInspectionResult.Valid(archiveVersionCode)
        }

        fun updatesCacheDir(context: Context): File = File(context.cacheDir, "updates")

        fun safeApkFileName(tagName: String): String {
            val sanitized = tagName.trim()
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "latest" }
            return "sonora-update-$sanitized.apk"
        }

        fun cleanupCachedUpdateApks(context: Context, installedVersionCode: Long) {
            val dir = updatesCacheDir(context)
            if (!dir.exists() || !dir.isDirectory) return
            val files = dir.listFiles() ?: return
            for (file in files) {
                if (!file.isFile) continue
                when {
                    file.name.endsWith(".part", ignoreCase = true) ||
                        file.name.endsWith(".tmp", ignoreCase = true) -> {
                        file.delete()
                    }
                    file.name.endsWith(".apk", ignoreCase = true) -> {
                        val archiveInfo = getArchivePackageInfo(context, file)
                        val archiveVersionCode = archiveInfo?.let { PackageInfoCompat.getLongVersionCode(it) }
                        if (archiveVersionCode == null || !isRemoteVersionCodeNewer(archiveVersionCode, installedVersionCode)) {
                            file.delete()
                        }
                    }
                }
            }
        }

        fun deleteAllCachedUpdateFiles(context: Context) {
            val dir = updatesCacheDir(context)
            if (!dir.exists() || !dir.isDirectory) return
            dir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.delete()
                }
            }
        }

        fun canRequestPackageInstalls(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
            } else {
                true
            }
        }

        fun isWifiConnected(context: Context): Boolean {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }

        suspend fun installApkViaPackageInstaller(
            context: Context,
            apkFile: File
        ): Result<Int> = withContext(Dispatchers.IO) {
            runCatching {
                val packageInstaller = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    if (apkFile.length() > 0L) {
                        setSize(apkFile.length())
                    }
                }
                val sessionId = packageInstaller.createSession(params)
                val session = packageInstaller.openSession(sessionId)
                try {
                    session.openWrite("sonora_update.apk", 0L, apkFile.length()).use { out ->
                        apkFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                        session.fsync(out)
                    }
                    val statusIntent = Intent(ACTION_UPDATE_INSTALL_STATUS).apply {
                        component = ComponentName(context.packageName, UPDATE_INSTALL_RECEIVER_CLASS)
                    }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val pendingIntent = PendingIntent.getBroadcast(
                        context,
                        sessionId,
                        statusIntent,
                        flags
                    )
                    session.commit(pendingIntent.intentSender)
                } catch (err: Throwable) {
                    runCatching { session.abandon() }
                    throw err
                } finally {
                    runCatching { session.close() }
                }
                sessionId
            }
        }

        @Suppress("DEPRECATION")
        private fun signingCertFlags(): Int {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
        }

        private fun extractNumericParts(version: String): List<Int> {
            return Regex("\\d+").findAll(version).mapNotNull { it.value.toIntOrNull() }.toList()
        }

        private fun JsonElement?.asStringOrNull(): String? {
            val primitive = this as? JsonPrimitive ?: return null
            return runCatching { if (primitive.isString) primitive.content else null }.getOrNull()
        }

        private fun JsonElement?.asStringOrEmpty(): String = asStringOrNull().orEmpty()
    }
}
