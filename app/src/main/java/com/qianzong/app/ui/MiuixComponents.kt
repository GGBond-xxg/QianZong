package com.qianzong.app.ui

import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalMiuixBackdrop = staticCompositionLocalOf<Backdrop?> { null }

internal object MiuixAppIcons {
    val destinations by lazy { listOf(MiuixIcons.Symbol.Book, MiuixIcons.Symbol.DigitalStatistics, MiuixIcons.Symbol.Wallet).map { it.toImageVector() } }
    val add by lazy { MiuixIcons.Symbol.Add.toImageVector() }
    val settings by lazy { MiuixIcons.Symbol.Settings.toImageVector() }
    val back by lazy { MiuixIcons.Symbol.Back.toImageVector() }
}

/** The native bar owns rendering, pointer gestures, selection and accessibility. */
@Composable internal fun MiuixBottomDock(selected:Int,onSelect:(Int)->Unit,onAdd:()->Unit,hidden:Boolean,modifier:Modifier=Modifier) {
    val tr=LocalStrings.current
    val labels=listOf(tr("nav_ledger"),tr("nav_statistics"),tr("nav_assets"))
    val items=remember(labels) { labels.mapIndexed { index,label -> GlassNavigationItem(MiuixAppIcons.destinations[index],label,label) } }
    val backdrop=LocalMiuixBackdrop.current
    val container=modifier.widthIn(max=600.dp).fillMaxWidth().testTag("bottomDock")
    Box(container) {
        if(Build.VERSION.SDK_INT>=33) {
            GlassNavigationBar(items=items,selectedIndex=selected,onSelect=onSelect,backdrop=backdrop,
                visible=!hidden,modifier=Modifier.fillMaxWidth().padding(horizontal=24.dp).testTag("miuixNavigation"),
                trailingAction={
                    GlassFloatingActionButton(onClick=onAdd,backdrop=backdrop,size=GlassNavigationBarDefaults.Height,
                        modifier=Modifier.testTag("addEntry")) {
                        Icon(MiuixAppIcons.add,tr("add_entry"),tint=MiuixTheme.colorScheme.onPrimary)
                    }
                })
        } else {
            val offset by animateDpAsState(if(hidden) BottomDockDefaults.HiddenDistance else 0.dp,label="miuixDockOffset")
            Row(Modifier.fillMaxWidth().offset(y=offset).navigationBarsPadding().padding(horizontal=24.dp,vertical=20.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) {
                    FloatingNavigationBar(defaultWindowInsetsPadding=false,modifier=Modifier.fillMaxWidth().testTag("miuixNavigation")) {
                        Row {
                            labels.forEachIndexed { index,label ->
                                FloatingNavigationBarItem(selected==index,{onSelect(index)},MiuixAppIcons.destinations[index],label,Modifier.weight(1f).testTag("tab$index"))
                            }
                        }
                    }
                }
                FloatingActionButton(onClick=onAdd,modifier=Modifier.testTag("addEntry")) {Icon(MiuixAppIcons.add,tr("add_entry"))}
            }
        }
    }
}

@Composable internal fun MiuixPageHeader(title:String,onBack:(()->Unit)?=null,busy:Boolean=false,backTag:String="",onSettings:(()->Unit)?=null) {
    val tr=LocalStrings.current
    SmallTopAppBar(title=title,defaultWindowInsetsPadding=false,
        navigationIcon={if(onBack!=null) AppIconButton(onBack,Modifier.testTag(backTag),!busy) {
            Icon(MiuixAppIcons.back,tr("close"),tint=MiuixTheme.colorScheme.onSurface)
        }},
        actions={
            if(onSettings!=null) AppIconButton(onSettings) {Icon(MiuixAppIcons.settings,tr("settings"),tint=MiuixTheme.colorScheme.onSurface)}
            if(busy) AppLoadingIndicator(Modifier.padding(end=16.dp).size(24.dp))
        })
}
