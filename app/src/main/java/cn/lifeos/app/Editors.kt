package cn.lifeos.app

import android.Manifest
import android.content.Intent
import android.app.AlarmManager
import android.app.NotificationManager
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.UUID

@Composable fun Form(title: String, vm: LifeViewModel, close: () -> Unit, dismissible: Boolean = true, footer: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest={ if(!vm.busy) close() }) {
        Surface(shape=MaterialTheme.shapes.extraLarge,color=androidx.compose.ui.graphics.Color.Transparent,modifier=Modifier.fillMaxWidth().heightIn(max=740.dp).glass(28)) {
            Column(Modifier.imePadding().padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(title,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                    if(dismissible) Action("关闭",primary=false,compact=true,enabled=!vm.busy,onClick=close)
                }
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
                vm.error?.let {
                    Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium,
                        modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                }
                vm.message?.let {
                    Surface(color=LocalSurfaceStyle.current.paper,shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth()) {
                        Text(it,color=Ink,style=MaterialTheme.typography.bodyMedium,
                            modifier=Modifier.padding(horizontal=14.dp,vertical=10.dp).semantics { liveRegion=LiveRegionMode.Polite })
                    }
                }
                Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    content()
                }
                footer?.invoke()
            }
        }
    }
}
@Composable fun Field(label: String, value: String, onChange: (String) -> Unit, numeric: Boolean=false) {
    OutlinedTextField(value,onChange,label={ Text(label,style=MaterialTheme.typography.labelLarge) },modifier=Modifier.fillMaxWidth(),singleLine=true,
        textStyle=MaterialTheme.typography.bodyLarge,
        keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Number else KeyboardType.Text))
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun CategoryPicker(vm: LifeViewModel, selected: String, change: (String) -> Unit) {
    Text("活动分类",style=MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        vm.state.categories.filter { !it.archived || it.id==selected }.forEach { cat ->
            ChoiceChip(selected=cat.id==selected,onClick={ change(cat.id) },label={ Text(cat.name) })
        }
    }
}
fun timestamp(date: String, time: String): Long {
    require(Regex("\\d{4}-\\d{2}-\\d{2}").matches(date) && Regex("\\d{2}:\\d{2}").matches(time)) { "日期格式为 2026-12-02，时间格式为 09:30" }
    return LocalDateTime.of(LocalDate.parse(date),LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

@Composable fun EntryEditor(vm: LifeViewModel, original: Entry?, close: () -> Unit) {
    val last=original?.spans?.lastOrNull()?.end ?: (System.currentTimeMillis()/60000*60000)
    val first=original?.spans?.firstOrNull()?.start ?: (last-1800000)
    var title by remember { mutableStateOf(original?.title ?: "") }
    var cat by remember { mutableStateOf(original?.categoryId ?: vm.state.categories.first { !it.archived }.id) }
    var startDate by remember { mutableStateOf(dateText(first)) }
    var endDate by remember { mutableStateOf(dateText(last)) }
    var startTime by remember { mutableStateOf(clock(first)) }
    var endTime by remember { mutableStateOf(clock(last)) }
    var note by remember { mutableStateOf(original?.note ?: "") }
    var delete by remember { mutableStateOf(false) }
    val save = {
        vm.perform("时间记录已保存",close) {
            val bounds=Span(timestamp(startDate,startTime),timestamp(endDate,endTime))
            val unchanged = startDate==dateText(first) && endDate==dateText(last) && startTime==clock(first) && endTime==clock(last)
            val spans=if(unchanged && original!=null) original.spans else if(original?.mode in listOf("free","countdown")) original!!.spans.mapNotNull { TimeMath.clip(it,bounds) } else listOf(bounds)
            vm.repo.saveEntry(Entry(original?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),title,cat,original?.todoId,original?.quadrant,original?.mode ?: "manual",original?.targetMillis ?: 0,spans,note))
        }
    }
    Form(if(original?.id?.isNotBlank()==true) "修改时间记录" else "补记时间",vm,close,
        footer={Action("保存记录",Modifier.fillMaxWidth(),enabled=!vm.busy,onClick=save)}) {
        Field("活动名称",title,{title=it})
        CategoryPicker(vm,cat) {cat=it}
        Text("时间范围",style=MaterialTheme.typography.titleSmall)
        DateTimeFields("开始",startDate,startTime,{startDate=it},{startTime=it})
        DateTimeFields("结束",endDate,endTime,{endDate=it},{endTime=it})
        if(original?.mode!="manual" && original?.id?.isNotBlank()==true) Text("调整时间仅裁剪已有有效区间，暂停仍不计入。",style=MaterialTheme.typography.bodySmall,color=Muted)
        Field("备注（可选）",note,{note=it})
        if(original?.id?.isNotBlank()==true) Action("删除记录",Modifier.fillMaxWidth(),primary=false,compact=true,destructive=true,onClick={delete=true})
    }
    if(delete) AlertDialog(
        onDismissRequest={delete=false},
        title={Text("删除这条记录？")},
        text={Text("删除后，该时段会重新成为可补记的空白。")},
        confirmButton={Action("删除记录",primary=false,compact=true,destructive=true,onClick={vm.perform("记录已删除",close){vm.repo.deleteEntry(original!!.id)}})},
        dismissButton={Action("取消",primary=false,compact=true,onClick={delete=false})}
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun TodoEditor(vm: LifeViewModel, original: Todo?, initialQuadrant: Int, close: () -> Unit) {
    var title by remember { mutableStateOf(original?.title ?: "") }
    var cat by remember { mutableStateOf(original?.categoryId ?: vm.state.categories.first { !it.archived }.id) }
    var q by remember { mutableIntStateOf(original?.quadrant ?: initialQuadrant) }
    var scheduled by remember { mutableStateOf(original?.plannedAt!=null) }
    var date by remember { mutableStateOf(original?.plannedAt?.let {dateText(it)} ?: LocalDate.now().toString()) }
    var time by remember { mutableStateOf(original?.plannedAt?.let {clock(it)} ?: "09:00") }
    var minutes by remember { mutableIntStateOf(original?.plannedMinutes ?: 0) }
    var note by remember { mutableStateOf(original?.note ?: "") }
    var remind by remember { mutableStateOf(original?.remind ?: true) }
    Form(if(original==null) "添加待办" else "编辑待办",vm,close,footer={
        Action("保存待办",Modifier.fillMaxWidth(),enabled=!vm.busy) {
            vm.perform("待办已保存",close) {
                vm.repo.saveTodo(Todo(original?.id ?: UUID.randomUUID().toString(),title,cat,q,if(scheduled) timestamp(date,time) else null,minutes,note,original?.done ?: false,scheduled && remind))
            }
        }
    }) {
        Field("待办名称",title,{title=it})
        Text("优先级",style=MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            quadrants.forEachIndexed { i,label -> ChoiceChip(q==i,{q=i},label={Text(label)}) }
        }
        CategoryPicker(vm,cat) {cat=it}
        NumberWheelField("预计耗时",minutes,0..1440,"分钟"){minutes=it}
        Text("0 分钟表示未设定预计耗时。",style=MaterialTheme.typography.bodySmall,color=Muted)
        Row(verticalAlignment=Alignment.CenterVertically) { Text("安排日期与时间",Modifier.weight(1f)); Switch(scheduled,{scheduled=it}) }
        if(scheduled) {
            DateTimeFields("计划",date,time,{date=it},{time=it})
            Row(verticalAlignment=Alignment.CenterVertically) { Text("到时提醒",Modifier.weight(1f)); Switch(remind,{remind=it}) }
        }
        Field("备注（可选）",note,{note=it})
    }
}

@Composable fun TodoDetail(vm: LifeViewModel, todo: Todo, close: () -> Unit, edit: () -> Unit) {
    var delete by remember { mutableStateOf(false) }
    Form(todo.title,vm,close) {
        Text(quadrants[todo.quadrant],style=MaterialTheme.typography.labelLarge,color=Muted)
        Text(todo.plannedAt?.let { "${dateText(it)} ${clock(it)}" } ?: "尚未安排时间",style=MaterialTheme.typography.bodyMedium)
        if(todo.note.isNotBlank()) Text(todo.note,style=MaterialTheme.typography.bodyMedium,color=Muted)
        Action(if(todo.done) "撤销完成" else "标记完成",Modifier.fillMaxWidth(),enabled=!vm.busy) {vm.perform("待办已更新",close){vm.repo.saveTodo(todo.copy(done=!todo.done))}}
        Action("编辑安排",Modifier.fillMaxWidth(),primary=false,compact=true,onClick=edit)
        Action("删除待办",Modifier.fillMaxWidth(),primary=false,compact=true,destructive=true,onClick={delete=true})
    }
    if(delete) AlertDialog(
        onDismissRequest={delete=false},
        title={Text("删除待办？")},
        text={Text("已有的实际用时仍保存在时间记录中。")},
        confirmButton={Action("删除待办",primary=false,compact=true,destructive=true,onClick={vm.perform("待办已删除",close){vm.repo.deleteTodo(todo.id)}})},
        dismissButton={Action("取消",primary=false,compact=true,onClick={delete=false})}
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun StartEditor(vm: LifeViewModel, close: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(vm.state.categories.first { !it.archived }.id) }
    var countdown by remember { mutableStateOf(false) }
    var minutes by remember { mutableIntStateOf(25) }
    Form("开始专注",vm,close,footer={
        Action("开始",Modifier.fillMaxWidth(),enabled=!vm.busy) {
            vm.perform(onSuccess=close) {
                val length=if(countdown) minutes else 0
                vm.repo.start(title,cat,null,length)
            }
        }
    }) {
        Field("活动名称",title,{title=it})
        CategoryPicker(vm,cat){cat=it}
        Row(verticalAlignment=Alignment.CenterVertically) { Text(if(countdown) "定时模式" else "自由计时",Modifier.weight(1f)); Switch(countdown,{countdown=it}) }
        if(countdown) {
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf(25,45,60,90).forEach { value -> ChoiceChip(minutes==value,{minutes=value},label={Text("$value 分")}) }
            }
            NumberWheelField("目标时长",minutes,1..1440,"分钟"){minutes=it}
        }
        Text(if(countdown) "到达目标后保存并提醒，提前结束保留实际投入。" else "暂停不计入投入，结束后自动保存。",style=MaterialTheme.typography.bodySmall,color=Muted)
    }
}

@Composable fun RecoveryDialog(vm: LifeViewModel, timer: ActiveTimer) {
    var discard by remember {mutableStateOf(false)}
    var endDate by remember {mutableStateOf(dateText(timer.checkpoint))}
    var endTime by remember {mutableStateOf(clock(timer.checkpoint))}
    Form("确认上一次计时",vm,{},dismissible=false) {
        Text(timer.title,style=MaterialTheme.typography.titleLarge)
        Text("最后确认 ${dateText(timer.checkpoint)} ${clock(timer.checkpoint)}。离开期间的用时等待你确认。",style=MaterialTheme.typography.bodyMedium,color=Muted)
        Action("恢复 · 离开期间不计时",Modifier.fillMaxWidth(),enabled=!vm.busy) {vm.perform("已恢复计时"){vm.repo.resume(recovery=true)}}
        Action("保存到最后确认时间",Modifier.fillMaxWidth(),primary=false,enabled=!vm.busy) {vm.perform("计时已保存"){vm.repo.finish(timer.checkpoint)}}
        if(timer.runningWall!=null) {
            DateTimeFields("结束",endDate,endTime,{endDate=it},{endTime=it})
            Action("按指定时间结束",Modifier.fillMaxWidth(),primary=false,onClick={vm.perform("计时已保存"){vm.repo.finish(timestamp(endDate,endTime))}})
        }
        Action("放弃本次记录",Modifier.fillMaxWidth(),primary=false,compact=true,destructive=true,onClick={discard=true})
    }
    if(discard) AlertDialog(
        onDismissRequest={discard=false},title={Text("放弃未结束的计时？")},
        confirmButton={Action("放弃记录",primary=false,compact=true,destructive=true,onClick={vm.perform{vm.repo.discard()}})},
        dismissButton={Action("取消",primary=false,compact=true,onClick={discard=false})}
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun CategoriesDialog(vm: LifeViewModel, close: () -> Unit) {
    var selected by remember {mutableStateOf<Category?>(null)}
    var name by remember {mutableStateOf("")}
    var color by remember {mutableLongStateOf(0xff8bad86)}
    Form("活动分类",vm,close) {
        vm.state.categories.forEach { cat ->
            Action(cat.name+if(cat.archived) " · 已归档" else "",Modifier.fillMaxWidth(),primary=cat.id==selected?.id,compact=true,onClick={selected=cat;name=cat.name;color=cat.color})
        }
        Field(if(selected==null) "新分类名称" else "修改分类名称",name,{name=it})
        Text("分类颜色 · ${categoryPalette.size} 种",style=MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            categoryPalette.forEach { swatch ->
                ChoiceChip(color==swatch.color,{color=swatch.color},label={Text(swatch.name)},leadingIcon={
                    Canvas(Modifier.size(12.dp)) { drawCircle(androidx.compose.ui.graphics.Color(swatch.color)) }
                })
            }
        }
        Action("保存分类",Modifier.fillMaxWidth(),enabled=!vm.busy) {
            vm.perform("分类已保存",{ selected=null;name="" }) {vm.repo.saveCategory(Category(selected?.id ?: UUID.randomUUID().toString(),name,color,selected?.archived ?: false))}
        }
        selected?.let { cat ->
            Action(if(cat.archived) "恢复使用" else "归档分类",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={vm.perform("分类已更新",{selected=null;name=""}){vm.repo.saveCategory(cat.copy(archived=!cat.archived))}})
            Action("改为新建",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={selected=null;name=""})
        }
    }
}

@Composable fun SettingsDialog(vm: LifeViewModel, previewStartup: (() -> Unit)? = null, close: () -> Unit) {
    val context=LocalContext.current
    var start by remember {mutableIntStateOf(vm.state.prefs.startHour)}
    var end by remember {mutableIntStateOf(vm.state.prefs.endHour)}
    var enabled by remember {mutableStateOf(vm.state.prefs.reminders)}
    var categories by remember {mutableStateOf(false)}
    var pending by remember {mutableStateOf<BackupData?>(null)}
    var updateOpen by remember {mutableStateOf(false)}
    var privacyOpen by remember {mutableStateOf(false)}
    var licensesOpen by remember {mutableStateOf(false)}
    val exporter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){it?.let {vm.export(it)}}
    val importer=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){it?.let {vm.readBackup(it){data -> pending=data}}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> vm.message=if(granted) "通知已开启" else "可在系统设置中开启通知" }
    Form("设置与数据",vm,close) {
        if(BuildConfig.IS_PREVIEW) {
            Text("预览方案",style=MaterialTheme.typography.titleLarge)
            surfaceStyles.forEachIndexed { index,style ->
                Action(style.name,Modifier.fillMaxWidth(),primary=vm.previewStyle==index,compact=true) {vm.choosePreviewStyle(index)}
            }
            Text("切换后关闭设置查看。此选择仅用于本地预览。",style=MaterialTheme.typography.bodySmall,color=Muted)
            previewStartup?.let {Action("查看启动页",Modifier.fillMaxWidth(),primary=false,compact=true,onClick=it)}
            HorizontalDivider()
        }
        Text("外观",style=MaterialTheme.typography.titleLarge)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("流动等高线",Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
            Switch(vm.motionEnabled,vm::setMotion)
        }
        Text("底部轻缓流动；专注计时中保持静止。跟随系统动画设置，离开应用后停止。",style=MaterialTheme.typography.bodySmall,color=Muted)
        HorizontalDivider()
        Text("回顾提醒",style=MaterialTheme.typography.titleLarge)
        Row(verticalAlignment=Alignment.CenterVertically){Text("启用提醒",Modifier.weight(1f));Switch(enabled,{enabled=it})}
        NumberWheelField("白天开始",start,0..21,"时"){start=it}
        NumberWheelField("白天结束",end,2..24,"时"){end=it}
        Text("每两小时提醒。第一次在开始后两小时，结束时发送最后一次。",style=MaterialTheme.typography.bodySmall,color=Muted)
        Action("保存提醒设置",Modifier.fillMaxWidth(),enabled=!vm.busy){vm.perform("提醒设置已保存"){vm.repo.settings(Preferences(startHour=start,endHour=end,reminders=enabled))}}
        Text("通知${if(context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) "已开启" else "未开启"} · ${if(Alarms.exact(context)) "准时提醒已允许" else "系统可能延迟提醒"}",style=MaterialTheme.typography.bodySmall,color=Muted)
        Action("开启通知",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={
            if(Build.VERSION.SDK_INT>=33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))
        })
        if(Build.VERSION.SDK_INT>=31 && !Alarms.exact(context)) Action("允许准时提醒",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,"package:${context.packageName}".toUri()))})
        Action("管理活动分类与颜色",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={vm.error=null;categories=true})
        HorizontalDivider()
        Text("应用更新",style=MaterialTheme.typography.titleLarge)
        Text("当前版本 ${BuildConfig.VERSION_NAME}",style=MaterialTheme.typography.bodyMedium,color=Muted)
        if(BuildConfig.IS_PREVIEW) Text("本地预览版，仅用于确认改动，不接收正式在线更新。",style=MaterialTheme.typography.bodyMedium,color=Muted)
        else {
        Action(if(vm.updates.hasUpdate) "查看新版本" else "检查应用更新",Modifier.fillMaxWidth(),primary=false) {
            updateOpen=true
            if(vm.updates.url.isNotBlank() && !vm.updates.working && !vm.updates.hasUpdate) vm.updates.check()
        }
        }
        HorizontalDivider()
        Text("完整备份",style=MaterialTheme.typography.titleLarge)
        Text("备份包含分类、待办、时间记录和提醒设置。导出前请先结束计时。卸载会清除本地数据，请把备份保存在文档目录。",style=MaterialTheme.typography.bodySmall,color=Muted)
        Action("导出 JSON 备份",Modifier.fillMaxWidth(),primary=false,enabled=!vm.busy && vm.state.timer==null){exporter.launch("LIFE-OS-${LocalDate.now()}.json")}
        Action("从备份恢复",Modifier.fillMaxWidth(),primary=false,enabled=!vm.busy && vm.state.timer==null){importer.launch(arrayOf("application/json","text/plain","application/octet-stream"))}
        Action("隐私与数据说明",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={privacyOpen=true})
        Action("开源与字体许可",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={licensesOpen=true})
        Text("LIFE OS ${BuildConfig.VERSION_NAME} · 生活数据保存在本机",style=MaterialTheme.typography.bodySmall,color=Muted)
    }
    if(categories) CategoriesDialog(vm){categories=false}
    if(updateOpen) UpdateDialog(vm){updateOpen=false}
    if(privacyOpen) PrivacyDialog(vm){privacyOpen=false}
    if(licensesOpen) LicensesDialog(vm){licensesOpen=false}
    pending?.let { backup ->
        AlertDialog(onDismissRequest={pending=null},title={Text("恢复这份备份？")},text={Text("包含 ${backup.entries.size} 条时间记录、${backup.todos.size} 项待办和 ${backup.categories.size} 个分类。确认后将替换手机上现有数据。")},
            confirmButton={Action("确认替换并恢复",compact=true,onClick={vm.perform("备份已恢复",{pending=null}){vm.repo.restore(backup)}})},
            dismissButton={Action("取消",primary=false,compact=true,onClick={pending=null})})
    }
}
