package com.mc0xy.qianjibridge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 服务商图标：加载 lobehub SVG，失败时回退为首字母圆形头像 */
@Composable
fun ProviderIcon(providerId: String, name: String, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    var failed by remember(providerId) { mutableStateOf(false) }
    if (failed) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).ifEmpty { "?" },
                style = MiuixTheme.textStyles.main,
                color = MiuixTheme.colorScheme.onSecondaryContainer,
            )
        }
    } else {
        AsyncImage(
            model = ModelsDevRepository.iconUrl(providerId),
            contentDescription = name,
            modifier = modifier.size(size),
            onError = { failed = true },
        )
    }
}

/** 通用设置行 */
@Composable
fun SettingRow(
    title: String,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
) {
    BasicComponent(
        title = title,
        summary = summary,
        startAction = startAction,
        endActions = endActions,
        onClick = onClick,
        enabled = enabled,
    )
}

/** 带开关的设置行 */
@Composable
fun SwitchRow(title: String, summary: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            Switch(checked = checked, onCheckedChange = { onChange(it) })
        },
    )
}

/** 防抖文本输入框：停止输入 500ms 后提交；值未变化时不触发提交 */
@OptIn(FlowPreview::class)
@Composable
fun DebouncedTextField(
    initial: String,
    label: String,
    onCommit: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MiuixTheme.textStyles.main,
): TextFieldState {
    val state = rememberTextFieldState(initial)
    val initialText = remember { initial }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .debounce(500)
            .collect { if (it != initialText) onCommit(it) }
    }
    TextField(
        state = state,
        label = label,
        useLabelAsPlaceholder = true,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = textStyle,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
    return state
}

/** 简单的返回按钮（Miuix Symbol 图标） */
@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
            contentDescription = "返回",
        )
    }
}
