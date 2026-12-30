package com.baidaidai.nativesend.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * 为没有外层容器的 ListItem 列表按位置提供分组圆角。
 *
 * `getExpressiveListItemShape(index = index, list = items)`
 *
 * @param index 当前项目在列表中的零起始位置，调用方须保证其属于 list.indices。
 * @param list 当前分组内按显示顺序排列的非空完整列表，用其大小和末尾位置判断首尾圆角。
 * @return 单项四角 16 dp；首尾项外侧 16 dp、内侧 4 dp；中间项四角 4 dp 的形状。
 */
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
