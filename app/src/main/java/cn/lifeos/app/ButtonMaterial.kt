package cn.lifeos.app

import android.graphics.Bitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Small, shared surface texture; fixed to each button and never animated. */
private object FrostedButtonGrain {
    val brush: Brush by lazy {
        val side=128
        fun noise(x: Int,y: Int): Int {
            var value=x*374761393+y*668265263+0x632be59b
            value=(value xor (value ushr 13))*1274126177
            return (value xor (value ushr 16)) and 255
        }
        val pixels=IntArray(side*side) {index ->
            val x=index%side;val y=index/side
            val grain=(noise(x,y)*.85f+noise(x/2+31,y/2+67)*.15f-127.5f)/127.5f
            val alpha=(kotlin.math.abs(grain)*if(grain>0) 24 else 7).roundToInt()
            (alpha shl 24) or if(grain>0) 0x00ffffff else 0
        }
        val image=Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888).asImageBitmap()
        ShaderBrush(ImageShader(image,TileMode.Repeated,TileMode.Repeated))
    }
}

/** The finish is painted below content: no grain on glyphs, and no perimeter stroke. */
fun Modifier.buttonMaterial(cornerRadius: Dp=28.dp,visualHeight: Dp?=null,pressAmount: Float=0f): Modifier = drawWithCache {
    val top=visualHeight?.let {((size.height-it.toPx())*.5f).coerceAtLeast(0f)} ?: 0f
    val face=Rect(0f,top,size.width,size.height-top)
    val radius=cornerRadius.toPx().coerceAtMost(face.height*.5f)
    val mask=Path().apply {addRoundRect(RoundRect(face,CornerRadius(radius,radius)))}
    val sheen=Brush.radialGradient(listOf(Color.White.copy(alpha=.075f+.055f*pressAmount),Color.White.copy(alpha=.015f),Color.Transparent),
        center=Offset(face.width*(.24f+.18f*pressAmount),face.top-face.height*.45f),radius=(face.width*.67f).coerceAtLeast(face.height*1.6f))
    val underside=Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.025f+.012f*pressAmount)),
        startY=face.bottom-7.dp.toPx(),endY=face.bottom)
    val grain=FrostedButtonGrain.brush
    onDrawWithContent {
        clipPath(mask) {
            drawRect(sheen)
            drawRect(grain,alpha=.65f)
            drawRect(underside)
        }
        drawContent()
    }
}
