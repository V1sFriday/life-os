package cn.lifeos.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale

@Composable
fun TimePieChart(shares: List<CategoryShare>) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(208.dp).semantics { contentDescription = "时间分布饼图" }) {
            if (shares.isEmpty()) {
                drawCircle(Color(0xffbcc8b4).copy(alpha = .45f), style = Stroke(2.dp.toPx()))
            } else {
                var angle = -90f
                shares.forEachIndexed { index, share ->
                    val sweep = if (index == shares.lastIndex) 270f - angle else (share.fraction * 360).toFloat()
                    drawArc(Color(share.category.color), angle, sweep, useCenter = true, size = Size(size.width, size.height))
                    angle += sweep
                }
            }
        }
        if (shares.isEmpty()) Text("暂无记录", style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
    shares.forEach { share ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(10.dp)) { drawCircle(Color(share.category.color)) }
            Text(share.category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (share.fraction < .001) "<0.1%" else NumberFormat.getPercentInstance(Locale.CHINA).apply { maximumFractionDigits = 1 }.format(share.fraction),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Text(durationText(share.duration), style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
    }
}
