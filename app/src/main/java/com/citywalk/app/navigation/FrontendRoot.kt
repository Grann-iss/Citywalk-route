package com.citywalk.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.citywalk.app.CitywalkApp
import com.citywalk.app.BuildConfig
import com.citywalk.app.feature.record.RecordViewModel
import com.citywalk.app.feature.record.RecordScreen
import com.citywalk.app.feature.history.HistoryScreen
import com.citywalk.app.ui.theme.CitywalkTheme
import com.example.data.*
import com.example.ui.CitywalkUiState
import com.example.ui.screens.MineScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
fun FrontendRoot(vm: RecordViewModel, command: (String)->Unit) {
    val context=LocalContext.current
    val repository=(context.applicationContext as CitywalkApp).recordingRepository
    val routes by vm.recent.collectAsState()
    val active by vm.active.collectAsState()
    var preview by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    var routeId by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf(MineCategory.RECORDS) }
    var records by remember { mutableStateOf<List<WalkRecord>?>(null) }
    var loadError by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val completed=routes.filter {it.recordingStatus=="completed"}
    LaunchedEffect(completed,retry) {
        records=null;loadError=false
        try { records=withContext(Dispatchers.IO) { completed.map { route ->
            val date=Instant.ofEpochMilli(route.startedAt).atZone(ZoneId.systemDefault())
            WalkRecord(route.id,route.title,date.format(DateTimeFormatter.ofPattern("MM/dd")),"",date.format(DateTimeFormatter.ofPattern("HH:mm")),
                repository.liveTrack(route.id).first().distanceMeters/1000.0,(route.activeDurationMs/1000).toInt(),"","本机实测记录",route.organizeStatus=="pending")
        } } } catch(e:kotlinx.coroutines.CancellationException) {throw e} catch(e:Exception) {loadError=true}
    }
    val dayCount=completed.map {Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()}.distinct().size
    val marks=completed.map {Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()}
        .filter {YearMonth.from(it)==YearMonth.now()}.distinct().map {CalendarWalkMark(it.dayOfMonth,"·",true,0)}
    fun openHistory(id:String?=null) {routeId=id;history=true}
    fun unavailable() {notice="这项功能尚未开放。真实记录和历史回看已可使用。"}
    CitywalkTheme {
        if(history) {
            HistoryScreen(completed,repository,context.getSharedPreferences("map",0).getBoolean("agreed",false)&&BuildConfig.AMAP_KEY_CONFIGURED,
                onClose={history=false;routeId=null},initialRouteId=routeId)
        } else Column(Modifier.fillMaxSize().then(if(BuildConfig.DEBUG && active==null) Modifier.statusBarsPadding() else Modifier)) {
            if(BuildConfig.DEBUG && active==null) Row(Modifier.fillMaxWidth().height(28.dp).padding(horizontal=12.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(if(preview) "UI 预览 · 发现内容为示例" else "本机模式 · 公开路线待接入",style=MaterialTheme.typography.labelSmall)
                TextButton(onClick={preview=!preview},modifier=Modifier.height(28.dp),contentPadding=PaddingValues(0.dp)) {Text(if(preview) "退出预览" else "预览原型",style=MaterialTheme.typography.labelSmall)}
            }
            Box(Modifier.weight(1f)) {
                com.example.ui.CitywalkApp(preview=preview && BuildConfig.DEBUG,recordingActive=active!=null,
                    recordContent={Box(Modifier.fillMaxSize().padding(bottom=if(active==null) 64.dp else 0.dp)) {
                        RecordScreen(vm,{openHistory()},::unavailable,{openHistory(it)},command)
                    }},
                    mineContent={
                        if(loadError) Column(Modifier.padding(32.dp)) {Text("本机记录读取失败，原始记录仍保留。 ");TextButton(onClick={retry++}){Text("重试")}} else if(records==null) CircularProgressIndicator(Modifier.padding(32.dp)) else {
                            val state=CitywalkUiState(user=UserProfile(false,"本机旅人","未设置",dayCount),walkRecords=records.orEmpty(),
                                calendarMarks=marks,mineCategory=category,referenceRoutes=emptyList(),userRoutes=emptyList(),discoveryRoutes=emptyList())
                            MineScreen(state,onOpenCityPicker=::unavailable,onOpenSettings=::unavailable,onOpenFullCalendar=::unavailable,
                                onResumeDraft={openHistory(it.id)},onUseReference={unavailable()},onOpenReferenceDetail={unavailable()},
                                onSelectCategory={category=it},onSelectMyRouteFilter={},onOpenGuideImport=::unavailable,
                                onToggleUserRouteVisibility={unavailable()},onRenameUserRoute={_,_->unavailable()},onDeleteUserRoute={unavailable()},
                                onRenameReferenceRoute={_,_->unavailable()},onDeleteReferenceRoute={unavailable()},
                                onOpenDiscoveryDetail={unavailable()},onToggleFavorite={unavailable()},modifier=Modifier.padding(bottom=64.dp))
                        }
                    })
            }
        }
        if(notice!=null) AlertDialog(onDismissRequest={notice=null},text={Text(notice!!)},confirmButton={TextButton(onClick={notice=null}){Text("知道了")}})
    }
}
