package com.qianzong.app.data

import android.content.SharedPreferences
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.math.BigDecimal
import java.util.concurrent.ConcurrentHashMap

/** Only successful, non-stale rates are reusable. No credentials are persisted. */
class FxQuoteCache(private val preferences:SharedPreferences?=null,private val now:()->Long=System::currentTimeMillis) {
    companion object { const val TTL_MILLIS=30*60*1000L }
    private data class Cached(val quote:Quote,val fetchedAt:Long)
    private val values=ConcurrentHashMap<String,Cached>()
    private val locks=ConcurrentHashMap<String,Mutex>()
    private fun key(service:String,from:String,to:String)="$service:$from:$to"
    private fun valid(quote:Quote)=!quote.info.contains("quote_stale") &&
        runCatching {BigDecimal(quote.value).signum()>0}.getOrDefault(false)

    fun peek(service:String,from:String,to:String):Quote? {
        if(from==to) return Quote("1","quote_identity")
        val key=key(service,from,to)
        val cached=values[key] ?: runCatching {
            val json=JSONObject(preferences?.getString(key,null) ?: return null)
            Cached(Quote(json.getString("value"),json.getString("info")),json.getLong("time"))
        }.getOrNull()?.also {values[key]=it} ?: return null
        val age=now()-cached.fetchedAt
        return cached.quote.takeIf {age in 0 until TTL_MILLIS && valid(it)}
    }

    suspend fun get(service:String,from:String,to:String,force:Boolean=false,fetch:suspend ()->Quote):Quote {
        if(from==to) return Quote("1","quote_identity")
        val key=key(service,from,to)
        return locks.getOrPut(key) {Mutex()}.withLock {
            if(!force) peek(service,from,to)?.let {return@withLock it}
            val quote=fetch()
            require(valid(quote)) {"error_refresh_stale"}
            val time=now()
            values[key]=Cached(quote,time)
            preferences?.edit()?.putString(key,JSONObject().put("value",quote.value).put("info",quote.info).put("time",time).toString())?.apply()
            quote
        }
    }
}
