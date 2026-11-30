package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.*
import kotlinx.coroutines.launch

@Composable fun CategoryManager(income:Boolean,custom:List<Category>,vm:LedgerViewModel,onDismiss:()->Unit,onAdded:(String)->Unit) {
    val tr=LocalStrings.current
    val options=managedCategories(income,custom).filterNot {it.deleted}
    var editing by rememberSaveable {mutableStateOf<String?>(null)}
    var name by rememberSaveable {mutableStateOf("")}
    var removing by remember {mutableStateOf<Category?>(null)}
    var error by remember {mutableStateOf<String?>(null)}
    var saving by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    AppModal(true,tr("manage_categories"),{if(!saving) onDismiss()}) {
        AppField(name,{name=it.take(40);error=null},tr(if(editing==null) "category_name" else "rename_category"),Modifier.testTag("categoryName"))
        error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            AppSecondaryButton({if(editing!=null) {editing=null;name=""} else onDismiss()},Modifier.weight(1f),!saving) {Text(tr(if(editing!=null) "cancel" else "close"))}
            AppButton(tr(if(editing==null) "add_category" else "save_changes"),{
                saving=true;error=null
                scope.launch {
                    runCatching {
                        require(options.none {it.id!=editing && tr.label(it.id).equals(name.trim(),true)}) {"error_category_duplicate"}
                        if(editing==null) vm.addCategory(income,name).id else {vm.editCategory(editing!!,income,name);null}
                    }.onSuccess {id->if(id!=null) onAdded(id) else {editing=null;name=""}}.onFailure {error=tr.error(it)}
                    saving=false
                }
            },Modifier.weight(1f).testTag("saveCategory"),!saving && name.isNotBlank())
        }
        Text(tr("category_manage_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=280.dp).testTag("categoryManagerList"),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            items(options,key={it.id}) {category ->
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(tr.label(category.id),Modifier.weight(1f))
                    if(category.id in protectedCategories) Icon(Icons.Outlined.Lock,tr("category_fixed"),Modifier.padding(12.dp))
                    else {
                        AppIconButton({editing=category.id;name=tr.label(category.id);error=null},modifier=Modifier.testTag("renameCategory-${category.id}"),enabled=!saving) {Icon(Icons.Outlined.Edit,tr("rename_category"))}
                        AppIconButton({removing=category},modifier=Modifier.testTag("deleteCategory-${category.id}"),enabled=!saving) {Icon(Icons.Outlined.Delete,tr("delete_category"),tint=MaterialTheme.colorScheme.error)}
                    }
                }
            }
        }
    }
    removing?.let {category -> Confirm(tr("delete_category"),tr("delete_category_note",tr.label(category.id)),{removing=null},{
        removing=null;saving=true;error=null
        scope.launch {
            runCatching {vm.editCategory(category.id,income,null,delete=true)}
                .onSuccess {if(editing==category.id) {editing=null;name=""}}.onFailure {error=tr.error(it)}
            saving=false
        }
    })}
}
