package com.blackv5.catstore.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.blackv5.catstore.domain.ApkInfo
import com.blackv5.catstore.domain.InstalledAppInfo
import java.io.File

object Signatures {
    private const val HEX = "0123456789abcdef"

    fun of(info: PackageInfo): String? {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return null
            val current = signingInfo.apkContentsSigners
            if (current.isNotEmpty()) current else signingInfo.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: return null
        }
        if (signatures.isEmpty()) return null
        return signatures
            .map { sha256Hex(it.toByteArray()) }
            .sorted()
            .joinToString(":")
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        val builder = StringBuilder(digest.size * 2)
        digest.forEach { byte ->
            val value = byte.toInt() and 0xff
            builder.append(HEX[value ushr 4])
            builder.append(HEX[value and 0x0f])
        }
        return builder.toString()
    }
}

class ApkInspector(private val context: Context) {
    private val packageManager: PackageManager get() = context.packageManager

    fun inspect(file: File): ApkInfo? {
        if (!file.exists() || file.length() <= 0L) return null
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info = runCatching {
            packageManager.getPackageArchiveInfo(file.absolutePath, flags)
        }.getOrNull() ?: return null

        val applicationInfo = info.applicationInfo
        if (applicationInfo != null) {
            applicationInfo.sourceDir = file.absolutePath
            applicationInfo.publicSourceDir = file.absolutePath
        }
        val label = applicationInfo?.let { appInfo ->
            runCatching { packageManager.getApplicationLabel(appInfo).toString() }.getOrNull()
        }?.takeIf { it.isNotBlank() } ?: info.packageName

        return ApkInfo(
            packageName = info.packageName,
            versionName = info.versionName,
            versionCode = versionCodeOf(info),
            label = label,
            signatureSha256 = Signatures.of(info),
            file = file,
        )
    }

    fun installed(packageName: String): InstalledAppInfo? {
        val info = runCatching { packageManager.getPackageInfo(packageName, packageFlags()) }.getOrNull() ?: return null
        val appInfo = info.applicationInfo ?: return null
        val label = runCatching { packageManager.getApplicationLabel(appInfo).toString() }.getOrNull()
            ?: packageName
        return InstalledAppInfo(
            packageName = packageName,
            label = label,
            versionName = info.versionName,
            versionCode = versionCodeOf(info),
            signatureSha256 = Signatures.of(info),
        )
    }

    fun installedVersionCode(packageName: String): Long? =
        runCatching { versionCodeOf(packageManager.getPackageInfo(packageName, 0)) }.getOrNull()

    fun appIcon(packageName: String): android.graphics.drawable.Drawable? = runCatching {
        packageManager.getApplicationIcon(packageName)
    }.getOrNull()

    private fun packageFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
}

class InstalledApps(private val context: Context) {
    fun list(): List<InstalledAppInfo> {
        val packageManager = context.packageManager
        val launchable = runCatching {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(
                android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER),
                0,
            ).mapNotNull { it.activityInfo?.packageName }.toSet()
        }.getOrDefault(emptySet())

        val packages = runCatching {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(0)
        }.getOrDefault(emptyList())

        return packages.asSequence()
            .filter { info ->
                val app = info.applicationInfo ?: return@filter false
                // Cat Store itself is listed too: tracking your own app is the normal way to keep
                // the app updated from its own releases, so it must not be filtered out.
                app.packageName in launchable && (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0
            }
            .map { info ->
                val app = info.applicationInfo
                val label = app?.let {
                    runCatching { packageManager.getApplicationLabel(it).toString() }.getOrNull()
                } ?: info.packageName
                InstalledAppInfo(
                    packageName = info.packageName,
                    label = label,
                    versionName = info.versionName,
                    versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        info.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        info.versionCode.toLong()
                    },
                    signatureSha256 = Signatures.of(info),
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
