package com.qianzong.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qianzong.app.BuildConfig
import com.qianzong.app.R
import com.qianzong.app.data.*

val sponsorshipWallets=listOf(
    "Solana · SOL" to "GseMb4yCgfhyMvkA7jP6QhMe4e5nMPnxgJqqrA8Aq7eJ",
    "Ethereum · ETH / ERC20" to "0xcB2f6fc5eF905e89cDeE7F2eB59faD9A93043324",
    "TON" to "UQATTF8wVv_Q8x42OYyDOUcM1Ti0HA-VdZ0b5zUd78_lEYqj",
    "TRON · TRX / TRC20" to "TXDFyQKRSLt6dmbs3tcJbEJbcHsokbgKSn",
    "Sui · SUI" to "0xd61db83d28fc0da34e55b9488d3927fc5b6515cc96c6109c0f8ed451980af4bb",
    "Bitcoin · BTC" to "1BhMBUVLySJg3qNgFNxYPFMGbcd4KFxkrK",
    "Dogecoin · DOGE" to "DEJ6MMqAjX55YfXXtFQVeYrCbadntYwZCs")

@Composable fun AboutPages(onClose:()->Unit,updates:AppUpdateViewModel=viewModel()) {
    val tr=LocalStrings.current;val context=LocalContext.current
    var page by rememberSaveable {mutableStateOf<String?>(null)}
    var license by rememberSaveable {mutableStateOf<String?>(null)}
    val update by updates.state.collectAsState()
    var awaitingUpdate by rememberSaveable {mutableStateOf(false)}
    var updateDialog by rememberSaveable {mutableStateOf(false)}
    LaunchedEffect(awaitingUpdate,update.checking,update.checked,update.error) {
        if(awaitingUpdate&&!update.checking) {
            awaitingUpdate=false
            if(update.release!=null) updateDialog=true
            else Toast.makeText(context,tr(update.error?:"update_latest"),Toast.LENGTH_LONG).show()
        }
    }
    fun open(url:String) {runCatching {context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure {Toast.makeText(context,tr("about_link_failed"),Toast.LENGTH_LONG).show()}}
    Box {
        Box(if(page!=null||license!=null) Modifier.clearAndSetSemantics {} else Modifier) {
            AboutShell(tr("about"),onClose) {
                AboutPanel {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                        Image(painterResource(R.drawable.ic_launcher),null,Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)))
                        Column {Text(tr("app_name"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold);Text("V${BuildConfig.VERSION_NAME}",style=MaterialTheme.typography.bodyMedium)}
                    }
                    Text(tr("about_tagline"),Modifier.padding(top=8.dp))
                }
                AboutPanel {Text(tr("about_intro"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold);Text(tr("about_intro_body"));Text(tr("about_ai_credit"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                val rows=listOf(
                    Triple("about_github",Icons.Outlined.Code,"about_github_desc"),Triple("about_sponsor",Icons.Outlined.FavoriteBorder,"about_sponsor_desc"),
                    Triple("about_disclaimer",Icons.Outlined.Info,"about_disclaimer_desc"),Triple("about_licenses",Icons.Outlined.Description,"about_licenses_desc"),
                    Triple("about_app_license",Icons.Outlined.VerifiedUser,"about_app_license_desc"),Triple("about_privacy",Icons.Outlined.PrivacyTip,"about_privacy_desc"),
                    Triple("about_version",Icons.Outlined.SystemUpdate,"about_version_desc"))
                AboutPanel {
                    Text(tr("about_more"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Column {
                    rows.forEachIndexed {i,(key,icon,description)->
                        AboutRow(tr(key),if(key=="about_version") when {update.checking->tr("update_checking");update.release!=null->tr("update_available",update.release!!.version);else->tr(description,BuildConfig.VERSION_NAME)} else tr(description),icon,key,update.release!=null&&key=="about_version") {
                            when(key) {
                                "about_github"->open(ProjectLinks.REPOSITORY)
                                "about_app_license"->license="LICENSE.txt"
                                "about_version"->if(update.downloading||update.apk!=null) updateDialog=true else if(!update.checking) {updates.check();awaitingUpdate=true}
                                else->page=key
                            }
                        }
                        if(i<rows.lastIndex) AboutDivider(60)
                    }}
                }
            }
        }
        page?.let {current->key(current) {
            Box(if(license!=null) Modifier.clearAndSetSemantics {} else Modifier) {
                AboutShell(tr(current),{page=null}) {
                    when(current) {
                        "about_sponsor"->SponsorContent()
                        "about_disclaimer"->DocumentSections(listOf("about_disclaimer_legal","about_disclaimer_accuracy","about_disclaimer_service","about_disclaimer_rights"))
                        "about_privacy"->{Text(tr("about_privacy_date"));DocumentSections(listOf("about_privacy_local","about_privacy_network","about_privacy_credentials","about_privacy_updates","about_privacy_delete","about_privacy_tracking"));AppSecondaryButton({open("${ProjectLinks.REPOSITORY}/issues")},Modifier.fillMaxWidth()) {Text(tr("about_feedback"))}}
                        "about_licenses"->{
                            Text(tr("about_licenses_body"))
                            val notices=listOf("AndroidX / Jetpack Compose / Kotlin / kotlinx.coroutines / MIUIX" to "Apache-2.0.txt",
                                "AndroidLiquidGlass / Backdrop" to "AndroidLiquidGlass-Apache-2.0.txt","Coil 2.7.0" to "Coil-Apache-2.0.txt",
                                "MaterialKolor 3.0.1" to "MaterialKolor-MIT.txt","Material Color Utilities" to "Apache-2.0.txt","BondMail" to "BondMail-MIT.txt",
                                tr("about_notices") to "THIRD_PARTY_NOTICES.md")
                            AboutPanel {Column {notices.forEachIndexed {i,(name,file)->
                                AboutRow(name,tr("about_full_license"),Icons.Outlined.Description,"license-$file") {license=file}
                                if(i<notices.lastIndex) AboutDivider(60)
                            }}}
                        }
                    }
                }
            }
        }}
        license?.let {file->key(file) {
            AboutShell(tr(if(file=="LICENSE.txt") "about_app_license" else "about_full_license"),{license=null}) {
                if(file=="LICENSE.txt") Text(tr("about_license_scope"))
                val text=remember(file) {context.assets.open("licenses/$file").bufferedReader().use {it.readText()}}
                SelectionContainer {Text(text,style=MaterialTheme.typography.bodySmall)}
            }
        }}
        if(updateDialog&&update.release!=null) AppModal(true,tr("update_available",update.release!!.version),{updates.cancel();updateDialog=false},solidSurface=true) {
            UpdateContent(updates) {open(ProjectLinks.RELEASES)}
            AppSecondaryButton({updates.cancel();updateDialog=false},Modifier.fillMaxWidth().testTag("dismissUpdate")) {Text(tr("cancel"))}
        }
    }
}

@Composable private fun AboutShell(title:String,onClose:()->Unit,content:@Composable ColumnScope.()->Unit) {
    PredictivePage(false,false,onClose) {close->ThemeCanvas(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if(LocalAppStyle.current==AppStyle.MIUIX) MiuixPageHeader(title,close,backTag="aboutBack")
            else Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
                AppIconButton(close,modifier=Modifier.testTag("aboutBack")) {Icon(Icons.AutoMirrored.Outlined.ArrowBack,LocalStrings.current("close"))}
                Text(title,Modifier.padding(start=6.dp),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            }
            Column(Modifier.widthIn(max=640.dp).fillMaxWidth().align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(top=8.dp,bottom=24.dp).testTag("aboutScroll"),verticalArrangement=Arrangement.spacedBy(16.dp),content=content)
        }
    }}
}
@Composable private fun AboutPanel(index:Int=0,count:Int=1,content:@Composable ColumnScope.()->Unit) {
    val style=LocalAppStyle.current
    if(style==AppStyle.MIUIX) top.yukonga.miuix.kmp.basic.Card(Modifier.fillMaxWidth(),insideMargin=PaddingValues(18.dp)) {Column(verticalArrangement=Arrangement.spacedBy(10.dp),content=content)}
    else Surface(shape=if(style==AppStyle.MATERIAL) groupShape(index,count) else RoundedCornerShape(26.dp),
        color=MaterialTheme.colorScheme.surface,border=if(style==AppStyle.GLASS) BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=.55f)) else null) {
        Column(Modifier.fillMaxWidth().padding(if(style==AppStyle.MATERIAL) 16.dp else 18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable private fun AboutRow(title:String,subtitle:String,icon:ImageVector,tag:String,badge:Boolean=false,onClick:()->Unit) {
    if(LocalAppStyle.current==AppStyle.MIUIX) {
        top.yukonga.miuix.kmp.preference.ArrowPreference(title=title,summary=subtitle,onClick=onClick,
            modifier=Modifier.testTag(tag),insideMargin=PaddingValues(vertical=12.dp),
            startAction={Box {
                Icon(icon,null,Modifier.size(28.dp),tint=MaterialTheme.colorScheme.onSurface)
                if(badge) Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(MaterialTheme.colorScheme.error,CircleShape))
            }},endActions={if(tag=="about_version"&&subtitle==LocalStrings.current("update_checking")) AppLoadingIndicator()})
        return
    }
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).testTag(tag).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Box {
            Box(Modifier.size(46.dp).background(MaterialTheme.colorScheme.secondaryContainer,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center) {Icon(icon,null,Modifier.size(24.dp),MaterialTheme.colorScheme.onSecondaryContainer)}
            if(badge) Box(Modifier.align(Alignment.TopEnd).size(9.dp).background(MaterialTheme.colorScheme.error,RoundedCornerShape(50)))
        }
        Column(Modifier.weight(1f).padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if(tag=="about_version"&&subtitle==LocalStrings.current("update_checking")) AppLoadingIndicator()
        else Icon(if(tag=="about_github") Icons.AutoMirrored.Outlined.OpenInNew else Icons.Outlined.ChevronRight,null,Modifier.size(18.dp))
    }
}
@Composable private fun AboutDivider(inset:Int=0) {
    HorizontalDivider(Modifier.padding(start=inset.dp),color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.45f))
}
@Composable private fun DocumentSections(keys:List<String>) {
    AboutPanel {Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
        keys.forEachIndexed {i,key->
            SelectionContainer {Text(LocalStrings.current(key))}
            if(i<keys.lastIndex) AboutDivider()
        }
    }}
}
@Composable private fun SponsorContent() {
    val tr=LocalStrings.current;val context=LocalContext.current
    var qr by rememberSaveable {mutableStateOf<Int?>(null)}
    Text(tr("about_sponsor_body"));Text(tr("about_sponsor_network"),style=MaterialTheme.typography.bodySmall)
    sponsorshipWallets.forEachIndexed {i,(network,address)->AboutPanel {
        Text(network,fontWeight=FontWeight.SemiBold)
        SelectionContainer {Text(address,Modifier.padding(vertical=12.dp),fontFamily=FontFamily.Monospace)}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            AppSecondaryButton({(context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(network,address));Toast.makeText(context,tr("about_copied"),Toast.LENGTH_SHORT).show()},Modifier.weight(1f)) {Text(tr("about_copy"))}
            AppSecondaryButton({qr=i},Modifier.weight(1f).testTag("sponsorQr-$i")) {Text(tr("about_qr"))}
        }
    }}
    qr?.let {i->val (network,address)=sponsorshipWallets[i]
        AppModal(true,network,{qr=null}) {
            val bitmap=remember(address) {context.assets.open("sponsorship/$address.png").use {BitmapFactory.decodeStream(it)}.asImageBitmap()}
            Image(bitmap,tr("about_qr"),Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White),filterQuality=FilterQuality.None)
            SelectionContainer {Text(address,style=MaterialTheme.typography.bodySmall,fontFamily=FontFamily.Monospace)}
            Text(tr("about_qr_note"),style=MaterialTheme.typography.bodySmall)
            AppButton(tr("close"),{qr=null},Modifier.fillMaxWidth())
        }
    }
}
@Composable private fun UpdateContent(updates:AppUpdateViewModel,onWeb:()->Unit) {
    val state by updates.state.collectAsState();val tr=LocalStrings.current;val context=LocalContext.current
    fun install() {runCatching {updates.install(context)}.onFailure {Toast.makeText(context,tr.error(it),Toast.LENGTH_LONG).show()}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {if(context.packageManager.canRequestPackageInstalls()) install()}
    when {
        state.checking->{AppLoadingIndicator();Text(tr("update_checking"))}
        state.release!=null->{
            val release=state.release!!
            SelectionContainer {Text(release.notes.ifBlank {tr("update_no_notes")},Modifier.heightIn(max=200.dp).verticalScroll(rememberScrollState()))}
            when {
                state.downloading->{LinearProgressIndicator(progress={state.progress/100f},modifier=Modifier.fillMaxWidth());Text(tr("update_progress",state.progress))}
                state.apk!=null->AppButton(tr("update_install"),{
                    if(context.packageManager.canRequestPackageInstalls()) install()
                    else runCatching {permission.launch(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:${context.packageName}")))}.onFailure {Toast.makeText(context,tr("about_link_failed"),Toast.LENGTH_LONG).show()}
                },Modifier.fillMaxWidth())
                else->AppButton(tr("update_download"),updates::download,Modifier.fillMaxWidth())
            }
        }
        state.checked->Text(tr("update_latest"))
    }
    state.error?.let {Text(tr(it),color=MaterialTheme.colorScheme.error)}
    Text(tr("update_install_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    AppTextButton(onWeb) {Text(tr("update_open_releases"))}
}
