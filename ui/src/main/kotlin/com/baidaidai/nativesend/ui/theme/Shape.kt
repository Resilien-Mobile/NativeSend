package com.baidaidai.nativesend.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** 为没有外层容器的 ListItem 列表按位置提供分组圆角。 */
@Composable
fun getExpressiveListItemShape(
    index: Int,
    list: List<*>,
): RoundedCornerShape {
    return when {
        list.size == 1 -> RoundedCornerShape(size = 16.dp)

        index == 0 -> RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 16.dp,
            bottomStart = 4.dp,
            bottomEnd = 4.dp,
        )

        index == list.lastIndex -> RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 4.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp,
        )

        else -> RoundedCornerShape(size = 4.dp)
    }
}
