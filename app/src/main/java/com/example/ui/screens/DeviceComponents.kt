package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DeviceCategory
import com.example.data.local.TrafficSnapshotEntity

fun DeviceCategory.icon(): ImageVector = when (this) {
    DeviceCategory.PHONE -> Icons.Outlined.Smartphone
    DeviceCategory.PC -> Icons.Outlined.Computer
    DeviceCategory.TV -> Icons.Outlined.Tv
    DeviceCategory.ROUTER -> Icons.Outlined.Router
    DeviceCategory.IOT -> Icons.Outlined.Memory
    DeviceCategory.UNKNOWN -> Icons.Outlined.DevicesOther
}

@Composable
fun DeviceCategory.label(): String = stringResource(
    when (this) {
        DeviceCategory.PHONE -> R.string.cat_phone
        DeviceCategory.PC -> R.string.cat_pc
        DeviceCategory.TV -> R.string.cat_tv
        DeviceCategory.ROUTER -> R.string.cat_router
        DeviceCategory.IOT -> R.string.cat_iot
        DeviceCategory.UNKNOWN -> R.string.cat_unknown
    }
)

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun DeviceIconBadge(
    category: DeviceCategory,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.icon(),
            contentDescription = stringResource(R.string.cd_device_icon),
            tint = iconTint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun TrafficSparkline(
    snapshots: List<TrafficSnapshotEntity>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    if (snapshots.size < 2) return
    val ordered = snapshots.sortedBy { it.timestampMs }
    val values = ordered.map { (it.rxRateKbps + it.txRateKbps).toFloat() }
    val maxVal = values.maxOrNull()?.coerceAtLeast(10f) ?: 10f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        val w = size.width
        val h = size.height
        val stepX = w / (values.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        values.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = h - (v / maxVal) * h
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevY = h - (values[idx - 1] / maxVal) * h
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
            if (idx == values.lastIndex) {
                fillPath.lineTo(x, h)
                fillPath.close()
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )

        val lastY = h - (values.last() / maxVal) * h
        drawCircle(
            color = lineColor,
            radius = 4.dp.toPx(),
            center = Offset(w, lastY),
        )
    }
}
