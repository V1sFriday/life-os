package cn.lifeos.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter

val Ink = Color(0xff29313b)
val Muted = Color(0xff555f6b)
val Sage = Color(0xff85ae85)
@OptIn(ExperimentalTextApi::class)
val Song = FontFamily(
    Font(R.font.songti, weight = FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.songti, weight = FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.songti, weight = FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600)))
)
@Composable fun LifeTheme(content: @Composable () -> Unit) {
    val surface=LocalSurfaceStyle.current
    fun style(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = Song, color = Ink, fontSize = size.sp, lineHeight = height.sp, fontWeight = weight
    )
    MaterialTheme(
        colorScheme = lightColorScheme(primary=surface.primaryBottom,onPrimary=Color.White,surface=surface.paper,onSurface=Ink,
            secondary=surface.primaryBottom,secondaryContainer=surface.primaryBottom.copy(alpha=.16f),onSecondaryContainer=Ink,
            outline=Color(0xff7d8490),outlineVariant=Color(0xffb9bfc8),error=Color(0xff9e3f35)),
        typography=Typography(
            displayLarge=style(48,58,FontWeight.Medium),headlineLarge=style(30,40,FontWeight.SemiBold),
            headlineMedium=style(26,36,FontWeight.SemiBold),headlineSmall=style(23,32,FontWeight.SemiBold),
            titleLarge=style(22,30,FontWeight.SemiBold),titleMedium=style(18,27,FontWeight.Medium),titleSmall=style(16,24,FontWeight.Medium),
            bodyLarge=style(16,25),bodyMedium=style(14,22),bodySmall=style(12,19),
            labelLarge=style(14,22,FontWeight.Medium),labelMedium=style(12,19,FontWeight.Medium),labelSmall=style(11,17)
        ), content=content
    )
}
@Composable fun Modifier.glass(radius: Int = 24, tint: Color? = null, button: Boolean = false, pressAmount: Float = 0f): Modifier {
    val style=LocalSurfaceStyle.current
    val shape=RoundedCornerShape(radius.dp)
    // Category and quadrant cards supply their own color strength; keep the
    // quieter opacity reserved for neutral panels and transparent buttons.
    val fillTint=when {
        button -> (tint ?: style.glassTint).copy(alpha=.03f)
        tint != null -> tint
        else -> style.glassTint.copy(alpha=.055f)
    }
    val coloredCard=tint != null && !button
    // Restore the original translucent card wash: the category color blooms
    // through its middle, while the ends stay light instead of uniformly dyed.
    val colorWash=remember(coloredCard,fillTint) {
        if(coloredCard) Brush.linearGradient(listOf(Color.White.copy(alpha=.62f),fillTint,Color.White.copy(alpha=.21f))) else null
    }
    return this.shadow(style.shadow.dp,shape,ambientColor=style.primaryBottom.copy(alpha=.12f),spotColor=style.primaryBottom.copy(alpha=.16f))
        .clip(shape)
        .frostedFill(fillTint,milk=if(button) .065f else if(coloredCard) 0f else .13f,sheen=if(button) 0f else .11f,colorWash=colorWash)
        .then(if(coloredCard) Modifier.border(1.dp,Brush.linearGradient(listOf(Color.White.copy(alpha=.95f),Color.White.copy(alpha=.25f))),shape) else Modifier)
        .then(if(button) Modifier.buttonMaterial(radius.dp,pressAmount=pressAmount) else Modifier)
}

@Composable fun Background(motionEnabled: Boolean = true, quiet: Boolean = false) {
    Box(Modifier.fillMaxSize().frostedSource()) {ContourBackdrop(motionEnabled,quiet)}
}
@Composable fun GlassPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
}
/** One bounded response shared by clickable glass controls; follows Compose's system duration scale. */
@Composable fun buttonPressAmount(interaction: MutableInteractionSource): Float {
    val pressed by interaction.collectIsPressedAsState()
    val amount by animateFloatAsState(if(pressed) 1f else 0f,
        animationSpec=tween(if(pressed) 90 else 180,easing=FastOutSlowInEasing),label="glass-press")
    return amount
}
fun Modifier.pressFeedback(amount: Float): Modifier = graphicsLayer {
    val movement=if(android.animation.ValueAnimator.areAnimatorsEnabled()) amount else 0f
    scaleX=1f-.024f*movement
    scaleY=scaleX
    translationY=.5.dp.toPx()*movement
}
@Composable fun Action(text: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, compact: Boolean = false, destructive: Boolean = false, onClick: () -> Unit) {
    val style=LocalSurfaceStyle.current
    val interaction=remember {MutableInteractionSource()}
    val press=buttonPressAmount(interaction)
    Box(modifier.defaultMinSize(minHeight=48.dp)
        .pressFeedback(press)
        .shadow((3f-2f*press).dp,RoundedCornerShape(28.dp),ambientColor=style.primaryBottom.copy(alpha=.07f),spotColor=style.primaryBottom.copy(alpha=.09f))
        .clip(RoundedCornerShape(28.dp))
        .frostedFill(style.primaryBottom.copy(alpha=if(primary) .095f else .012f),milk=if(primary) .055f else .04f,sheen=0f)
        .buttonMaterial(pressAmount=press)
        .clickable(interactionSource=interaction,indication=LocalIndication.current,enabled=enabled,role=Role.Button,onClick=onClick)
        .padding(horizontal=if(compact) 12.dp else 20.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
        Text(text,color=if(!enabled) Muted.copy(alpha=.65f) else if(destructive) MaterialTheme.colorScheme.error else Ink,
            fontWeight=if(primary) FontWeight.SemiBold else FontWeight.Normal,
            style=if(compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall)
    }
}

@Composable fun ChoiceChip(selected: Boolean,onClick: () -> Unit,label: @Composable () -> Unit,leadingIcon: (@Composable () -> Unit)? = null) {
    val interaction=remember {MutableInteractionSource()}
    val press=buttonPressAmount(interaction)
    FilterChip(selected=selected,onClick=onClick,label={
        ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(color=Ink,fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Normal)) {label()}
    },leadingIcon=leadingIcon,interactionSource=interaction,
        modifier=Modifier.pressFeedback(press).then(if(selected) Modifier.buttonMaterial(8.dp,visualHeight=32.dp,pressAmount=press) else Modifier),
        colors=FilterChipDefaults.filterChipColors(containerColor=Color.Transparent,
            selectedContainerColor=LocalSurfaceStyle.current.primaryBottom.copy(alpha=.09f),selectedLabelColor=Ink,
            selectedLeadingIconColor=Ink),
        border=if(selected) null else BorderStroke(1.dp,MaterialTheme.colorScheme.outline))
}
@Composable fun SmallTitle(text: String) {
    Text(text,style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(top=14.dp,bottom=2.dp).semantics { heading() })
}
fun clock(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
fun dateText(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()
fun durationText(ms: Long): String {
    val minutes = ms / 60000
    return if(minutes < 1 && ms > 0) "不足 1 分钟" else if(minutes >= 60) "${minutes/60} 时 ${minutes%60} 分" else "$minutes 分钟"
}
fun timerText(ms: Long): String {
    val seconds = ms.coerceAtLeast(0)/1000
    return if(seconds >= 3600) "%d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60) else "%02d:%02d".format(seconds/60,seconds%60)
}
val quadrants = listOf("重要且紧急","重要不紧急","紧急不重要","不紧急不重要")
