package com.qianzong.app.ui

import android.content.Context
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.backdrops.*
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import com.qianzong.app.data.*

@Composable fun QianZongApp(vm: LedgerViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var loanId by rememberSaveable {mutableStateOf<String?>(null)}
    var assetId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable {mutableStateOf(false)}
    SideEffect {vm.setEditorOpen(editorId!=null || assetId!=null || loanId!=null || showSettings)}
    DisposableEffect(vm) {onDispose {vm.setEditorOpen(false)}}
    var hiddenLedger by rememberSaveable { mutableStateOf(false) }
    var hiddenStats by rememberSaveable { mutableStateOf(false) }
    var hiddenAssets by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val effectsAllowed = !power.isPowerSaveMode && android.provider.Settings.Global.getFloat(context.contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f && android.provider.Settings.Secure.getInt(context.contentResolver,"high_text_contrast_enabled",0)==0
    QianZongTheme(state.settings,state.categories.filter {it.id.startsWith("custom:") || it.name!=it.id}.associate {it.id to it.name}) {
        val tr=LocalStrings.current
        CompositionLocalProvider(LocalEffectsAllowed provides effectsAllowed,LocalMotionEnabled provides (android.provider.Settings.Global.getFloat(context.contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f)) {
        val lightBars=MaterialTheme.colorScheme.background.luminance()>.5f
        SideEffect {
            (context as? android.app.Activity)?.let { activity ->
                androidx.core.view.WindowCompat.getInsetsController(activity.window,activity.window.decorView).apply {
                    isAppearanceLightStatusBars=lightBars
                    isAppearanceLightNavigationBars=lightBars
                }
            }
        }
        val backdrop=rememberLayerBackdrop()
        val miuixBackdrop=if(state.settings.style==AppStyle.MIUIX && effectsAllowed && android.os.Build.VERSION.SDK_INT>=33)
            top.yukonga.miuix.kmp.blur.rememberLayerBackdrop(backgroundColor=MaterialTheme.colorScheme.background) else null
        val pageState=rememberSaveableStateHolder()
        val scrollActivity=remember {PageScrollActivity()}
        val scroll=remember(tab) { object:NestedScrollConnection {
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset {
                if(available.y!=0f) scrollActivity.onScroll()
                if(source==NestedScrollSource.UserInput && kotlin.math.abs(available.y)>2f) {
                    val hide=available.y<0
                    when(tab) { 0->hiddenLedger=hide; 1->hiddenStats=hide; else->hiddenAssets=hide }
                }
                return Offset.Zero
            }
        } }
        Box(Modifier.fillMaxSize()) {
        val hasEditor=editorId!=null || assetId!=null || loanId!=null || showSettings
        Surface(Modifier.fillMaxSize().then(if(hasEditor) Modifier.clearAndSetSemantics {} else Modifier),color=MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                // The sampling layer never contains the dock or editor window.
                ThemeCanvas(Modifier.fillMaxSize().then(if(state.settings.style==AppStyle.GLASS) Modifier.layerBackdrop(backdrop) else Modifier)
                    .then(if(miuixBackdrop!=null) Modifier.miuixLayerBackdrop(miuixBackdrop) else Modifier)) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    if(state.settings.style==AppStyle.MIUIX) MiuixPageHeader(listOf(tr("ledger_title"),tr("statistics_title"),tr("assets_title"))[tab],onSettings={showSettings=true})
                    else Row(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(listOf(tr("ledger_title"),tr("statistics_title"),tr("assets_title"))[tab],style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                        }
                        AppIconButton(onClick={showSettings=true}) { Icon(Icons.Outlined.Settings,tr("settings")) }
                    }
                    when {
                        state.loading -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { AppLoadingIndicator() }
                        state.error!=null -> Column(Modifier.padding(24.dp)) { Text(tr.error(state.error!!)); AppButton(tr("retry"),vm::reload) }
                        else -> Box(Modifier.fillMaxSize().nestedScroll(scroll)) {
                            MainTabContent(tab,state.settings.style,LocalMotionEnabled.current,scrollActivity,warmupEnabled=!hasEditor&&!showAbout) {page ->
                            pageState.SaveableStateProvider(page) {
                            when(page) {
                                0 -> LedgerScreen(state,onEdit={editorId=it.id},onAdd={editorId="new"},onDelete=vm::deleteEntries)
                                1 -> StatisticsScreen(state)
                                2 -> AssetsScreen(state,onEdit={assetId=it.id},onAdd={assetId="new"},onRefresh=vm::refreshAssets,onLoan={loanId=it})
                            }
                            }
                            }
                        }
                    }
                }
                }
                // Single permanent mount: only placement changes on scroll.
                CompositionLocalProvider(LocalMiuixBackdrop provides miuixBackdrop) {
                    AppBottomDock(tab,{target->
                        if(tab!=target) {
                            tab=target
                            when(target) {0->hiddenLedger=false;1->hiddenStats=false;else->hiddenAssets=false}
                        }
                    },{editorId="new"},state.settings,backdrop,when(tab){0->hiddenLedger;1->hiddenStats;else->hiddenAssets},Modifier.align(Alignment.BottomCenter),effectsAllowed)
                }
            }
        }
        if(editorId!=null) key(editorId) { EntryEditor(state.entries.find { it.id==editorId },state.settings,vm,onClose={editorId=null}) }
        if(assetId!=null) key(assetId) { AssetEditor(state.assets.find { it.id==assetId },state.settings,vm,onClose={assetId=null}) }
        if(loanId!=null) key(loanId) {LoanPage(loanId!!,state,vm) {loanId=null}}
        if(showSettings) Box(if(showAbout) Modifier.clearAndSetSemantics {} else Modifier) {SettingsEditor(state,vm,onAbout={showAbout=true}) {showSettings=false}}
        if(showAbout) AboutPages(onClose={showAbout=false})
        }
        BackHandler(editorId==null && assetId==null && loanId==null && !showSettings && tab!=0) { tab=0 }
        }
    }
}
