package com.mc0xy.qianjibridge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.ui.pages.AccountMappingPage
import com.mc0xy.qianjibridge.ui.pages.CategoryMappingPage
import com.mc0xy.qianjibridge.ui.pages.EditBillPage
import com.mc0xy.qianjibridge.ui.pages.HistoryPage
import com.mc0xy.qianjibridge.ui.pages.ModelPickerPage
import com.mc0xy.qianjibridge.ui.pages.ProviderPickerPage
import com.mc0xy.qianjibridge.ui.pages.SettingsPage
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.Scaffold

sealed interface Screen {
    data object Main : Screen
    data class Edit(val recordId: String?) : Screen
    data object Providers : Screen
    data object Models : Screen
    data object Mapping : Screen
    data object Accounts : Screen
}

@Composable
fun AppRoot(startEditRecordId: String?) {
    var screen by remember {
        mutableStateOf<Screen>(if (startEditRecordId != null) Screen.Edit(startEditRecordId) else Screen.Main)
    }
    val pop: () -> Unit = { screen = Screen.Main }
    BackHandler(enabled = screen != Screen.Main) { screen = Screen.Main }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            // 前进：新页从右侧滑入；返回：旧页向右滑出（对齐 Miuix 导航转场方向）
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
        when (s) {
            Screen.Main -> MainScreen(onNavigate = { screen = it })
            is Screen.Edit -> EditBillPage(recordId = s.recordId, onBack = pop)
            Screen.Providers -> ProviderPickerPage(onBack = pop, onPicked = { screen = Screen.Models })
            Screen.Models -> ModelPickerPage(onBack = pop)
            Screen.Mapping -> CategoryMappingPage(onBack = pop)
            Screen.Accounts -> AccountMappingPage(onBack = pop)
        }
    }
}

@Composable
private fun MainScreen(onNavigate: (Screen) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scrollBehavior = MiuixScrollBehavior()

    LaunchedEffect(tab) { pagerState.animateScrollToPage(tab) }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != tab) tab = pagerState.currentPage
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = "钱迹桥",
                    scrollBehavior = scrollBehavior,
                )
                TabRow(
                    tabs = listOf("历史", "设置"),
                    selectedTabIndex = tab,
                    onTabSelected = { tab = it },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        },
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            overscrollEffect = null,
        ) { page ->
            if (page == 0) {
                HistoryPage(
                    topPadding = innerPadding.calculateTopPadding(),
                    scrollBehavior = scrollBehavior,
                    onEdit = { onNavigate(Screen.Edit(it.id)) },
                )
            } else {
                SettingsPage(
                    topPadding = innerPadding.calculateTopPadding(),
                    scrollBehavior = scrollBehavior,
                    onNavigate = onNavigate,
                )
            }
        }
    }
}
