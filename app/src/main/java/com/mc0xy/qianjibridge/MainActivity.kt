package com.mc0xy.qianjibridge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.ui.AppRoot
import com.mc0xy.qianjibridge.ui.theme.AppTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // singleTask 复用实例时经 onNewIntent 更新，组合内读取可响应变化
    private var startEditId: String? by mutableStateOf(null)
    private var pendingSendDeeplink: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        consumeIntent(intent)
        setContent {
            AppTheme {
                AppRoot(startEditRecordId = startEditId)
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
            // 已处于前台（如正在浏览应用时被路由）：不一定再走 onResume，直接发送
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                sendPendingDeeplink()
            }
        }
    }

    private fun sendPendingDeeplink() {
        pendingSendDeeplink?.let { deeplink ->
            pendingSendDeeplink = null
            val ok = QianjiDeeplink.send(this, deeplink)
            Toast.makeText(
                this,
                if (ok) "已发送到钱迹，去确认吧" else "唤起钱迹失败，请确认已安装并登录钱迹",
                Toast.LENGTH_SHORT,
            ).show()
        }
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
    }
}
