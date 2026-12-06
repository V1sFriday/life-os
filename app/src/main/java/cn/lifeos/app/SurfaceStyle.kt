package cn.lifeos.app

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class SurfaceStyle(
    val name: String, val shadow: Int, val topLight: Float, val bottomLight: Float,
    val glassTint: Color, val primaryTop: Color, val primaryBottom: Color,
    val secondaryTop: Color, val secondaryBottom: Color,
    val paper: Color, val upperWash: Color, val lowerWash: Color
)

val surfaceStyles = listOf(
    SurfaceStyle("A · 蓝灰雾面",10,.38f,.09f,Color(0xff819ab5).copy(alpha=.18f),
        Color(0xff60758b),Color(0xff425a73),Color(0xfff1f6fb).copy(alpha=.46f),Color(0xffaabdd0).copy(alpha=.26f),
        Color(0xfff4f7fa),Color(0xffdce7f1),Color(0xffe0e8f1)),
    SurfaceStyle("B · 暖沙雾面",10,.38f,.09f,Color(0xffb29b88).copy(alpha=.19f),
        Color(0xff806c5f),Color(0xff695548),Color(0xfffff8f0).copy(alpha=.48f),Color(0xffc8b09d).copy(alpha=.25f),
        Color(0xfffaf6f1),Color(0xffefe2d6),Color(0xfff0e6dc)),
    SurfaceStyle("C · 雾紫灰面",10,.38f,.09f,Color(0xffa093b7).copy(alpha=.18f),
        Color(0xff776a84),Color(0xff5c516b),Color(0xfff8f5fc).copy(alpha=.46f),Color(0xffb4a6c9).copy(alpha=.25f),
        Color(0xfff7f5fa),Color(0xffe9e2f1),Color(0xffe5e7f4))
)

val LocalSurfaceStyle = staticCompositionLocalOf {surfaceStyles[0]}
