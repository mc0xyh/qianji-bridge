package com.mc0xy.qianjibridge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mc0xy.qianjibridge.ui.AppRoot
import com.mc0xy.qianjibridge.ui.theme.AppTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val editRecordId = intent?.getStringExtra(EXTRA_EDIT_RECORD_ID)
        setContent {
            AppTheme {
                AppRoot(startEditRecordId = editRecordId)
            }
        }
    }

    companion object {
        const val EXTRA_EDIT_RECORD_ID = "edit_record_id"
    }
}
