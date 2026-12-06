package cn.lifeos.app

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import java.util.Locale

private fun downloadSize(bytes: Long)=String.format(Locale.CHINA,"%.1f MB",bytes/1_000_000.0)

@Composable fun UpdateDialog(vm: LifeViewModel,close: () -> Unit) {
    val updates=vm.updates
    val state=updates.state
    val context=LocalContext.current
    var sourceOpen by rememberSaveable { mutableStateOf(updates.url.isBlank()) }
    var source by remember(updates.url) { mutableStateOf(updates.url) }
    var sourceError by remember { mutableStateOf<String?>(null) }
    var installMessage by remember { mutableStateOf<String?>(null) }
    val installerPermission=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if(context.packageManager.canRequestPackageInstalls()) updates.install(context)
        else installMessage="尚未允许安装更新，可稍后重试。"
    }
    fun install() {
        installMessage=null
        if(context.packageManager.canRequestPackageInstalls()) updates.install(context)
        else runCatching {
            installerPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,"package:${context.packageName}".toUri()))
        }.onFailure { installMessage="无法打开安装授权页，请在系统设置中允许 LIFE OS 安装更新。" }
    }
    Form("应用更新",vm,close,footer={
        when(state.stage) {
            UpdateStage.CHECKING,UpdateStage.DOWNLOADING,UpdateStage.VERIFYING -> Action("取消",Modifier.fillMaxWidth(),primary=false,onClick=updates::cancel)
            UpdateStage.READY -> Action("安装更新",Modifier.fillMaxWidth(),enabled=vm.state.timer==null,onClick=::install)
            else -> if(state.file!=null) {
                Action("重试安装",Modifier.fillMaxWidth(),enabled=vm.state.timer==null,onClick=::install)
            } else if(updates.hasUpdate && state.release!!.minSdk<=Build.VERSION.SDK_INT) {
                Action(if(state.stage==UpdateStage.ERROR) "重新下载" else "下载更新",Modifier.fillMaxWidth(),onClick=updates::download)
            } else Action("检查更新",Modifier.fillMaxWidth(),enabled=updates.url.isNotBlank()) {updates.check()}
        }
    }) {
        Text("当前版本 ${BuildConfig.VERSION_NAME}",style=MaterialTheme.typography.titleMedium)
        Text("检查和下载更新时联网，时间记录与待办留在本机。",style=MaterialTheme.typography.bodySmall,color=Muted)
        val status=when(state.stage) {
            UpdateStage.IDLE -> if(updates.url.isBlank()) "尚未设置更新来源" else "随时检查新版本"
            UpdateStage.CHECKING -> "正在检查更新…"
            UpdateStage.CURRENT -> "已是最新版本"
            UpdateStage.AVAILABLE -> "发现新版本 ${state.release?.versionName}"
            UpdateStage.DOWNLOADING -> "正在下载更新"
            UpdateStage.VERIFYING -> "正在校验安装包…"
            UpdateStage.READY -> "更新已准备好"
            UpdateStage.ERROR -> "本次更新未完成"
        }
        Text(status,style=MaterialTheme.typography.titleLarge,modifier=Modifier.semantics {liveRegion=LiveRegionMode.Polite})
        if(state.stage==UpdateStage.CHECKING || state.stage==UpdateStage.VERIFYING) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(state.stage==UpdateStage.DOWNLOADING) {
            val expected=state.release!!.sizeBytes
            LinearProgressIndicator(progress={ (state.received.toFloat()/expected).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
            Text("${downloadSize(state.received)} / ${downloadSize(expected)}",style=MaterialTheme.typography.bodySmall,color=Muted)
        }
        state.error?.let {Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)}
        installMessage?.let {Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)}
        if(updates.hasUpdate) state.release?.let { release ->
            Text("版本 ${release.versionName} · ${downloadSize(release.sizeBytes)}",style=MaterialTheme.typography.bodyMedium,color=Muted)
            if(release.minSdk>Build.VERSION.SDK_INT) Text("新版本需要 API ${release.minSdk} 或更高的 Android 系统。当前版本仍可继续使用。",style=MaterialTheme.typography.bodyMedium,color=Muted)
            if(release.releaseNotes.isNotBlank()) {
                Text("更新内容",style=MaterialTheme.typography.titleMedium)
                Text(release.releaseNotes,style=MaterialTheme.typography.bodyMedium)
            }
        }
        if(state.stage==UpdateStage.READY) Text("安装包已通过完整性、版本和签名校验。安装由系统确认，原有数据会保留。",style=MaterialTheme.typography.bodySmall,color=Muted)
        if(state.stage==UpdateStage.READY && vm.state.timer!=null) Text("请先结束并保存当前专注，再安装更新。",style=MaterialTheme.typography.bodyMedium,color=Muted)
        if(state.checkedAt>0) Text("最近检查 ${dateText(state.checkedAt)} ${clock(state.checkedAt)}",style=MaterialTheme.typography.bodySmall,color=Muted)
        HorizontalDivider()
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("自动检查更新",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
            Switch(updates.autoCheck,updates::changeAutoCheck,enabled=updates.url.isNotBlank())
        }
        Text("开启后，只在打开应用时检查，每天最多一次；有未结束计时时暂缓检查。",style=MaterialTheme.typography.bodySmall,color=Muted)
        Action(if(sourceOpen) "收起更新来源" else "设置更新来源",Modifier.fillMaxWidth(),primary=false,compact=true,enabled=!updates.working) {sourceOpen=!sourceOpen}
        if(sourceOpen) {
            Text("请使用发布者提供的 HTTPS 更新地址。",style=MaterialTheme.typography.bodySmall,color=Muted)
            if(BuildConfig.DEFAULT_UPDATE_URL.isNotBlank()) Text("留空恢复默认来源；自动检查可随时关闭。",style=MaterialTheme.typography.bodySmall,color=Muted)
            OutlinedTextField(source,{source=it;sourceError=null},label={Text("更新地址")},singleLine=true,
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri),modifier=Modifier.fillMaxWidth(),enabled=!updates.working,
                textStyle=MaterialTheme.typography.bodyMedium,isError=sourceError!=null)
            sourceError?.let {Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
            Action("保存更新来源",Modifier.fillMaxWidth(),primary=false,enabled=!updates.working) {
                runCatching {updates.source(source)}.onSuccess {sourceOpen=updates.url.isBlank();vm.message="更新来源已保存"}
                    .onFailure {sourceError=it.message ?: "请检查更新地址"}
            }
        }
    }
}

