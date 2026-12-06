package cn.lifeos.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Brief, once-per-cold-launch presentation; its caller controls the lifetime. */
@Composable
fun LaunchScreen() {
    Box(Modifier.fillMaxSize()) {
        Background(motionEnabled=false)
        Column(Modifier.align(Alignment.Center).padding(bottom=56.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(18.dp)) {
            Icon(painterResource(R.drawable.ic_life),contentDescription=null,tint=Color.Unspecified,modifier=Modifier.size(88.dp))
            Text("LIFE OS",fontSize=32.sp,lineHeight=42.sp,fontWeight=FontWeight.Medium,color=Ink,letterSpacing=2.sp)
            Text("让时间，慢慢清晰。",style=MaterialTheme.typography.bodyMedium,color=Muted)
        }
    }
}
