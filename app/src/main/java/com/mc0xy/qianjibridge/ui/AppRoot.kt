@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.mc0xy.qianjibridge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.ui.pages.AccountMappingPage
import com.mc0xy.qianjibridge.ui.pages.CategoryMappingPage
import com.mc0xy.qianjibridge.ui.pages.EditBillPage
import com.mc0xy.qianjibridge.ui.pages.HistoryPage
import com.mc0xy.qianjibridge.ui.pages.SettingsPage
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 跨页面共享元素作用域（历史缩略图 ↔ 编辑页截图无缝过渡） */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** 共享元素修饰：两端使用相同 key（thumb-<recordId>）即建立无缝衔接动画 */
@Composable
fun Modifier.sharedThumb(key: String): Modifier {
    val sts = LocalSharedTransitionScope.current ?: return this
    val avs = LocalNavAnimatedVisibilityScope.current ?: return this
    return with(sts) {
        this@sharedThumb.sharedElement(rememberSharedContentState(key), avs)
    }
}

sealed interface Screen {
    data object Main : Screen
    data object Mapping : Screen
    data object Accounts : Screen
    data class Edit(val recordId: String) : Screen
}

@Composable
fun AppRoot(startEditRecordId: String?) {
    var screen by remember {
        mutableStateOf<Screen>(
            if (startEditRecordId != null) Screen.Edit(startEditRecordId) else Screen.Main,
        )
    }
    val pop: () -> Unit = { screen = Screen.Main }

    // 通知/后台服务唤起新意图时路由到对应编辑页（MainActivity onNewIntent 更新入参）
    LaunchedEffect(startEditRecordId) {
        if (!startEditRecordId.isNullOrEmpty() && screen != Screen.Edit(startEditRecordId)) {
            screen = Screen.Edit(startEditRecordId)
        }
    }

    BackHandler(enabled = screen != Screen.Main) { screen = Screen.Main }

    SharedTransitionLayout {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                if (targetState == Screen.Main) {
                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                }
            },
            label = "screenTransition",
        ) { s ->
            CompositionLocalProvider(
                LocalSharedTransitionScope provides this@SharedTransitionLayout,
                LocalNavAnimatedVisibilityScope provides this@AnimatedContent,
            ) {
                when (s) {
                    Screen.Main -> MainScreen(
                        onEditHistory = { screen = Screen.Edit(it.id) },
                        onNewEdit = { screen = Screen.Edit("") },
                        onNavigate = { screen = it },
                    )
                    is Screen.Edit -> EditBillPage(recordId = s.recordId, onBack = pop)
                    Screen.Mapping -> CategoryMappingPage(onBack = pop)
                    Screen.Accounts -> AccountMappingPage(onBack = pop)
                }
            }
        }
    }
}

@Composable
private fun MainScreen(
    onEditHistory: (com.mc0xy.qianjibridge.data.HistoryRecord) -> Unit,
    onNewEdit: () -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scrollBehavior = MiuixScrollBehavior()
    // 记录页面内容的 backdrop，供 Glass 顶栏/弹层采样做渐进模糊
    val backdrop = rememberLayerBackdrop()

    LaunchedEffect(tab) { pagerState.animateScrollToPage(tab) }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != tab) tab = pagerState.currentPage
    }

    // 历史/设置底部玻璃导航项（图标缓存为 ImageVector，按 miuix-components 规范）
    val navigationItems = remember {
        listOf(
            GlassNavigationItem(MiuixIcons.Symbol.Recent.toImageVector(), "历史", "历史"),
            GlassNavigationItem(MiuixIcons.Symbol.AppSettings.toImageVector(), "设置", "设置"),
        )
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "钱迹桥",
                largeTitle = "钱迹桥",
                scrollBehavior = scrollBehavior,
                backdrop = backdrop,
                progressiveBlur = true,
            )
        },
        bottomBar = {
            GlassNavigationBar(
                items = navigationItems,
                selectedIndex = tab,
                onSelect = { tab = it },
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                overscrollEffect = null,
            ) { page ->
                if (page == 0) {
                    HistoryPage(
                        topPadding = innerPadding.calculateTopPadding(),
                        bottomPadding = innerPadding.calculateBottomPadding(),
                        scrollBehavior = scrollBehavior,
                        onEdit = onEditHistory,
                    )
                } else {
                    SettingsPage(
                        topPadding = innerPadding.calculateTopPadding(),
                        bottomPadding = innerPadding.calculateBottomPadding(),
                        scrollBehavior = scrollBehavior,
                        backdrop = backdrop,
                        onNavigate = onNavigate,
                        onManualEdit = onNewEdit,
                    )
                }
            }
        }
    }
}
