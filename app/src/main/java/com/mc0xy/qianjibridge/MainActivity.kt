package com.mc0xy.qianjibridge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.ui.AppRoot
import com.mc0xy.qianjibridge.ui.theme.AppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // singleTask 复用实例时经 onNewIntent 更新，组合内读取可响应变化
    private var startEditId: String? by mutableStateOf(null)
    private var pendingSendDeeplink: String? = null
    private var pendingSendRecordId: String? = null
    private var snackbarMessage: String? by mutableStateOf(null)
    private var snackbarNonce: Int by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        consumeIntent(intent)
        setContent {
            AppTheme {
                AppRoot(
                    startEditRecordId = startEditId,
                    snackbarMessage = snackbarMessage,
                    snackbarNonce = snackbarNonce,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // 主界面已在前台：此时转发 deeplink 给钱迹不会被后台启动限制拦截。
        // 这是后台识别完成后「主界面先调起 → 再调起钱迹」两跳的第二跳。
        sendPendingDeeplink()
    }

    private fun consumeIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA_EDIT_RECORD_ID)?.let { startEditId = it }
        intent?.getStringExtra(EXTRA_SEND_DEEPLINK)?.let { deeplink ->
            pendingSendDeeplink = deeplink
            pendingSendRecordId = intent.getStringExtra(EXTRA_SEND_RECORD_ID)
            // 已处于前台（如正在浏览应用时被路由）：不一定再走 onResume，直接发送
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                sendPendingDeeplink()
            }
        }
    }

    private fun sendPendingDeeplink() {
        val deeplink = pendingSendDeeplink ?: return
        val recordId = pendingSendRecordId
        pendingSendDeeplink = null
        pendingSendRecordId = null

        val now = System.currentTimeMillis()
        if (now - lastSentAtMs < QIANJI_RATE_LIMIT_MS) {
            snackbarMessage = "钱迹 3 秒内限记一次，请稍后在历史记录中重发"
            snackbarNonce++
            return
        }

        val ok = QianjiDeeplink.send(this, deeplink)
        if (ok) {
            lastSentAtMs = now
        }
        if (!recordId.isNullOrEmpty()) {
            lifecycleScope.launch {
                val prev = HistoryStore.get(this@MainActivity, recordId) ?: return@launch
                HistoryStore.update(
                    this@MainActivity,
                    prev.copy(
                        status = if (ok) RecordStatus.SENT else RecordStatus.FAILED,
                        detail = if (ok) "已发送到钱迹" else "唤起钱迹失败，请确认已安装并登录钱迹",
                    ),
                )
            }
        }
        snackbarMessage = if (ok) "已发送到钱迹，去确认吧" else "唤起钱迹失败，请确认已安装并登录钱迹"
        snackbarNonce++
    }

    /** 首次打开时顺带请求通知权限（后台识别的进度通知依赖它） */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_EDIT_RECORD_ID = "edit_record_id"

        /** 附带此 extra 时，主界面回到前台后立即把 deeplink 发给钱迹 */
        const val EXTRA_SEND_DEEPLINK = "send_deeplink"

        /** 配合 [EXTRA_SEND_DEEPLINK]，发送完成后真实回写对应历史记录状态 */
        const val EXTRA_SEND_RECORD_ID = "send_record_id"

        /** 钱迹官方限制客户端 3 秒内只能提交一次自动记账 */
        const val QIANJI_RATE_LIMIT_MS = 3000L

        @Volatile
        var lastSentAtMs: Long = 0L
    }
}
