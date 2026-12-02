package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qianzong.app.BuildConfig
import com.qianzong.app.data.AppUpdateState

/** Keep the actions fixed while long release notes scroll independently. */
@Composable internal fun UpdateDialog(state:AppUpdateState,onDismiss:()->Unit,onIgnore:()->Unit,onUpdate:()->Unit) {
    val release=state.release?:return
    val tr=LocalStrings.current
    val notesHeight=(LocalConfiguration.current.screenHeightDp.dp*.32f).coerceIn(100.dp,260.dp)
    AppModal(true,tr("update_title"),onDismiss,solidSurface=true) {
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(tr("update_current_version",BuildConfig.VERSION_NAME),fontWeight=FontWeight.SemiBold)
            Text(tr("update_latest_version",release.version),fontWeight=FontWeight.SemiBold)
        }
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        SelectionContainer {
            Text(release.notes.ifBlank {tr("update_no_notes")},
                Modifier.fillMaxWidth().heightIn(max=notesHeight).verticalScroll(rememberScrollState()).testTag("updateNotes"),
                style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if(state.downloading || state.apk!=null) Column(Modifier.fillMaxWidth().testTag("updateProgress"),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            AppProgressBar(if(state.apk!=null) 1f else state.progress/100f,Modifier.fillMaxWidth())
            Text(if(state.apk!=null) tr("update_ready") else tr("update_progress",state.progress),
                Modifier.semantics {liveRegion=LiveRegionMode.Polite},style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.error?.let {Text(tr(it),Modifier.testTag("updateError"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
        Row(Modifier.fillMaxWidth().testTag("updateActions"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            AppSecondaryButton(onDismiss,Modifier.weight(1f).testTag("dismissUpdate")) {Text(tr("cancel"))}
            AppSecondaryButton(onIgnore,Modifier.weight(1f).testTag("ignoreUpdate"),enabled=!state.downloading) {Text(tr("update_ignore"))}
            AppButton(tr(if(state.apk!=null) "update_install_action" else "update_now"),onUpdate,
                Modifier.weight(1f).testTag("confirmUpdate"),enabled=!state.downloading)
        }
    }
}
