package cn.lifeos.app

import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Only the decorative backdrop is recorded. Labels and content never enter the blur layer. */
class FrostedScene(val source: GraphicsLayer,val blurred: GraphicsLayer) {
    var screenOrigin=Offset.Zero
    var ready=false
}

val LocalFrostedScene=staticCompositionLocalOf<FrostedScene?> {null}

@Composable fun rememberFrostedScene(): FrostedScene {
    val source=rememberGraphicsLayer()
    val blurred=rememberGraphicsLayer()
    return remember(source,blurred) {FrostedScene(source,blurred)}
}

@Composable fun Modifier.frostedSource(): Modifier {
    val scene=LocalFrostedScene.current ?: return this
    val view=LocalView.current
    val blurRadius=with(LocalDensity.current) {14.dp.toPx()}
    val blurEffect=remember(blurRadius) {BlurEffect(blurRadius,blurRadius,TileMode.Clamp)}
    return this.onGloballyPositioned {coordinates ->
        val location=IntArray(2);view.getLocationOnScreen(location)
        scene.screenOrigin=coordinates.positionInRoot()+Offset(location[0].toFloat(),location[1].toFloat())
    }.drawWithContent {
        if(Build.VERSION.SDK_INT>=31 && !scene.source.isReleased && !scene.blurred.isReleased) {
            scene.source.record {this@drawWithContent.drawContent()}
            scene.blurred.record {drawLayer(scene.source)}
            scene.blurred.renderEffect=blurEffect
            scene.ready=true
            drawLayer(scene.source)
        } else drawContent()
    }
}

/** Crop the shared blurred backdrop; an optional card wash replaces the uniform tint. */
@Composable fun Modifier.frostedFill(tint: Color, milk: Float=.12f, sheen: Float=.11f, colorWash: Brush?=null): Modifier {
    val scene=LocalFrostedScene.current
    val view=LocalView.current
    var screenPosition by remember {mutableStateOf(Offset.Zero)}
    return this.onGloballyPositioned {coordinates ->
        val location=IntArray(2);view.getLocationOnScreen(location)
        screenPosition=coordinates.positionInRoot()+Offset(location[0].toFloat(),location[1].toFloat())
    }.drawWithContent {
        val blurReady=Build.VERSION.SDK_INT>=31 && scene?.ready==true && !scene.blurred.isReleased
        if(blurReady) {
            val offset=screenPosition-scene!!.screenOrigin
            clipRect {translate(-offset.x,-offset.y) {drawLayer(scene.blurred)}}
        }
        val opacity=if(blurReady) milk else (milk+.12f).coerceAtMost(.4f)
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha=opacity*1.3f),Color.White.copy(alpha=opacity*.5f))))
        if(colorWash==null) drawRect(tint) else drawRect(colorWash)
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha=sheen),Color.Transparent),
            center=Offset(size.width*.15f,0f),radius=size.width.coerceAtLeast(1f)))
        drawContent()
    }
}
