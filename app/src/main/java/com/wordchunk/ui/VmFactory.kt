package com.wordchunk.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wordchunk.AppContainer
import com.wordchunk.WordChunkApp

/** 从任意 Composable 里取到依赖容器，避免每个屏幕都往下传参数。 */
@Composable
fun appContainer(): AppContainer {
    val context = LocalContext.current
    return remember(context) { (context.applicationContext as WordChunkApp).container }
}

/** 极简 ViewModel 工厂：单模块应用没必要引入 DI 框架。 */
class VmFactory(private val builder: () -> ViewModel) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = builder() as T
}

@Composable
inline fun <reified T : ViewModel> rememberViewModel(
    key: String? = null,
    crossinline builder: (AppContainer) -> T
): T {
    val container = appContainer()
    // crossinline 允许把 builder 调用包进 VmFactory 的闭包里，同时禁止非局部返回
    val factory = VmFactory { builder(container) }
    return viewModel(key = key, factory = factory)
}
