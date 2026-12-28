package com.mc0xy.qianjibridge.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MiuixTheme(
        controller = remember { ThemeController(ColorSchemeMode.System) },
        content = content,
    )
}

/** 应用级语义色（Miuix 无内置 success/warning token） */
object AppColors {
    const val SUCCESS = 0xFF34C759
    const val WARNING = 0xFFED6C02
}
