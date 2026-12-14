package com.blackv5.catstore

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blackv5.catstore.ui.CatStoreRoot
import com.blackv5.catstore.ui.StoreViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as CatStoreApp).graph
        setContent {
            // 主题由 CatStoreRoot 内部按设置套上：深浅模式取决于持久化的偏好，
            // 放在这一层会先按系统值渲染一帧再跳变。
            val storeViewModel: StoreViewModel = viewModel(factory = StoreViewModel.factory(graph))
            CatStoreRoot(storeViewModel)
        }
    }
}
