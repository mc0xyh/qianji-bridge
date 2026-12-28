package com.mc0xy.qianjibridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.mc0xy.qianjibridge.ui.AppRoot
import com.mc0xy.qianjibridge.ui.theme.AppTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        val editRecordId = intent?.getStringExtra(EXTRA_EDIT_RECORD_ID)
        setContent {
            AppTheme {
                AppRoot(startEditRecordId = editRecordId)
            }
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
    }
}
