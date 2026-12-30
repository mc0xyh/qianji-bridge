package com.mc0xy.qianjibridge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.ui.pages.AccountMappingPage
import com.mc0xy.qianjibridge.ui.pages.CategoryMappingPage
import com.mc0xy.qianjibridge.ui.pages.EditBillPage
import com.mc0xy.qianjibridge.ui.pages.HistoryPage
import com.mc0xy.qianjibridge.ui.pages.SettingsPage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage

/** 路由键（配合 miuix-nav 原生转场与侧滑返回） */
sealed interface Screen : NavKey {
    data object Main : Screen
    data object Mapping : Screen
    data object Accounts : Screen
    data class Edit(val recordId: String) : Screen
}

@Composable
fun AppRoot(
    startEditRecordId: String?,
    snackbarMessage: String? = null,
    snackbarNonce: Int = 0,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val backStack = remember {
        if (!startEditRecordId.isNullOrEmpty()) {
            navBackStackOf(Screen.Main, Screen.Edit(startEditRecordId))
        } else {
            navBackStackOf(Screen.Main)
        }
    }
    // 瞬态内存缓存：点击历史卡片跳转时首帧直出记录，避免异步读盘造成展开动画闪白
    val initialRecords = remember { mutableStateMapOf<String, HistoryRecord>() }

    fun pushUnique(route: Screen) {
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun pop() {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    // 通知/后台服务唤起新意图时路由到对应编辑页（MainActivity onNewIntent 更新入参）
    LaunchedEffect(startEditRecordId) {
        if (!startEditRecordId.isNullOrEmpty()) {
            pushUnique(Screen.Edit(startEditRecordId))
        }
    }

    // 使用 Miuix Snackbar 承接一次性反馈（替代系统 Toast）
    LaunchedEffect(snackbarNonce) {
        if (snackbarNonce > 0 && !snackbarMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMessage)
        }
    }

    val surfaceColor = MiuixTheme.colorScheme.surface
    val expandTransition = remember(surfaceColor) {
        NavTransitions.expansion(containerColor = surfaceColor)
    }

    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = ::pop,
        transition = NavTransitions.MiuixDefault,
    ) {
        entry<Screen.Main> {
            MainScreen(
                snackbarHostState = snackbarHostState,
                onEditHistory = { record ->
                    initialRecords[record.id] = record
                    pushUnique(Screen.Edit(record.id))
                },
                onNewEdit = { pushUnique(Screen.Edit("")) },
                onNavigate = ::pushUnique,
            )
        }
        entry<Screen.Edit>(
            transition = expandTransition,
            swipeDismiss = NavSwipeDirection.LeftToRight,
        ) { route ->
            EditBillPage(
                recordId = route.recordId,
                initialRecord = initialRecords[route.recordId],
                onBack = ::pop,
            )
        }
        entry<Screen.Mapping>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            CategoryMappingPage(onBack = ::pop)
        }
        entry<Screen.Accounts>(swipeDismiss = NavSwipeDirection.LeftToRight) {
            AccountMappingPage(onBack = ::pop)
        }
    }
}

@Composable
private fun MainScreen(
    snackbarHostState: SnackbarHostState,
    onEditHistory: (HistoryRecord) -> Unit,
    onNewEdit: () -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = PagerNavigationSpringSpec,
    )
    // 每个 pager 页各自持有独立的 ScrollBehavior，避免切换 Tab 时顶栏折叠态互串
    val historyScrollBehavior = MiuixScrollBehavior()
    val settingsScrollBehavior = MiuixScrollBehavior()
    val activeScrollBehavior = if (tab == 0) historyScrollBehavior else settingsScrollBehavior
    // 程序化切换意图锁：避免快速连点 Tab 时与 currentPage 回写相互打架
    var isNavigating by remember { mutableStateOf(false) }
    var navJob by remember { mutableStateOf<Job?>(null) }
    // 记录页面内容的 backdrop，供 Glass 顶栏/弹层采样做渐进模糊
    val backdrop = rememberLayerBackdrop()

    LaunchedEffect(pagerState.currentPage, isNavigating) {
        if (!isNavigating && pagerState.currentPage != tab) {
            tab = pagerState.currentPage
        }
    }
    LaunchedEffect(pagerState.interactionSource) {
        // 仅在用户真实手势拖拽时释放意图锁；不要用 isScrollInProgress，
        // 因为 springAnimateToPage 自身也会把它置为 true 导致切页动画被立刻取消
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start && isNavigating) {
                navJob?.cancel()
                isNavigating = false
            }
        }
    }

    fun selectTab(index: Int) {
        if (index == tab && !isNavigating) return
        tab = index
        isNavigating = true
        navJob?.cancel()
        val job = scope.launch {
            try {
                // 使用 Miuix 官方弹簧物理曲线切页，与手势滑动手感统一
                pagerState.springAnimateToPage(index)
            } finally {
                if (navJob === coroutineContext[Job]) {
                    isNavigating = false
                }
            }
        }
        navJob = job
    }

    // 历史/设置底部玻璃导航项（图标缓存为 ImageVector，按 miuix-components 规范）
    val navigationItems = remember {
        listOf(
            GlassNavigationItem(MiuixIcons.Symbol.Recent.toImageVector(), "历史", "历史"),
            GlassNavigationItem(MiuixIcons.Symbol.AppSettings.toImageVector(), "设置", "设置"),
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(state = snackbarHostState) },
        topBar = {
            GlassTopAppBar(
                title = "钱迹桥",
                largeTitle = "钱迹桥",
                scrollBehavior = activeScrollBehavior,
                backdrop = backdrop,
                progressiveBlur = true,
            )
        },
        bottomBar = {
            GlassNavigationBar(
                items = navigationItems,
                selectedIndex = tab,
                onSelect = ::selectTab,
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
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
                flingBehavior = flingBehavior,
            ) { page ->
                if (page == 0) {
                    HistoryPage(
                        topPadding = innerPadding.calculateTopPadding(),
                        bottomPadding = innerPadding.calculateBottomPadding(),
                        scrollBehavior = historyScrollBehavior,
                        isVisible = tab == 0,
                        onEdit = onEditHistory,
                    )
                } else {
                    SettingsPage(
                        topPadding = innerPadding.calculateTopPadding(),
                        bottomPadding = innerPadding.calculateBottomPadding(),
                        scrollBehavior = settingsScrollBehavior,
                        backdrop = backdrop,
                        snackbarHostState = snackbarHostState,
                        isVisible = tab == 1,
                        onNavigate = onNavigate,
                        onManualEdit = onNewEdit,
                    )
                }
            }
        }
    }
}
