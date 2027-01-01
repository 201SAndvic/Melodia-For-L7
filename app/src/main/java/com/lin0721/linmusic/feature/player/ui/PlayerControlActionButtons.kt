package com.lin0721.linmusic.feature.player.ui

import android.media.AudioDeviceInfo
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lin0721.linmusic.core.ui.components.MelodiaIconButton
import com.lin0721.linmusic.core.ui.interaction.pressable
import com.lin0721.linmusic.core.ui.theme.MelodiaPress
import com.lin0721.linmusic.core.ui.theme.InfoCardRadius
import com.lin0721.linmusic.core.ui.theme.TextGray
import com.lin0721.linmusic.core.ui.theme.MelodiaSpacing

// 控件区底部次级入口：输出设备、分享、播放队列
// connectedDevice 非空时说明当前连着非扬声器设备（有线/蓝牙），图标换类型、变主题色，并在图标后显示设备名；扬声器播放时保持默认
@Composable
fun ActionButtons(
    onOutputDeviceClick: () -> Unit,
    onQueueClick: () -> Unit,
    onShareClick: () -> Unit,
    connectedDevice: AudioDeviceInfo? = null,
    compact: Boolean = false
) {
    val outputDeviceIcon = connectedDevice?.let { deviceIcon(it.type) } ?: Icons.Rounded.SpeakerGroup
    val outputDeviceTint = if (connectedDevice != null) MaterialTheme.colorScheme.primary else TextGray

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) MelodiaSpacing.sm else MelodiaSpacing.lg)
            .padding(top = if (compact) 0.dp else MelodiaSpacing.sm, bottom = if (compact) 0.dp else MelodiaSpacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f, fill = false)
                // 反馈交给里面的图标按钮，外层只是把设备名也纳入点击区
                .pressable(MelodiaPress.None, onClick = onOutputDeviceClick)
        ) {
            MelodiaIconButton(
                onClick = onOutputDeviceClick,
                modifier = Modifier.offset(x = if (compact) (-4).dp else (-12).dp)
            ) {
                Icon(outputDeviceIcon, contentDescription = "连接设备", tint = outputDeviceTint, modifier = Modifier.size(if (compact) 24.dp else 24.dp))
            }
            if (connectedDevice != null) {
                Text(
                    text = deviceLabel(connectedDevice),
                    color = outputDeviceTint,
                    fontSize = if (compact) 11.sp else 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .offset(x = (-8).dp)
                        .widthIn(max = 140.dp)
                )
            }
        }
        Row {
            MelodiaIconButton(onClick = onShareClick) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "分享",
                    tint = TextGray,
                    modifier = Modifier.size(if (compact) 24.dp else 24.dp)
                )
            }
            MelodiaIconButton(
                onClick = onQueueClick,
                modifier = Modifier.offset(x = if (compact) 4.dp else 12.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = if (compact) "切换播放队列与卡片" else "播放队列", tint = TextGray, modifier = Modifier.size(if (compact) 28.dp else 30.dp))
            }
        }
    }
}
