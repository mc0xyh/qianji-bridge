package com.mc0xy.qianjibridge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.layout.DialogMotion
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.glass.glassDialogSurface
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 区块标题：对齐 Card 行文字的起始位置（页面 gutter 12dp + 行内边距 16dp） */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    SmallTitle(
        text = text,
        modifier = modifier,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** 简化搜索输入框（Sheet 内使用，无展开态） */
@Composable
fun BasicInputField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    InputField(
        query = query,
        onQueryChange = onQueryChange,
        onSearch = { },
        expanded = false,
        onExpandedChange = { },
        label = label,
        modifier = modifier,
    )
}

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

/** 返回按钮：GlassIconButton（在 Glass 顶栏内自动继承玻璃材质） */
@Composable
fun BackButton(onBack: () -> Unit) {
    GlassIconButton(onClick = onBack) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
            contentDescription = "返回",
            modifier = Modifier.size(28.dp),
        )
    }
}

/** 模型图标：按模型 ID 关键词映射 lobehub 图标，回退服务商图标，再回退字母头像 */
@Composable
fun ModelIcon(modelId: String, providerId: String, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    var failed by remember(modelId) { mutableStateOf(false) }
    if (failed) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = modelId.take(1).ifEmpty { "?" },
                style = MiuixTheme.textStyles.main,
                color = MiuixTheme.colorScheme.onSecondaryContainer,
            )
        }
    } else {
        AsyncImage(
            model = ModelsDevRepository.modelIconUrl(modelId, providerId),
            contentDescription = modelId,
            modifier = modifier.size(size),
            onError = { failed = true },
        )
    }
}

/** 单输入编辑对话框：玻璃表面 + Glass 动效；每次打开生成独立草稿，取消不落库；确认后回调 */
@Composable
fun SettingsEditDialog(
    title: String,
    initial: String,
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
) {
    val draft = remember(show) { TextFieldState(initial) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    OverlayDialog(
        title = title,
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column {
            GlassTextField(
                state = draft,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.Default,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = "确定",
                    onClick = {
                        onConfirm(draft.text.toString().trim())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
}

/** 批量导入对话框：多行/逗号分隔文本 → 名称清单（去重、保序），实时预览解析结果 */
@Composable
fun BulkImportDialog(
    title: String,
    hint: String,
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val draft = remember(show) { TextFieldState() }

    // 实时解析预览：与「导入」按钮同一套分割规则
    val parsed by remember(show) {
        derivedStateOf {
            draft.text.toString()
                .split('\n', ',', '，', ';', '；', '、')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }
    }

    OverlayDialog(
        title = title,
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column {
            Text(
                text = hint,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            GlassTextField(
                state = draft,
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4, maxHeightInLines = 10),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            if (parsed.isNotEmpty()) {
                Text(
                    text = "将导入 ${parsed.size} 个名称：" + parsed.take(6).joinToString("、") +
                        if (parsed.size > 6) " 等" else "",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = "导入",
                    onClick = {
                        if (parsed.isNotEmpty()) onConfirm(parsed)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

/** 双输入编辑对话框（如自定义服务商：名称 + API 地址），玻璃表面 */
@Composable
fun TwoFieldEditDialog(
    title: String,
    label1: String,
    initial1: String,
    label2: String,
    initial2: String,
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    val draft1 = remember(show) { TextFieldState(initial1) }
    val draft2 = remember(show) { TextFieldState(initial2) }

    OverlayDialog(
        title = title,
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column {
            GlassTextField(
                state = draft1,
                label = label1,
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            )
            GlassTextField(
                state = draft2,
                label = label2,
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = "确定",
                    onClick = {
                        onConfirm(draft1.text.toString().trim(), draft2.text.toString().trim())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}