@Composable fun PrivacyDialog(vm: LifeViewModel,close: () -> Unit) {
    Form("隐私与数据",vm,close) {
        Text("生活记录留在本机",style=MaterialTheme.typography.titleMedium)
        Text("分类、四象限待办、活动名称、备注和时间记录保存在手机应用私有数据库中。应用不提供账号、云同步、广告或行为分析。",style=MaterialTheme.typography.bodyMedium)
        Text("你决定何时联网",style=MaterialTheme.typography.titleMedium)
        Text("手动检查或下载更新时，会访问你设置的更新来源及其下载服务。自动检查默认关闭，开启后可随时关闭。更新请求不附带生活记录、设备标识或通讯录。服务提供方仍可接收到 IP 地址、请求时间及包含应用版本的请求信息。",style=MaterialTheme.typography.bodyMedium)
        Text("备份与删除",style=MaterialTheme.typography.titleMedium)
        Text("可编辑或删除记录，或在设置中导出 JSON 备份。备份文件可能含私人信息，请自行保管。卸载或清除应用数据会删除本机数据库，应用未启用系统自动云备份。更新包使用原签名覆盖安装时保留数据。",style=MaterialTheme.typography.bodyMedium)
        Text("权限由用途决定",style=MaterialTheme.typography.titleMedium)
        Text("通知和准时提醒用于回顾、日程与倒计时；开机接收用于恢复提醒；网络用于更新；安装授权仅在你选择安装更新时申请。拒绝更新和安装授权不影响本地记录。",style=MaterialTheme.typography.bodyMedium)
        Text("当前更新来源：${vm.updates.url.takeIf {it.isNotBlank()}?.let {runCatching {UpdatePolicy.httpsUrl(it).host}.getOrDefault("未设置")} ?: "未设置"}。如需联系发布者，请通过安装包下载页提供的渠道。",style=MaterialTheme.typography.bodySmall,color=Muted)
    }
}

@Composable fun LicensesDialog(vm: LifeViewModel,close: () -> Unit) {
    val context=LocalContext.current
    val license=remember { context.assets.open("licenses/font-OFL.txt").bufferedReader().use {it.readText()} }
    Form("开源与字体许可",vm,close) {
        Text("Noto Serif SC",style=MaterialTheme.typography.titleMedium)
        Text("字体版权归原作者所有，按 SIL Open Font License 1.1 使用。",style=MaterialTheme.typography.bodyMedium)
        Text("AndroidX Compose、Lifecycle、Room 等组件按 Apache License 2.0 使用，其发行声明保留在安装包中。",style=MaterialTheme.typography.bodySmall,color=Muted)
        Text(license,style=MaterialTheme.typography.bodySmall,color=Muted)
    }
}
