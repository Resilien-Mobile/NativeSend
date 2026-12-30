package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R

/**
 * 提示局域网访问所需的系统授权，并把用户操作交回中控权限动作。
 *
 * ```kotlin
 * PermissionCard(onRequestLocalNetworkPermission = onRequestPermission)
 * ```
 *
 * @param modifier 网络授权卡片的布局参数。
 * @param onRequestLocalNetworkPermission 用户点击授权按钮时接收本地网络权限请求，由根布局执行系统弹窗或设置跳转。
 */
@Composable
fun PermissionCard(
    modifier: Modifier = Modifier,
    onRequestLocalNetworkPermission: () -> Unit,
) {

    Surface(
        shape = RoundedCornerShape(size = 22.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier
    ) {

        Column(
            verticalArrangement = Arrangement.spacedBy(space = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 20.dp)
        ) {

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space = 10.dp),
            ) {

                Icon(
                    painter = painterResource(id = R.drawable.material_symbols_wifi),
                    contentDescription = null,
                )
                Text(
                    text = "需要附近网络权限",
                    style = MaterialTheme.typography.titleSmall,
                )

            }
            Text(
                text = "允许访问本地网络，才能发现设备和收发文件。",
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onRequestLocalNetworkPermission) {

                Text(text = "允许访问局域网")

            }

        }

    }

}

/** 预览尚未授权时的局域网访问提示。 */
@Preview(showBackground = true)
@Composable
private fun PermissionCardPreview() {

    MaterialTheme {

        PermissionCard(onRequestLocalNetworkPermission = {})

    }

}
