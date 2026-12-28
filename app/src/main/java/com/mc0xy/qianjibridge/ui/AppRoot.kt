package com.mc0xy.qianjibridge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.ui.pages.CategoryMappingPage
import com.mc0xy.qianjibridge.ui.pages.EditBillPage
import com.mc0xy.qianjibridge.ui.pages.HistoryPage
import com.mc0xy.qianjibridge.ui.pages.ModelPickerPage
import com.mc0xy.qianjibridge.ui.pages.ProviderPickerPage
import com.mc0xy.qianjibridge.ui.pages.SettingsPage
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.Scaffold

sealed interface Screen {
    data object Main : Screen
    data class Edit(val recordId: String?) : Screen
    data object Providers : Screen
    data object Models : Screen
    data object Mapping : Screen
}

@Composable
fun AppRoot(startEditRecordId: String?) {
    var screen by remember {
        mutableStateOf<Screen>(if (startEditRecordId != null) Screen.Edit(startEditRecordId) else Screen.Main)
    }
    BackHandler(enabled = screen != Screen.Main) { screen = Screen.Main }

    when (val s = screen) {
        Screen.Main -> MainScreen(onNavigate = { screen = it })
        is Screen.Edit -> EditBillPage(recordId = s.recordId, onBack = { screen = Screen.Main })
        Screen.Providers -> ProviderPickerPage(onBack = { screen = Screen.Main })
        Screen.Models -> ModelPickerPage(onBack = { screen = Screen.Main })
        Screen.Mapping -> CategoryMappingPage(onBack = { screen = Screen.Main })
    }
}

@Composable
private fun MainScreen(onNavigate: (Screen) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(pageCount = { 2 })

    LaunchedEffect(tab) { pagerState.animateScrollToPage(tab) }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != tab) tab = pagerState.currentPage
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(title = "钱迹桥", expandable = false)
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
                    onEdit = { onNavigate(Screen.Edit(it.id)) },
                )
            } else {
                SettingsPage(topPadding = innerPadding.calculateTopPadding(), onNavigate = onNavigate)
            }
        }
    }
}
