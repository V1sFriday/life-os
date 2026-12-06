package cn.lifeos.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable fun LifeScreen(vm: LifeViewModel, requestedPage: Int, requestedTodo: String?, startupAllowed: Boolean, consumed: () -> Unit) {
    val scene=rememberFrostedScene()
    CompositionLocalProvider(LocalSurfaceStyle provides surfaceStyles[if(BuildConfig.IS_PREVIEW) vm.previewStyle else 0],LocalFrostedScene provides scene) {
        LifeTheme {LifeContent(vm,requestedPage,requestedTodo,startupAllowed,consumed)}
    }
}

@Composable private fun LifeContent(vm: LifeViewModel, requestedPage: Int, requestedTodo: String?, startupAllowed: Boolean, consumed: () -> Unit) {
    val surface=LocalSurfaceStyle.current
    var page by rememberSaveable { mutableIntStateOf(requestedPage.coerceAtLeast(0)) }
    var settings by remember { mutableStateOf(false) }
    var entryEditor by remember { mutableStateOf<Entry?>(null) }
    var entryOpen by remember { mutableStateOf(false) }
    var taskEditor by remember { mutableStateOf<Todo?>(null) }
    var taskOpen by remember { mutableStateOf(false) }
    var selectedTodo by remember { mutableStateOf<Todo?>(null) }
    var startOpen by remember { mutableStateOf(false) }
    var startupPreview by remember { mutableStateOf(false) }
    var startupFinished by rememberSaveable { mutableStateOf(!startupAllowed) }
    val lifecycleOwner=LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_STOP) { startupPreview=false; startupFinished=true }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var defaultQuadrant by remember { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(requestedPage) { if(requestedPage>=0) page=requestedPage }
    LaunchedEffect(requestedTodo,vm.state.todos) {
        if(requestedTodo != null) vm.state.todos.find { it.id == requestedTodo }?.let { selectedTodo=it; consumed() }
    }
    LaunchedEffect(vm.message,vm.error) {
        val msg=vm.error ?: vm.message
        if(msg != null) { snack.showSnackbar(msg); vm.message=null }
    }
    fun editEntry(value: Entry?) { vm.error=null; entryEditor=value; entryOpen=true }
    fun editTask(value: Todo?, q: Int=0) { vm.error=null; taskEditor=value; defaultQuadrant=q; taskOpen=true }
    fun start() { vm.error=null; startOpen=true }
    BackHandler(enabled=startupPreview) { startupPreview=false }
    LaunchedEffect(startupAllowed,vm.state.loaded,vm.state.timer!=null) {
        if(!startupAllowed || vm.state.timer!=null) startupFinished=true
        else if(vm.state.loaded && !startupFinished) {
            delay(STARTUP_HOLD_MILLIS)
            startupFinished=true
        }
    }
    LaunchedEffect(startupPreview) {
        if(startupPreview) { delay(STARTUP_HOLD_MILLIS); startupPreview=false }
    }
    if(!vm.state.loaded) {
        // A timer may be on disk: wait for that fact before presenting branding.
        Box(Modifier.fillMaxSize().background(surface.paper))
        return
    }
    if(startupPreview || (startupAllowed && !startupFinished && vm.state.timer==null)) {
        LaunchScreen()
        return
    }
    Box(Modifier.fillMaxSize()) {
        Background(vm.motionEnabled,quiet=(page==2 && vm.state.timer?.runningWall!=null) || settings || entryOpen || taskOpen || startOpen || selectedTodo!=null)
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(if(BuildConfig.IS_PREVIEW) "LIFE OS · 预览 ${('A'.code+vm.previewStyle).toChar()}" else "LIFE OS",style=MaterialTheme.typography.labelLarge,color=Muted,modifier=Modifier.weight(1f))
                Action(if(vm.updates.hasUpdate) "设置 · 有更新" else "设置",primary=false,compact=true,onClick={ vm.error=null; settings=true })
            }
            if (!vm.state.loaded) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) { CircularProgressIndicator() }
            else key(page) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=22.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                val title=listOf("今天的时间","四象限待办","专注","每日时间单")[page]
                Text(title,style=MaterialTheme.typography.headlineLarge,modifier=Modifier.semantics { heading() })
                if(page!=3) Text(Instant.ofEpochMilli(vm.now).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy.MM.dd   EEEE   HH:mm",java.util.Locale.CHINA)),style=MaterialTheme.typography.bodySmall,color=Muted)
                when(page) {
                    0 -> Today(vm,{ editEntry(it) },{ page=2 },{ start() },{ selectedTodo=it })
                    1 -> Quadrants(vm,{ t,q -> editTask(t,q) },{ selectedTodo=it })
                    2 -> Focus(vm,{ start() })
                    3 -> Statistics(vm,{ editEntry(it) })
                }
                Spacer(Modifier.height(12.dp))
            } }
            Row(Modifier.padding(horizontal=16.dp,vertical=8.dp).fillMaxWidth().glass(32).padding(5.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                listOf("今天","四象限","专注","统计").forEachIndexed { i,text ->
                    val interaction=remember {MutableInteractionSource()}
                    val press=buttonPressAmount(interaction)
                    Box(Modifier.weight(1f).pressFeedback(press).clip(RoundedCornerShape(27.dp)).then(if(page==i) Modifier.frostedFill(surface.primaryBottom.copy(alpha=.105f),milk=.055f,sheen=0f).buttonMaterial(27.dp,pressAmount=press) else Modifier)
                        .clickable(interactionSource=interaction,indication=LocalIndication.current,role=Role.Tab) { page=i }.padding(vertical=14.dp),contentAlignment=Alignment.Center) {
                        Text(text,fontSize=15.sp,color=if(page==i) Ink else Muted,fontWeight=if(page==i) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        SnackbarHost(snack,Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom=84.dp)) { data ->
            Snackbar(snackbarData=data,shape=RoundedCornerShape(18.dp),containerColor=surface.paper,
                contentColor=Ink,actionColor=surface.primaryBottom,dismissActionContentColor=Ink)
        }
    }
    if(settings) SettingsDialog(vm,previewStartup={settings=false;startupPreview=true}) { settings=false }
    if(entryOpen) EntryEditor(vm,entryEditor) { entryOpen=false }
    if(taskOpen) TodoEditor(vm,taskEditor,defaultQuadrant) { taskOpen=false }
    if(startOpen) StartEditor(vm) { startOpen=false; page=2 }
    selectedTodo?.let { original ->
        val todo=vm.state.todos.find { it.id==original.id }
        if(todo != null) TodoDetail(vm,todo,{ selectedTodo=null },{ selectedTodo=null; editTask(todo) })
    }
    vm.state.timer?.takeIf { vm.repo.needsRecovery(it) }?.let { RecoveryDialog(vm,it) }
}

fun reviewWindow(date: LocalDate, prefs: Preferences, now: Long): Span {
    val base=date.atStartOfDay(ZoneId.systemDefault())
    val start=base.plusHours(prefs.startHour.toLong()).toInstant().toEpochMilli()
    val end=minOf(now,base.plusHours(prefs.endHour.toLong()).toInstant().toEpochMilli())
    return Span(start,maxOf(start,end))
}

@Composable fun Today(vm: LifeViewModel, edit: (Entry?) -> Unit, focus: () -> Unit, start: () -> Unit, task: (Todo) -> Unit) {
    val state=vm.state
    val day=TimeMath.day(LocalDate.now())
    val window=reviewWindow(LocalDate.now(),state.prefs,vm.now)
    val activeSpans=state.timer?.let { vm.repo.liveSpans(it) }.orEmpty()
    val gaps=TimeMath.gaps(window,state.entries.flatMap { it.spans }+activeSpans).filter { it.duration>=60000 }
    state.timer?.let { timer ->
        GlassPanel {
            Text(if(vm.repo.needsRecovery(timer)) "上一次计时待确认" else if(timer.runningWall==null) "计时已暂停" else "正在专注",style=MaterialTheme.typography.labelLarge,color=Muted)
            Text(timer.title,style=MaterialTheme.typography.titleLarge)
            Action("返回专注",Modifier.fillMaxWidth(),onClick=focus)
        }
    }
    GlassPanel {
        Text("两小时回顾",style=MaterialTheme.typography.titleMedium)
        Row(verticalAlignment=Alignment.Bottom) {
            Text((gaps.sumOf { it.duration }/60000).toString(),style=MaterialTheme.typography.displayLarge)
            Text(" 分钟待补记",style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(bottom=10.dp))
        }
        Text("${state.prefs.startHour}:00–${state.prefs.endHour}:00 · 已保存的专注自动汇入",style=MaterialTheme.typography.bodySmall,color=Muted)
        Action(if(gaps.isEmpty()) "手动记录一段时间" else "补记空白时段",Modifier.fillMaxWidth()) {
            if(gaps.isEmpty()) edit(null) else edit(Entry("", "",state.categories.first { !it.archived }.id,mode="manual",spans=listOf(gaps.first())))
        }
    }
    val next=state.todos.filter { !it.done && it.plannedAt != null && it.plannedAt in day.start until day.end }.minByOrNull { it.plannedAt!! }
    next?.let {
        GlassPanel(Modifier.clickable { task(it) }) {
            Text("今日安排 · ${clock(it.plannedAt!!)}",style=MaterialTheme.typography.bodySmall,color=Muted)
            Text(it.title,style=MaterialTheme.typography.titleLarge)
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("时间地图",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
        Action("补录",primary=false,compact=true,onClick={ edit(null) })
    }
    val records=dayEntries(state.entries,day).sortedBy { it.spans.first().start }
    if(records.isEmpty() && gaps.isEmpty()) Text("从一段专注开始，或记录刚刚做过的事。",style=MaterialTheme.typography.bodyMedium,color=Muted)
    val timeline = records.flatMap { entry -> entry.spans.mapNotNull { span -> TimeMath.clip(span,day)?.let { it to entry } } } + gaps.map { it to null }
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        timeline.sortedBy { it.first.start }.forEach { (span,entry) ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Column(Modifier.width(50.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(clock(span.start),style=MaterialTheme.typography.bodySmall,color=Muted)
                    Canvas(Modifier.width(1.dp).height(if(entry==null) 44.dp else 88.dp).padding(top=8.dp)) { drawLine(Sage.copy(alpha=.65f),Offset.Zero,Offset(0f,size.height),1.dp.toPx()) }
                }
                if(entry!=null) {
                    EntryRow(entry.copy(spans=listOf(span)),state.categories,day) { edit(entry) }
                } else {
                    Row(Modifier.weight(1f).glass(18).clickable { edit(Entry("","",state.categories.first { !it.archived }.id,mode="manual",spans=listOf(span))) }.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text("待补记",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                        Text(durationText(span.duration),style=MaterialTheme.typography.bodySmall,color=Muted)
                    }
                }
            }
        }
    }
    if(state.timer==null) Action("开始一段专注",Modifier.fillMaxWidth(),primary=false,onClick=start)
}

@Composable fun EntryRow(entry: Entry, categories: List<Category>, window: Span, click: () -> Unit) {
    val category=categories.find { it.id==entry.categoryId }
    Row(Modifier.fillMaxWidth().glass(18,Color(category?.color ?: 0xffdae5d4).copy(alpha=.32f)).clickable(onClick=click).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(entry.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text("${category?.name ?: "分类"} · ${if(entry.mode=="manual") "补记" else "专注"}",style=MaterialTheme.typography.bodySmall,color=Muted)
            Text("${clock(entry.spans.first().start)}–${clock(entry.spans.last().end)}",style=MaterialTheme.typography.bodySmall,color=Muted)
        }
        Text(durationText(amount(entry,window)),style=MaterialTheme.typography.labelLarge)
    }
}

@Composable fun Quadrants(vm: LifeViewModel, edit: (Todo?,Int) -> Unit, detail: (Todo) -> Unit) {
    var showDone by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text("显示已完成",style=MaterialTheme.typography.bodyMedium,modifier=Modifier.weight(1f),color=Muted)
        Switch(showDone,{ showDone=it })
    }
    val colors=listOf(Color(0xffe6c9b8),Color(0xffd0e4c6),Color(0xffe6dcb4),Color(0xffd9dce3))
    (0..1).forEach { row ->
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp),modifier=Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            (0..1).forEach { col ->
                val q=row*2+col
                val items=vm.state.todos.filter { it.quadrant==q && (showDone || !it.done) }
                Column(Modifier.weight(1f).fillMaxHeight().glass(22,colors[q].copy(alpha=.4f)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(quadrants[q],style=MaterialTheme.typography.titleSmall)
                    if(items.isEmpty()) Text("暂无安排",style=MaterialTheme.typography.bodyMedium,color=Muted,modifier=Modifier.padding(vertical=16.dp))
                    items.forEach { todo ->
                        Column(Modifier.fillMaxWidth().clickable { detail(todo) }.padding(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            Text(if(todo.done) "已完成 · ${todo.title}" else todo.title,style=MaterialTheme.typography.titleMedium)
                            Text(todo.plannedAt?.let { "${dateText(it).takeLast(5)} ${clock(it)}" } ?: "时间待定",style=MaterialTheme.typography.bodySmall,color=Muted)
                            if(todo.plannedMinutes>0) Text("预计 ${todo.plannedMinutes} 分钟",style=MaterialTheme.typography.bodySmall,color=Muted)
                        }
                        HorizontalDivider(color=Color.White.copy(alpha=.65f))
                    }
                    Action("添加待办",Modifier.fillMaxWidth(),primary=false,compact=true,onClick={ edit(null,q) })
                }
            }
        }
    }
}

@Composable fun Focus(vm: LifeViewModel, start: () -> Unit) {
    val timer=vm.state.timer
    if(timer==null) {
        Spacer(Modifier.height(20.dp))
        GlassPanel {
            Text("为眼前的事，留一段时间。",style=MaterialTheme.typography.titleLarge)
            Text("自由计时，或选择一个目标时长。结束后自动汇入当天记录。",style=MaterialTheme.typography.bodyMedium,color=Muted)
            Action("开始专注",Modifier.fillMaxWidth(),onClick=start)
        }
        SmallTitle("最近投入")
        focusEntries(vm.state.categories,vm.state.entries).take(5).forEach { entry ->
            Text("${entry.title} · ${durationText(entry.duration)}",modifier=Modifier.padding(vertical=6.dp))
        }
        return
    }
    val elapsed=remember(vm.now,timer) { vm.repo.liveSpans(timer).sumOf { it.duration } }
    val recovery=vm.repo.needsRecovery(timer)
    Text(timer.title,style=MaterialTheme.typography.headlineMedium)
    Text(vm.state.categories.find { it.id==timer.categoryId }?.name ?: "",style=MaterialTheme.typography.bodySmall,color=Muted)
    Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(12.dp),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width=2.dp.toPx()
            drawCircle(Color.White.copy(alpha=.55f),style=androidx.compose.ui.graphics.drawscope.Stroke(width))
            if(timer.targetMillis>0) drawArc(Sage,-90f,360f*elapsed.toFloat()/timer.targetMillis,false,style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(),cap=StrokeCap.Round))
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text(if(timer.targetMillis>0) "剩余时间" else "自由计时",style=MaterialTheme.typography.labelLarge,color=Muted)
            Text(timerText(if(timer.targetMillis>0) timer.targetMillis-elapsed else elapsed),fontSize=if(elapsed>=3600000) 43.sp else 58.sp,fontWeight=FontWeight.Medium)
            Text(if(recovery) "待确认" else if(timer.runningWall==null) "已暂停" else "进行中",style=MaterialTheme.typography.bodyMedium,color=Muted)
        }
    }
    GlassPanel {
        Text("本次投入",style=MaterialTheme.typography.titleSmall)
        Text("有效时长 ${durationText(elapsed)}",style=MaterialTheme.typography.bodyMedium,color=Muted)
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Action(if(timer.runningWall==null) "继续" else "暂停",Modifier.weight(1f),primary=false,enabled=!vm.busy && !recovery) {
                vm.perform { if(timer.runningWall==null) vm.repo.resume() else vm.repo.pause() }
            }
            Action("结束并保存",Modifier.weight(1.6f),enabled=!vm.busy && !recovery) {
                vm.perform("专注已保存") { vm.repo.finish() }
            }
        }
    }
}

