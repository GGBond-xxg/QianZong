package com.qianzong.app.ui

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.util.Locale

/** Public localization boundary. Add a JSON dictionary and register its language code here. */
object AppLanguages {
    val codes=listOf("zh-CN","zh-TW","en","system")
    fun resolve(code:String,system:Locale):String=when {
        code!="system"->code.takeIf {it in codes}?:"en"
        system.language!="zh"->"en"
        system.script=="Hant" || system.country in setOf("TW","HK","MO")->"zh-TW"
        else->"zh-CN"
    }
}

class Strings(val locale:Locale,private val primary:Map<String,String>,private val fallback:Map<String,String>,private val labels:Map<String,String>,private val customLabels:Map<String,String> = emptyMap()) {
    operator fun invoke(key:String,vararg args:Any?):String {
        val template=primary[key]?:fallback[key]?:key
        return Regex("\\{(\\d+)\\}").replace(template) {match->
            args.getOrNull(match.groupValues[1].toInt())?.let {if(it is String) label(it) else it.toString()}?:match.value
        }
    }
    /** Legacy category/state identifiers are never translated in storage or comparisons. */
    fun label(value:String)=customLabels[value]?:labels[value]?.let {invoke(it)}?:value
    fun error(error:Throwable)=error(error.message?:"error_save_retry")
    fun error(message:String):String {
        val parts=message.split('|')
        return if(parts[0] in fallback) invoke(parts[0],*parts.drop(1).toTypedArray()) else message
    }
    fun quote(info:String):String {
        var result=error(info)
        listOf("quote_stale","quote_cached","quote_unknown_time","quote_identity","quote_service").forEach {key->result=result.replace(key,invoke(key))}
        // Existing saved quote metadata remains readable when switching language.
        mapOf(" · 缓存已过期，请核对后保存" to "quote_stale"," · 缓存报价" to "quote_cached","时间未知" to "quote_unknown_time","相同币种" to "quote_identity").forEach {(old,key)->result=result.replace(old,invoke(key))}
        return result
    }
}
val LocalStrings=staticCompositionLocalOf {Strings(Locale.ENGLISH,emptyMap(),emptyMap(),emptyMap())}

private fun readDictionary(context:Context,name:String):Map<String,String> = context.assets.open("i18n/$name.json").bufferedReader(Charsets.UTF_8).use {reader->
    val json=JSONObject(reader.readText())
    buildMap {json.keys().forEach {key->put(key,json.getString(key))}}
}
@Composable fun StringsProvider(language:String,customLabels:Map<String,String> = emptyMap(),content:@Composable ()->Unit) {
    val context=LocalContext.current
    val configuration=LocalConfiguration.current
    val code=AppLanguages.resolve(language,configuration.locales[0]?:Locale.getDefault())
    val fallback=remember(context) {readDictionary(context,"en")}
    val labels=remember(context) {readDictionary(context,"labels")}
    val primary=remember(context,code) {readDictionary(context,code)}
    val strings=remember(primary,fallback,labels,code,customLabels) {Strings(Locale.forLanguageTag(code),primary,fallback,labels,customLabels)}
    CompositionLocalProvider(LocalStrings provides strings,content=content)
}
