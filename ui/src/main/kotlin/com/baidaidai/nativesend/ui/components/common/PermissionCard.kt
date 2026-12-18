package com.baidaidai.nativesend.ui.components.common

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
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.uistate.HomeScreenActions

/**
 * 提示局域网访问所需的系统授权，并把用户操作交回中控权限动作。
 *
 * @param homeScreenActions 用户点击授权按钮时接收本地网络权限请求，由根布局执行系统弹窗或设置跳转。
 */
@Composable
fun PermissionCard(
    homeScreenActions: HomeScreenActions
) {

    Surface(
        shape = RoundedCornerShape(size = 22.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 20.dp),
            verticalArrangement = Arrangement.spacedBy(space = 10.dp),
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
            Button(onClick = homeScreenActions::requestLocalNetworkPermission) {

                Text(text = "允许访问局域网")

            }

        }

    }

}
