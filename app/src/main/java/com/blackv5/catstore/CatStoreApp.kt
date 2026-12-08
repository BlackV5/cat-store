package com.blackv5.catstore

import android.app.Application

class CatStoreApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.downloader.cleanupStaging()
    }
}
