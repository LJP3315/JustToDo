package com.lyon.justtodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.justtodo.ui.home.HomeScreen
import com.lyon.justtodo.ui.home.HomeViewModel
import com.lyon.justtodo.ui.theme.JustToDoTheme

/**
 * 应用唯一 Activity。
 *
 * 只负责搭 Compose 环境；首页状态与数据全部由 [HomeViewModel] 持有，
 * 数据来自 Room 数据库（见 JustToDoApplication → AppRepository）。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JustToDoTheme {
                val application = LocalContext.current.applicationContext as JustToDoApplication
                val viewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(application.repository)
                )
                HomeScreen(viewModel)
            }
        }
    }
}
