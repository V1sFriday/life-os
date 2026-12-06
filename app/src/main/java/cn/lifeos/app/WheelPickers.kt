package cn.lifeos.app

import android.os.Build
import android.view.ViewGroup
import android.widget.NumberPicker
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Native wheels retain fling, touch exploration and accessibility scroll actions. */
@Composable
private fun WheelColumn(
    label: String,
    value: Int,
    range: IntRange,
    modifier: Modifier = Modifier,
    digits: Int = 2,
    onChange: (Int) -> Unit
) {
    val currentChange by rememberUpdatedState(onChange)
    val textPixels = with(LocalDensity.current) { 21.sp.toPx() }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Muted)
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(168.dp),
            factory = { context ->
                NumberPicker(context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    minValue = range.first
                    maxValue = range.last
                    this.value = value
                    wrapSelectorWheel = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    setFormatter { String.format(Locale.ROOT, "%0${digits}d", it) }
                    setOnValueChangedListener { _, _, selected -> currentChange(selected) }
                    contentDescription = label
                }
            },
            update = { picker ->
                picker.minValue = range.first
                picker.maxValue = range.last
                if (picker.value != value) picker.value = value.coerceIn(range)
                if (Build.VERSION.SDK_INT >= 29) {
                    picker.textColor = Ink.toArgb()
                    picker.textSize = textPixels
                    picker.selectionDividerHeight = 1
                }
            }
        )
    }
}

@Composable
private fun WheelDialog(
    title: String,
    selection: String,
    close: () -> Unit,
    confirm: () -> Unit,
    wheels: @Composable RowScope.() -> Unit
) {
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(selection, style = MaterialTheme.typography.bodyMedium, color = Muted)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = wheels)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Action("取消", Modifier.weight(1f), primary = false, onClick = close)
                    Action("确定", Modifier.weight(1f), onClick = confirm)
                }
            }
        }
    }
}

@Composable
fun DateWheelDialog(title: String, value: LocalDate, close: () -> Unit, select: (LocalDate) -> Unit) {
    var dateString by rememberSaveable { mutableStateOf(value.toString()) }
    val date = LocalDate.parse(dateString)
    WheelDialog(title, date.format(DateTimeFormatter.ofPattern("uuuu年MM月dd日")), close, { select(LocalDate.parse(dateString)); close() }) {
        WheelColumn("年", date.year, 0..9999, Modifier.weight(1.2f), digits = 4) { dateString = LocalDate.parse(dateString).withYear(it).toString() }
        WheelColumn("月", date.monthValue, 1..12, Modifier.weight(1f)) { dateString = LocalDate.parse(dateString).withMonth(it).toString() }
        WheelColumn("日", date.dayOfMonth, 1..date.lengthOfMonth(), Modifier.weight(1f)) {
            val current = LocalDate.parse(dateString)
            dateString = current.withDayOfMonth(it.coerceAtMost(current.lengthOfMonth())).toString()
        }
    }
}

@Composable
private fun TimeWheelDialog(title: String, value: LocalTime, close: () -> Unit, select: (LocalTime) -> Unit) {
    var hour by rememberSaveable { mutableIntStateOf(value.hour) }
    var minute by rememberSaveable { mutableIntStateOf(value.minute) }
    val time = LocalTime.of(hour, minute)
    WheelDialog(title, time.format(DateTimeFormatter.ofPattern("HH:mm")), close, { select(LocalTime.of(hour,minute)); close() }) {
        WheelColumn("时", hour, 0..23, Modifier.weight(1f)) { hour = it }
        WheelColumn("分", minute, 0..59, Modifier.weight(1f)) { minute = it }
    }
}

@Composable
private fun SelectionBubble(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val interaction=remember {MutableInteractionSource()}
    val press=buttonPressAmount(interaction)
    Column(
        modifier.pressFeedback(press).glass(18,button=true,pressAmount=press).clickable(interactionSource=interaction,indication=LocalIndication.current,role = Role.Button, onClickLabel = "选择$label", onClick = {
            focus.clearFocus()
            keyboard?.hide()
            onClick()
        }).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text("滚轮选择", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun DateTimeFields(
    label: String,
    date: String,
    time: String,
    changeDate: (String) -> Unit,
    changeTime: (String) -> Unit
) {
    var dateOpen by remember { mutableStateOf(false) }
    var timeOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SelectionBubble("${label}日期", date.replace('-', '.'), Modifier.weight(1.3f)) { dateOpen = true }
        SelectionBubble("${label}时间", time, Modifier.weight(1f)) { timeOpen = true }
    }
    if (dateOpen) DateWheelDialog("选择${label}日期", LocalDate.parse(date), { dateOpen = false }) { changeDate(it.toString()) }
    if (timeOpen) TimeWheelDialog("选择${label}时间", LocalTime.parse(time), { timeOpen = false }) { changeTime(it.format(DateTimeFormatter.ofPattern("HH:mm"))) }
}

@Composable
fun NumberWheelField(label: String, value: Int, range: IntRange, unit: String, change: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SelectionBubble(label, if (unit == "时") String.format(Locale.ROOT, "%02d:00", value) else "$value $unit", Modifier.fillMaxWidth()) { open = true }
    if (open) {
        var selected by rememberSaveable { mutableIntStateOf(value) }
        WheelDialog("选择$label", if (unit == "时") String.format(Locale.ROOT, "%02d:00", selected) else "$selected $unit", { open = false }, { change(selected); open = false }) {
            WheelColumn(unit, selected, range, Modifier.weight(1f), digits = if (range.last > 99) 1 else 2) { selected = it }
        }
    }
}
