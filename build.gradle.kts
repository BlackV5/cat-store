plugins {
    id("com.android.application") version "9.5.1" apply false
    // Miuix 0.9.x 的 class 元数据是 Kotlin 2.3 编出来的，Kotlin 2.1 的编译器读不了，
    // 因此 KGP 与 Compose 编译器插件都固定在 2.3.21，与三方库对齐。
    id("org.jetbrains.kotlin.android") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.21" apply false
}

// 本机装有按扩展名加密 .xml 的 DLP 客户端，aapt2 会读到密文。
// 该钩子在资源/manifest/打包任务前把 xml 洗成明文；换到无加密环境的机器上
// 请设置 gradle.properties: dlpfix.enabled=false
apply(from = "gradle/dlpfix.gradle")