@Composable fun Statistics(vm: LifeViewModel, edit: (Entry?) -> Unit) {
    var dateString by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var week by rememberSaveable { mutableStateOf(false) }
    var datePicker by remember { mutableStateOf(false) }
    val date=LocalDate.parse(dateString)
    val start=if(week) date.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) else date
    val window=Span(TimeMath.day(start).start,TimeMath.day(if(week) start.plusDays(6) else date).end)
    val entries=dayEntries(vm.state.entries,window)
    val total=entries.sumOf { amount(it,window) }
    val focusTotal=focusDuration(vm.state.categories,entries,window)
    val shares=remember(vm.state.categories,entries,window) { categoryShares(vm.state.categories,entries,window) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(date.format(DateTimeFormatter.ofPattern("yyyy年MM月dd日")),style=MaterialTheme.typography.titleMedium)
            Text(if(week) "周区间 ${start.monthValue}.${start.dayOfMonth} — ${start.plusDays(6).monthValue}.${start.plusDays(6).dayOfMonth}"
                else date.format(DateTimeFormatter.ofPattern("EEEE",java.util.Locale.CHINA)),style=MaterialTheme.typography.bodySmall,color=Muted)
        }
        Action("选日期",primary=false,compact=true,onClick={datePicker=true})
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(if(week) "前一周" else "前一天",Modifier.weight(1f).fillMaxHeight(),primary=false,compact=true) { dateString=date.minusDays(if(week) 7 else 1).toString() }
        Action("回到今天",Modifier.weight(1.15f).fillMaxHeight(),primary=false,compact=true) { dateString=LocalDate.now().toString();week=false }
        Action(if(week) "后一周" else "后一天",Modifier.weight(1f).fillMaxHeight(),primary=false,compact=true) { dateString=date.plusDays(if(week) 7 else 1).toString() }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Action("按日查看",Modifier.weight(1f),primary=!week,compact=true) {week=false}
        Action("按周汇总",Modifier.weight(1f),primary=week,compact=true) {week=true}
    }
    if(datePicker) DateWheelDialog("选择统计日期",date,{datePicker=false}) {dateString=it.toString()}
    GlassPanel {
        Text(if(week) "所选周已记录" else "当日已记录",style=MaterialTheme.typography.labelLarge,color=Muted)
        Text(durationText(total),style=MaterialTheme.typography.headlineLarge)
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.6f))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Text("其中专注",style=MaterialTheme.typography.bodyMedium,color=Muted)
            Text(durationText(focusTotal),style=MaterialTheme.typography.titleMedium)
        }
    }
    GlassPanel {
        Text("时间分布",style=MaterialTheme.typography.titleLarge,modifier=Modifier.semantics { heading() })
        Text("各分类占已记录时间的比例",style=MaterialTheme.typography.bodySmall,color=Muted)
        TimePieChart(shares)
        if(shares.isEmpty()) Text("这段时间还没有记录，可切换日期或在下方补录。",style=MaterialTheme.typography.bodyMedium,color=Muted)
    }
    SmallTitle("原始记录")
    Action("补录时间",Modifier.fillMaxWidth(),primary=false) { edit(null) }
    entries.sortedBy { it.spans.first().start }.forEach { entry -> EntryRow(entry,vm.state.categories,window) { edit(entry) } }
}
