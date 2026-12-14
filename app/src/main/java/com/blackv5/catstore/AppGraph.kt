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

    /**
     * 首帧用的设置快照（同步读一次盘）。
     *
     * 主题必须在第一帧就正确，而 [SettingsStore.load] 是挂起函数：等它跑完再套深色，
     * 用户会先看到一帧浅色再跳黑。这里只用来初始化界面状态，真正的规范化交给 load。
     */
    val initialSettings = settings.peekSync()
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
