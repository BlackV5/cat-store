package com.blackv5.catstore

import android.content.Context
import android.os.Build
import com.blackv5.catstore.data.ApkInspector
import com.blackv5.catstore.data.ApkInstaller
import com.blackv5.catstore.data.GithubApi
import com.blackv5.catstore.data.ImportService
import com.blackv5.catstore.data.InstalledApps
import com.blackv5.catstore.data.LibraryStore
import com.blackv5.catstore.data.MirrorProbe
import com.blackv5.catstore.data.MirrorTester
import com.blackv5.catstore.data.PayloadDownloader
import com.blackv5.catstore.data.SettingsStore
import kotlinx.serialization.json.Json
import java.io.File

class AppGraph(context: Context) {
    private val appContext = context.applicationContext

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = true
    }

    val settings = SettingsStore(File(appContext.filesDir, "catstore/settings.json"), json)
    val library = LibraryStore(File(appContext.filesDir, "catstore/library.json"), json)
    val api = GithubApi(json) { settings.current.mirrors }
    val probe = MirrorProbe()
    val downloader = PayloadDownloader(appContext, probe)
    val inspector = ApkInspector(appContext)
    val installer = ApkInstaller(appContext)
    val installedApps = InstalledApps(appContext)
    val mirrorTester = MirrorTester()
    val importer = ImportService(appContext, api, inspector, json)
    val deviceAbis: List<String> = Build.SUPPORTED_ABIS.toList()
    val appSignature: String? = inspector.installed(appContext.packageName)?.signatureSha256
    val packageName: String = appContext.packageName
}
