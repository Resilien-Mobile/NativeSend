package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.byValue
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark

/**
 * 为普通输入和密码输入提供统一的 Material 3 Expressive 圆角填充样式，聚焦时加深底色。
 * 调用方持有编辑状态，负责初始化、校验和提交。输入限制只作用于用户的编辑和粘贴。
 *
 * ```kotlin
 * ExpressiveTextField(
 *     textFieldState = rememberTextFieldState(),
 *     placeholder = "文字或链接",
 *     maxInputLength = 100_000,
 *     lineLimits = TextFieldLineLimits.MultiLine(
 *         minHeightInLines = 5,
 *         maxHeightInLines = 10,
 *     ),
 * )
 * ```
 *
 * @param modifier 输入框的外部布局约束。
 * @param textFieldState 保存文本、选区与输入法组合状态，组件不复制文本。
 * @param placeholder 仅在内容为空时显示的占位文字，聚焦后仍可见，输入后消失。
 * @param maxInputLength 可保留的最大字符数，须为非负值。超长输入截取前缀。
 * @param keyboardType 数字和数字密码仅保留数字，密码类型使用安全输入框。
 * @param lineLimits 普通输入框的可见行数范围，密码始终单行。
 * @param textObfuscationMode 仅对密码生效，默认遮挡所有字符，显隐状态由调用方持有。
 * @param trailingIcon 输入框末尾的可选操作，例如显示或隐藏密码。
 */
@Composable
fun ExpressiveTextField(
    modifier: Modifier = Modifier,
    textFieldState: TextFieldState,
    placeholder: String,
    maxInputLength: Int,
    keyboardType: KeyboardType = KeyboardType.Text,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    textObfuscationMode: TextObfuscationMode = TextObfuscationMode.Hidden,
    trailingIcon: (@Composable () -> Unit)? = null,
) {

    // 先过滤数字，再按上限截取。超长粘贴仍保留可用部分。
    val inputTransformation = remember(keyboardType, maxInputLength) {

        val isNumericInput = keyboardType == KeyboardType.Number || keyboardType == KeyboardType.NumberPassword
        InputTransformation.byValue { _, proposedInput ->

            val allowedInput = if (isNumericInput) {

                proposedInput.filter(predicate = Char::isDigit)

            } else {

                proposedInput

            }
            if (allowedInput.length > maxInputLength) allowedInput.take(n = maxInputLength) else allowedInput

        }

    }

    // 明暗主题的容器亮度顺序相反，两种主题都让输入框比弹窗底色更深。
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = if (isSystemInDarkTheme()) {

        colorScheme.surfaceContainerLow

    } else {

        colorScheme.surfaceContainerHighest

    }
    val colors = TextFieldDefaults
        .tonalColors()
        .copy(
            unfocusedContainerColor = containerColor,
            focusedContainerColor = colorScheme.surfaceDim,
        )
    val shape = TextFieldDefaults.roundedShape
    val placeholderContent: @Composable () -> Unit = { Text(text = placeholder) }

    // 密码输入由安全组件负责遮挡，普通输入保留多行编辑和选区操作。
    if (keyboardType == KeyboardType.NumberPassword || keyboardType == KeyboardType.Password) {

        SecureTextField(
            state = textFieldState,
            placeholder = placeholderContent,
            trailingIcon = trailingIcon,
            inputTransformation = inputTransformation,
            textObfuscationMode = textObfuscationMode,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                autoCorrectEnabled = false,
            ),
            shape = shape,
            colors = colors,
            modifier = modifier
        )

    } else {

        TextField(
            state = textFieldState,
            placeholder = placeholderContent,
            trailingIcon = trailingIcon,
            inputTransformation = inputTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            lineLimits = lineLimits,
            shape = shape,
            colors = colors,
            modifier = modifier
        )

    }

}

/** 预览局域网地址为空时的占位文字与明暗底色。 */
@PreviewLightDark
@Composable
private fun ExpressiveTextFieldPreview() {

    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {

        ExpressiveTextField(
            textFieldState = rememberTextFieldState(),
            placeholder = "IP 地址或 IP:端口",
            maxInputLength = 200,
        )

    }

}
