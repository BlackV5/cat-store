package com.blackv5.catstore.ui.liquid

import kotlinx.coroutines.android.awaitFrame as awaitChoreographerFrame

/** 等下一帧（参考项目 Android actual 的等价实现）。 */
suspend fun awaitFrame() {
    awaitChoreographerFrame()
}
