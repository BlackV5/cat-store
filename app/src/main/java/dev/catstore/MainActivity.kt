package dev.catstore

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.catstore.ui.CatStoreRoot
import dev.catstore.ui.StoreViewModel
import dev.catstore.ui.theme.CatStoreTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as CatStoreApp).graph
        setContent {
            CatStoreTheme {
                val storeViewModel: StoreViewModel = viewModel(factory = StoreViewModel.factory(graph))
                CatStoreRoot(storeViewModel)
            }
        }
    }
}
