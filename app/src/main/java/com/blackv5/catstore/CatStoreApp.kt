package com.blackv5.catstore

import android.app.Application
import android.os.Build
import com.blackv5.catstore.diagnostics.Diagnostics
import java.io.File

class CatStoreApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        // 日志最先起来：后面初始化出错时才有记录可查。
        // 顺带记下设备与版本，用户反馈问题时不必再追问环境。
        val environment = buildString {
            append("应用 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            append(" · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            append(" · ${Build.MANUFACTURER} ${Build.MODEL}")
            append(" · ${Build.SUPPORTED_ABIS.joinToString("/")}")
        }
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Diagnostics.install(File(filesDir, "catstore"), environment)
        Diagnostics.installCrashHandler(previousHandler)

        graph = AppGraph(this)
        graph.downloader.cleanupStaging()
        Diagnostics.info(
            "APP",
            "启动完成 · 镜像 ${graph.settings.current.mirrors.count { it.enabled }} 个启用 · " +
                "库内 ${graph.library.apps.value.size} 个应用",
        )
    }
}
