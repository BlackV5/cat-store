package com.blackv5.catstore.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.blackv5.catstore.diagnostics.Diagnostics
import com.blackv5.catstore.domain.InstallOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

/**
 * Installs an APK through a PackageInstaller session. The payload is streamed from a `.bin`
 * file, so no `.apk` file name is ever required and no FileProvider is involved.
 */
class ApkInstaller(private val context: Context) {
    fun hasInstallPermission(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun launch(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    suspend fun install(file: File, expectedPackage: String): InstallOutcome = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            Diagnostics.errorDetail("INSTALL", "安装包为空或不存在 · $expectedPackage", "路径 ${file.absolutePath}")
            return@withContext InstallOutcome.Failure("安装包为空或不存在")
        }
        Diagnostics.info("INSTALL", "开始安装 · $expectedPackage · ${file.length()} 字节")

        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setInstallLocation(PackageInfo.INSTALL_LOCATION_AUTO)
        }

        val sessionId = try {
            installer.createSession(params)
        } catch (e: Exception) {
            Diagnostics.error("INSTALL", "无法创建安装会话 · $expectedPackage", e)
            return@withContext InstallOutcome.Failure("无法创建安装会话：${e.message ?: "未知错误"}")
        }

        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base", 0L, file.length()).use { output ->
                    file.inputStream().use { input -> input.copyTo(output, 64 * 1024) }
                    session.fsync(output)
                }

                val status = withTimeoutOrNull(INSTALL_TIMEOUT_MS) {
                    commitAndAwait(session, sessionId)
                } ?: return@withContext InstallOutcome.Failure("安装超时，请重试").also {
                    Diagnostics.errorDetail("INSTALL", "安装超时 · $expectedPackage", "等待系统回调超过 $INSTALL_TIMEOUT_MS ms")
                }

                val outcome = when (status.code) {
                    PackageInstaller.STATUS_SUCCESS -> InstallOutcome.Success
                    PackageInstaller.STATUS_FAILURE_ABORTED -> InstallOutcome.Failure("安装已取消")
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallOutcome.Failure("安装被系统阻止，请检查未知来源权限")
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallOutcome.Failure(
                        "与已安装版本冲突，通常是因为签名不一致。请确认下载的是同一签名的安装包",
                    )
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> InstallOutcome.Failure("安装包与当前系统不兼容")
                    PackageInstaller.STATUS_FAILURE_INVALID -> InstallOutcome.Failure("安装包无效或已损坏")
                    PackageInstaller.STATUS_FAILURE_STORAGE -> InstallOutcome.Failure("存储空间不足")
                    else -> InstallOutcome.Failure(status.message?.takeIf { it.isNotBlank() } ?: "安装失败（${status.code}）")
                }
                // 系统只给一个 code，出错时把原始状态与文案一并留下，否则用户只能看到被翻译过的结论。
                if (outcome is InstallOutcome.Failure) {
                    Diagnostics.errorDetail(
                        "INSTALL",
                        "安装失败 · $expectedPackage · ${outcome.message}",
                        "状态码 ${status.code}\n系统文案 ${status.message ?: "—"}\n文件 ${file.length()} 字节",
                    )
                } else {
                    Diagnostics.info("INSTALL", "安装成功 · $expectedPackage")
                }
                outcome
            }
        } catch (e: CancellationException) {
            Diagnostics.warn("INSTALL", "安装被取消 · $expectedPackage")
            throw e
        } catch (e: Exception) {
            Diagnostics.error("INSTALL", "安装异常 · $expectedPackage", e)
            InstallOutcome.Failure("安装失败：${e.message ?: e.javaClass.simpleName}")
        } finally {
            runCatching { installer.abandonSession(sessionId) }
        }
    }

    private suspend fun commitAndAwait(
        session: PackageInstaller.Session,
        sessionId: Int,
    ): Status = suspendCancellableCoroutine { continuation ->
        val action = "${context.packageName}.INSTALL_RESULT.$sessionId"
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    val confirmation = IntentCompat.getParcelableExtra(
                        intent,
                        Intent.EXTRA_INTENT,
                        Intent::class.java,
                    )
                    confirmation?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (confirmation != null) {
                        runCatching { context.startActivity(confirmation) }
                    }
                    return
                }
                runCatching { context.unregisterReceiver(this) }
                if (continuation.isActive) {
                    continuation.resume(
                        Status(
                            code = status,
                            message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
                        ),
                    )
                }
            }
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            android.content.IntentFilter(action),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val flags = PendingIntentFlags.mutable()
        val pendingIntent = android.app.PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(action).setPackage(context.packageName),
            flags,
        )

        try {
            session.commit(pendingIntent.intentSender)
        } catch (e: Exception) {
            runCatching { context.unregisterReceiver(receiver) }
            if (continuation.isActive) continuation.resume(Status(code = -1, message = e.message))
        }

        continuation.invokeOnCancellation {
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { session.close() }
        }
    }

    private data class Status(val code: Int, val message: String?)

    private object PendingIntentFlags {
        fun mutable(): Int =
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    android.app.PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }
    }

    private companion object {
        const val INSTALL_TIMEOUT_MS = 10L * 60L * 1000L
    }
}
