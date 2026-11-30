package com.qianzong.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

data class Quote(val value:String,val info:String,val market:String="")

/** Requests are explicit, read-only, and never upload ledger entries or holdings. */
class QuoteClient(private val settings:Settings) : AssetQuotes {
    companion object {
        private val requestLimiter=QuoteRequestLimiter()
        @Volatile private var fxCache=FxQuoteCache()
        @Volatile private var cacheInitialized=false
        @Synchronized fun initializeCache(context:android.content.Context) {
            if(!cacheInitialized) {
                fxCache=FxQuoteCache(context.applicationContext.getSharedPreferences("fx-quotes",android.content.Context.MODE_PRIVATE))
                cacheInitialized=true
            }
        }
        fun cachedFx(settings:Settings,from:String,to:String):Quote?=fxCache.peek(settings.quoteServiceIdentity,from,to)
        fun validateAddress(address:String):String {
            val uri=runCatching {URI(address.trim().trimEnd('/'))}.getOrNull()
            require(uri!=null && uri.scheme=="https" && !uri.host.isNullOrBlank() && uri.rawUserInfo==null && uri.rawQuery==null && uri.rawFragment==null) {"error_service_url"}
            return uri.toString()
        }
        fun parse(json:JSONObject,crypto:Boolean=false):Quote {
            require(json.optBoolean("ok")) {"error_quote_missing"}
            val item=if(crypto) json.optJSONArray("items")?.optJSONObject(0)?:error("error_coin_missing") else json
            val raw=if(item.has("rate")) item.getString("rate") else item.getString("price")
            val number=runCatching {BigDecimal(raw).setScale(8,RoundingMode.HALF_UP)}.getOrNull()
            require(number!=null && number.signum()>0 && number.precision()<=24) {"error_quote_invalid"}
            val source=json.optString("provider","quote_service")
            val date=item.optString("updatedAt",json.optString("updatedAt","quote_unknown_time"))
            val stale=if(json.optBoolean("stale")) "quote_stale" else if(json.optBoolean("cached")) "quote_cached" else ""
            // Pages returns exchange metadata in raw; keep older proxy formats compatible.
            val market=listOfNotNull(item.optJSONObject("identity"),item.optJSONObject("meta"),item.optJSONObject("raw"),item)
                .firstNotNullOfOrNull {metadata ->
                    metadata.optString("exchange").takeUnless {it.isBlank()||it=="null"}
                        ?:metadata.optString("mic_code").takeUnless {it.isBlank()||it=="null"}
                }?:""
            return Quote(number.stripTrailingZeros().toPlainString(),"$source · $date$stale",market.take(80))
        }
    }
    private suspend fun get(path:String,params:Map<String,String>):JSONObject=withContext(Dispatchers.IO) {
        val base=validateAddress(settings.apiUrl)
        require(settings.apiToken.isNotBlank()) {"error_token_missing"}
        require(!settings.apiToken.contains('\n')&&!settings.apiToken.contains('\r')) {"error_token_format"}
        // Shared by editors, refresh and currency conversion. Requests within the local
        // eight-per-minute budget need no artificial gap; the proxy may use other weights.
        requestLimiter.acquire()
        val query=params.entries.joinToString("&") {"${URLEncoder.encode(it.key,"UTF-8")}=${URLEncoder.encode(it.value,"UTF-8")}"}
        val connection=URI("$base/api/$path?$query").toURL().openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout=10_000;connection.readTimeout=15_000
            connection.instanceFollowRedirects=false
            connection.setRequestProperty("x-api-token",settings.apiToken.trim())
            connection.setRequestProperty("Accept","application/json")
            val code=connection.responseCode
            if(code==429) requestLimiter.limited()
            check(code in 200..299) {when(code) {401,403->"error_token_rejected";429->"error_rate_limit";in 300..399->"error_redirect";else->"error_http|${code}"}}
            val bytes=connection.inputStream.use {input->
                val output=java.io.ByteArrayOutputStream()
                val buffer=ByteArray(8192)
                while(output.size()<=524288) {val count=input.read(buffer);if(count<0) break;output.write(buffer,0,count)}
                output.toByteArray()
            }
            check(bytes.size<=524288) {"error_response_size"}
            JSONObject(bytes.toString(Charsets.UTF_8))
        } catch(e:java.io.IOException) {
            throw IllegalStateException("error_network")
        } finally {connection.disconnect()}
    }
    override suspend fun fx(from:String,to:String):Quote=fetchFx(from,to,false)
    override suspend fun freshFx(from:String,to:String):Quote=fetchFx(from,to,true)
    private suspend fun fetchFx(from:String,to:String,force:Boolean):Quote=fxCache.get(settings.quoteServiceIdentity,from,to,force) {
        parse(get("fx",mapOf("base" to from,"quote" to to,"amount" to "1")))
    }
    override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {
        val code=symbol.trim()
        require(code.isNotEmpty() && code.length<=80) {"error_symbol"}
        return when(category) {
            "美股"->parse(get("stock",mapOf("symbol" to code.uppercase(),"quote" to currency)))
            "A股"->parse(get("cn-stock",mapOf("symbol" to code.uppercase(),"quote" to currency)))
            "虚拟货币"->parse(get("crypto",mapOf("ids" to when(code.lowercase()) {"btc"->"bitcoin";"eth"->"ethereum";"sol"->"solana";else->code.lowercase()},"quote" to currency)),crypto=true)
            "贵金属"->parse(get("metal",mapOf("symbol" to code.uppercase(),"unit" to unit,"quote" to currency)))
            "外汇"->fx(code.uppercase(),currency)
            else->error("error_manual_asset")
        }
    }
}
