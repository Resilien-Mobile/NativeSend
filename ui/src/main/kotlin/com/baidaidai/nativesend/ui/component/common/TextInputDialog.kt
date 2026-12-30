package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview

/**
 * 展示可复用的文字输入与确认弹窗，保留输入状态并将确认内容交给调用方。
 *
 * ```kotlin
 * TextInputDialog(
 *     dialogTitle = "设备名称",
 *     placeholder = "在附近设备中显示的名称",
 *     confirmButtonText = "保存",
 *     initialInput = "我的手机",
 *     onDismiss = onDismiss,
 *     onConfirm = onUpdateAlias,
 * )
 * ```
 *
 * @param modifier 应用到弹窗容器的布局约束。
 * @param dialogTitle 弹窗标题，同时作为已保存输入状态的键；标题变更时使用对应初始输入。
 * @param placeholder 输入为空时显示的占位文字。
 * @param confirmButtonText 确认按钮文案，例如添加、连接或保存。
 * @param initialInput 首次创建该标题对应输入状态时使用的原始内容，后续重组不覆盖用户已编辑的输入。
 * @param isMultilineInput 是否显示 5–10 行的多行输入区域；为 false 时仅允许单行展示。
 * @param isNumericInput 是否只保留新输入中的数字字符，并显示数字键盘。
 * @param maxInputLength 编辑时允许保留的最大字符数，须为非负值；多行默认十万字符，单行默认两百字符。
 * @param isInputValid 对去除首尾空白后的当前输入执行校验，返回 true 时启用确认按钮；默认要求非空白。
 * @param onDismiss 用户取消、返回或点击弹窗外部时触发，由调用方清理可见标记。
 * @param onConfirm 确认按钮可用且用户点击时触发，传入已去除首尾空白的输入；关闭弹窗由调用方处理。
 */
@Composable
fun TextInputDialog(
    modifier: Modifier = Modifier,
    dialogTitle: String,
    placeholder: String,
    confirmButtonText: String,
    initialInput: String = "",
    isMultilineInput: Boolean = false,
    isNumericInput: Boolean = false,
    maxInputLength: Int = if (isMultilineInput) 100_000 else 200,
    isInputValid: (String) -> Boolean = {

        it.isNotBlank()

    },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {

    // 按标题保存的输入草稿
    var inputText by rememberSaveable(dialogTitle) {

        mutableStateOf(value = initialInput)

    }
    // 输入校验与确认动作
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {

            Text(text = dialogTitle)

        },
        text = {

            OutlinedTextField(
                value = inputText,
                onValueChange = {

                    inputText =
                        if (isNumericInput) it
                            .filter(predicate = Char::isDigit)
                            .take(n = maxInputLength) else it.take(n = maxInputLength)

                },
                modifier = Modifier.fillMaxWidth(),
                label = {

                    Text(text = placeholder)

                },
                singleLine = !isMultilineInput,
                minLines = if (isMultilineInput) 5 else 1,
                maxLines = if (isMultilineInput) 10 else 1,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isNumericInput) KeyboardType.Number else KeyboardType.Text,
                ),
            )

        },
        confirmButton = {

            Button(
                onClick = {

                    onConfirm(inputText.trim())

                },
                enabled = isInputValid(inputText.trim()),
            ) {

                Text(text = confirmButtonText)

            }

        },
        dismissButton = {

            TextButton(onClick = onDismiss) {

                Text(text = "取消")

            }

        },
        modifier = modifier
    )

}

/** 预览带初始值的设备名称输入框。 */
@Preview(showBackground = true)
@Composable
private fun TextInputDialogPreview() {

    MaterialTheme {

        TextInputDialog(
            dialogTitle = "设备名称",
            placeholder = "在附近设备中显示的名称",
            confirmButtonText = "保存",
            initialInput = "我的手机",
            onDismiss = {},
            onConfirm = {},
        )

    }

}
