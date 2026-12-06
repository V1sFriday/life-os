package cn.lifeos.app

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.graphics.RuntimeShader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.*

internal const val CONTOUR_MOTION_SPEED = 1.6f

/** Original contour artwork. Animation state is read only during drawing. */
@Composable
fun ContourBackdrop(motionEnabled: Boolean, quiet: Boolean = false) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val phase = remember { mutableFloatStateOf(0f) }
    var systemMotion by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemMotion = ValueAnimator.areAnimatorsEnabled()
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(owner, motionEnabled, systemMotion, quiet) {
        if (motionEnabled && systemMotion && !quiet) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var last = 0L
                val interval=if(Build.VERSION.SDK_INT>=33) 41_666_667L else 83_333_334L
                while (true) withFrameNanos { frame ->
                    if (last == 0L) last = frame
                    if (frame - last >= interval) {
                        phase.floatValue += ((frame - last) / 1_000_000_000f).coerceAtMost(.1f) * CONTOUR_MOTION_SPEED
                        last = frame
                    }
                }
            }
        }
    }
    if (Build.VERSION.SDK_INT >= 33) ShaderContours(phase) else CanvasContours(phase)
}

private fun DrawScope.paper(style: SurfaceStyle) {
    drawRect(style.paper)
    drawRect(Brush.radialGradient(
        listOf(style.upperWash.copy(alpha=.42f), Color.Transparent),
        Offset(size.width*.91f,size.height*.34f), size.width*1.12f
    ))
    drawRect(Brush.radialGradient(
        listOf(style.lowerWash.copy(alpha=.52f), Color.Transparent),
        Offset(size.width*.52f,size.height*1.06f), size.width*1.52f
    ))
}

@RequiresApi(33)
@Composable
private fun ShaderContours(phase: State<Float>) {
    val style=LocalSurfaceStyle.current
    // A driver unable to compile this effect still gets the Canvas artwork.
    val shader = remember { runCatching { RuntimeShader(CONTOUR_SHADER) }.getOrNull() }
    if (shader == null) { CanvasContours(phase); return }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(Modifier.fillMaxSize()) {
        paper(style)
        shader.setFloatUniform("resolution",size.width,size.height)
        shader.setFloatUniform("time",phase.value)
        drawRect(brush,topLeft=Offset(0f,size.height*.48f),size=Size(size.width,size.height*.52f))
    }
}

internal const val CONTOUR_SHADER = """
uniform float2 resolution;
uniform float time;
float hash(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}
float noise(float2 p) {
    float2 i = floor(p), f = fract(p);
    float2 u = f*f*(3.0-2.0*f);
    return mix(mix(hash(i), hash(i+float2(1,0)),u.x),
               mix(hash(i+float2(0,1)),hash(i+float2(1,1)),u.x),u.y);
}
float terrain(float2 p) {
    float2 drift = float2(time*.009, -time*.006);
    p += drift;
    float2 warp = float2(noise(p*.72+float2(2.1,time*.004)),
                        noise(p*.72+float2(7.4,-time*.003)));
    p += (warp-.5)*.85;
    return noise(p)*.70 + noise(p*1.93+float2(3.7,8.2))*.23
         + noise(p*3.71+float2(9.2,1.8))*.07;
}
half4 main(float2 coord) {
    float2 p = coord/resolution.x*3.2;
    p.y *= .86;
    float h = terrain(p);
    float d = abs(fract(h*13.0)-.5);
    float line = 1.0-smoothstep(.008,.030,d);
    float halo = 1.0-smoothstep(.020,.105,d);
    float fade = smoothstep(.48,.82,coord.y/resolution.y);
    float side = .72+.28*smoothstep(.0,1.0,coord.x/resolution.x);
    float alpha = (line*.145+halo*.028)*fade*side;
    float3 color = mix(float3(.46,.57,.48),float3(.38,.52,.49),coord.x/resolution.x);
    return half4(half3(color*alpha),half(alpha));
}
"""

/** Marching-squares fallback, sharing the same height-field idea on Android 8–12. */
@Composable
private fun CanvasContours(phase: State<Float>) {
    val style=LocalSurfaceStyle.current
    val path = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        paper(style)
        val t = phase.value
        val cols = 38
        val rows = (size.height*.52f/size.width*cols).roundToInt().coerceIn(16,60)
        val top = size.height*.48f
        val dx = size.width/cols
        val dy = size.height*.52f/rows
        val values = Array(rows+1) { y -> FloatArray(cols+1) { x ->
            contourHeight(x*dx/size.width*3.2f,(top+y*dy)/size.width*3.2f*.86f,t)
        } }
        val corners=FloatArray(4)
        val points=FloatArray(8)
        for (y in 0 until rows) {
            path.reset()
            for (x in 0 until cols) {
                corners[0]=values[y][x];corners[1]=values[y][x+1]
                corners[2]=values[y+1][x+1];corners[3]=values[y+1][x]
                val left=x*dx;val up=top+y*dy
                for(level in 3..11) {
                    val height=(level+.5f)/13f
                    var count=0
                    for(edge in 0..3) {
                        val a=corners[edge];val b=corners[(edge+1)%4]
                        if((a<height)!=(b<height)) {
                            val f=(height-a)/(b-a)
                            points[count*2]=when(edge) {0->left+dx*f;1->left+dx;2->left+dx*(1-f);else->left}
                            points[count*2+1]=when(edge) {0->up;1->up+dy*f;2->up+dy;else->up+dy*(1-f)}
                            count++
                        }
                    }
                    val rotated=count==4 && corners.sum()*.25f>=height
                    for(i in 0 until count-1 step 2) {
                        val first=if(rotated) (i+3)%4 else i
                        val second=if(rotated) i else i+1
                        path.moveTo(points[first*2],points[first*2+1])
                        path.lineTo(points[second*2],points[second*2+1])
                    }
                }
            }
            val fade=((y.toFloat()/rows)/.65f).coerceIn(0f,1f).let { it*it*(3-2*it) }
            drawPath(path,Color(0xff789582).copy(alpha=.16f*fade),style=androidx.compose.ui.graphics.drawscope.Stroke(.75f* density))
        }
    }
}

private fun contourHeight(x: Float,y: Float,time: Float): Float {
    fun noise(px: Float,py: Float): Float {
        fun hash(a: Float,b: Float): Float { val v=sin(a*127.1f+b*311.7f)*43758.5453f; return v-floor(v) }
        val ix=floor(px); val iy=floor(py); val fx=px-ix; val fy=py-iy
        val u=fx*fx*(3-2*fx); val v=fy*fy*(3-2*fy)
        fun mix(a: Float,b: Float,f: Float)=a+(b-a)*f
        return mix(mix(hash(ix,iy),hash(ix+1,iy),u),mix(hash(ix,iy+1),hash(ix+1,iy+1),u),v)
    }
    var px=x+time*.009f; var py=y-time*.006f
    val wx=noise(px*.72f+2.1f,py*.72f+time*.004f)
    val wy=noise(px*.72f+7.4f,py*.72f-time*.003f)
    px+=(wx-.5f)*.85f; py+=(wy-.5f)*.85f
    return noise(px,py)*.70f+noise(px*1.93f+3.7f,py*1.93f+8.2f)*.23f+noise(px*3.71f+9.2f,py*3.71f+1.8f)*.07f
}
