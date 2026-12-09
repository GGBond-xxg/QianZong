package com.qianzong.app.data

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

data class LedgerState(val entries: List<Entry> = emptyList(), val assets: List<Asset> = emptyList(), val settings: Settings = Settings(), val loading: Boolean = true, val error: String? = null, val categories: List<Category> = emptyList(), val refreshingAssets: Boolean = false, val assetRefreshResult: AssetRefreshResult? = null, val loans:List<Loan> = emptyList(), val loanEvents:List<LoanEvent> = emptyList())
class LedgerViewModel @JvmOverloads constructor(app: Application, databaseName: String = "qianzong.db", private val quoteFactory: (Settings) -> AssetQuotes = { QuoteClient(it) }) : AndroidViewModel(app) {
    private val store = LedgerStore(app, databaseName)
    private val mutable = MutableStateFlow(LedgerState())
    val state = mutable.asStateFlow()
    private val mutex = Mutex()
    private var editorOpen=false
    fun setEditorOpen(value:Boolean) {editorOpen=value}
    init { QuoteClient.initializeCache(app);reload() }
    fun reload() { viewModelScope.launch { runCatching { withContext(Dispatchers.IO) { refresh() } }.onFailure { mutable.value = mutable.value.copy(loading=false,error="error_read|${it.message}") } } }
    private fun refresh() {
        val entries=store.entries(); val assets=store.assets(); val settings=store.settings(); val categories=store.categories()
        mutable.update { it.copy(entries=entries,assets=assets,settings=settings,loading=false,error=null,categories=categories,loans=store.loans(),loanEvents=store.loanEvents()) }
    }
    suspend fun testQuoteService(settings:Settings):Quote {
        QuoteClient.validateAddress(settings.apiUrl)
        return quoteFactory(settings).freshFx("USD","CNY").also {
            require(!it.info.contains("quote_stale")) {"error_refresh_stale"}
        }
    }
    suspend fun maybeRefreshAssets(onOpen:Boolean) {
        val current=state.first { !it.loading }
        if(editorOpen || current.refreshingAssets || current.error!=null) return
        val last=withContext(Dispatchers.IO) {mutex.withLock {store.lastRefreshAttempt()}}
        if(AutoQuotePolicy.due(current.settings,current.assets,last,System.currentTimeMillis(),onOpen)) refreshAssets()
    }
    fun refreshAssets() {
        if (mutable.value.refreshingAssets || mutable.value.assets.isEmpty()) return
        mutable.update { it.copy(refreshingAssets=true,assetRefreshResult=null) }
        viewModelScope.launch {
            try {
                val result=withContext(Dispatchers.IO) {
                    val (assets,settings)=mutex.withLock {
                        store.markRefreshAttempt(System.currentTimeMillis())
                        store.assets() to store.settings()
                    }
                    AssetRefresher(quoteFactory(settings)).refresh(assets,settings.base) { original,updated ->
                        mutex.withLock {
                            val current=store.assets()
                            // A delayed response must not undo an edit or resurrect a deleted holding.
                            if (current.find { it.id==original.id }!=original || store.settings().base!=settings.base) false
                            else {
                                NativeCore.total(current.filterNot { it.id==updated.id }.map { it.baseAmount } + updated.baseAmount)
                                store.save(updated)
                                refresh()
                                true
                            }
                        }
                    }
                }
                mutable.update { it.copy(assetRefreshResult=result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update { it.copy(assetRefreshResult=AssetRefreshResult(failures=listOf(AssetRefreshFailure("",e.message?:"error_save_retry")))) }
            } finally {
                mutable.update { it.copy(refreshingAssets=false) }
            }
        }
    }
    suspend fun addCategory(income:Boolean,name:String):Category = withContext(Dispatchers.IO) {
        mutex.withLock {store.addCategory(income,name).also {refresh()}}
    }
    suspend fun editCategory(id:String,income:Boolean,name:String?,delete:Boolean=false)=mutate {store.editCategory(id,income,name,delete)}
    suspend fun saveTransfer(entry:Entry,targetId:String,received:String,baseRate:String,newAccounts:List<Asset> = emptyList()) {
        val snapshot=state.value
        val accounts=snapshot.assets+newAccounts
        val source=accounts.find {it.id==entry.cashAccountId}?:error("error_transfer_accounts")
        val target=accounts.find {it.id==targetId}?:error("error_transfer_accounts")
        val quotes=quoteFactory(snapshot.settings)
        val resolved=resolveCashTransfer(entry,source,target,received,snapshot.settings.base,baseRate,quotes)
        val prepared=prepareTransferAccounts(newAccounts,resolved,snapshot.settings.base,quotes)
        mutate {
            require(store.settings().base==snapshot.settings.base) {"error_refresh_changed"}
            val oldPhoto=store.entries().find {it.id==entry.id}?.photo
            store.saveEntryWithCash(resolved,prepared)
            if(!oldPhoto.isNullOrBlank() && oldPhoto!=entry.photo && oldPhoto !in retainedReceiptPhotos()) File(getApplication<Application>().filesDir,"receipts/$oldPhoto").delete()
        }
    }
    suspend fun save(entry: Entry) = mutate {
        validateTotals(entry)
        val oldPhoto = store.entries().find { it.id == entry.id }?.photo
        store.saveEntryWithCash(entry)
        if(!oldPhoto.isNullOrBlank() && oldPhoto != entry.photo && oldPhoto !in retainedReceiptPhotos()) File(getApplication<Application>().filesDir,"receipts/$oldPhoto").delete()
    }
    suspend fun save(asset: Asset) = mutate { validateAssetEdit(asset); NativeCore.total(store.assets().filterNot { it.id == asset.id }.map { it.baseAmount } + asset.baseAmount); store.save(asset) }
    suspend fun investmentQuote(asset:Asset):Quote=quoteFactory(state.value.settings)
        .price(asset.category,normalizedAssetSymbol(asset.category,asset.symbol),asset.currency,asset.metalUnit)
        .also {require(!it.info.contains("quote_stale")) {"error_refresh_stale"}}
    suspend fun investmentFx(from:String,to:String):Quote=quoteFactory(state.value.settings).fx(from,to)
        .also {require(!it.info.contains("quote_stale")) {"error_refresh_stale"}}
    suspend fun saveInvestmentEntry(entry:Entry,draft:InvestmentTradeDraft) {
        val settings=state.value.settings
        val resolved=resolveInvestmentTrade(entry,draft,settings.base,quoteFactory(settings))
        mutate {
            require(store.settings().base==settings.base) {"error_refresh_changed"}
            if(!draft.isNew) {
                val current=store.assets().find {it.id==draft.asset.id}?:error("error_trade_asset")
                require(current.kind==draft.asset.kind && current.currency==draft.asset.currency && current.category==draft.asset.category &&
                    current.symbol==draft.asset.symbol && current.metalUnit==draft.asset.metalUnit && current.quantity.isBlank()==draft.asset.quantity.isBlank()) {"error_refresh_changed"}
            }
            validateTotals(resolved.entry)
            val oldPhoto=store.entries().find {it.id==entry.id}?.photo
            store.saveEntryWithCash(resolved.entry,resolved.newAssets)
            if(!oldPhoto.isNullOrBlank() && oldPhoto!=entry.photo && oldPhoto !in retainedReceiptPhotos()) File(getApplication<Application>().filesDir,"receipts/$oldPhoto").delete()
        }
    }
    suspend fun saveAssetDraft(asset:Asset,rateText:String) {
        val settings=state.value.settings
        val resolved=resolveAssetDraft(asset,rateText,settings.base,quoteFactory(settings),allowZero=state.value.assets.any {it.id==asset.id && it.amount==0L})
        mutate {
            check(store.settings().base==settings.base) {"error_refresh_changed"}
            validateAssetEdit(resolved)
            NativeCore.total(store.assets().filterNot {it.id==resolved.id}.map {it.baseAmount}+resolved.baseAmount)
            store.save(resolved)
        }
    }
    suspend fun delete(entry: Entry) = deleteEntries(setOf(entry.id))
    suspend fun deleteEntries(ids: Set<String>) = mutate {
        val entries=store.entries()
        val retainedPhotos=(entries.filterNot {it.id in ids}.map {it.photo}+store.loans().map {it.photo}+store.loanEvents().map {it.photo}).toSet()
        store.deleteEntries(ids)
        entries.filter {it.id in ids}.map {it.photo}.distinct()
            .filter {it.isNotBlank() && it !in retainedPhotos}
            .forEach {File(getApplication<Application>().filesDir,"receipts/$it").delete()}
    }
    suspend fun delete(asset: Asset) = mutate { store.deleteAsset(asset.id) }
    private fun validateAssetEdit(asset:Asset) {
        require(asset.name.isNotBlank() && asset.currency in currencies && asset.rate>0 && (asset.amount>0 || (asset.amount==0L && (asset.kind==AssetKind.CASH || store.assets().any {it.id==asset.id && it.amount==0L})) )) {"error_asset_value"}
        if(store.entries().any {it.cashAccountId==asset.id || it.transferAccountId==asset.id} || store.loanEvents().any {it.cashAccountId==asset.id}) {
            val old=store.assets().first {it.id==asset.id}
            require(asset.kind==AssetKind.CASH && asset.currency==old.currency) {"error_cash_linked"}
        }
        if(store.entries().any {it.investmentId==asset.id}) {
            val old=store.assets().first {it.id==asset.id}
            require(asset.kind==AssetKind.INVESTMENT && asset.currency==old.currency && asset.category==old.category &&
                asset.symbol==old.symbol && asset.metalUnit==old.metalUnit && asset.quantity.isBlank()==old.quantity.isBlank()) {"error_investment_linked"}
        }
    }
    suspend fun createLoan(loan:Loan,principal:Long,cashAccountId:String="")=mutate {store.createLoan(loan,principal,cashAccountId)}
    suspend fun recordLoanEvent(event:LoanEvent,settle:Boolean=false)=mutate {
        val principal=if(settle) loanOutstanding(store.loanEvents().filter {it.loanId==event.loanId}) else event.principal
        store.recordLoanEvent(event.copy(principal=principal))
    }
    suspend fun deleteLoan(id:String)=mutate {
        val photos=(listOfNotNull(store.loans().find {it.id==id}?.photo)+store.loanEvents().filter {it.loanId==id}.map {it.photo}).toSet()
        store.deleteLoan(id)
        photos.filter {it.isNotBlank() && it !in retainedReceiptPhotos()}.forEach {File(getApplication<Application>().filesDir,"receipts/$it").delete()}
    }
    private fun retainedReceiptPhotos()=(store.entries().map {it.photo}+store.loans().map {it.photo}+store.loanEvents().map {it.photo}).toSet()
    suspend fun settings(settings: Settings) = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(settings.base in currencies) {"error_currency"}
            if(settings.base==store.settings().base) store.save(settings)
            else {
                val entries=store.entries();val assets=store.assets()
                val quotes=quoteFactory(settings)
                val rates=(entries.map {it.currency}+assets.map {it.currency}).distinct().associateWith {currency ->
                    if(currency==settings.base) "1" else quotes.fx(currency,settings.base).let {
                        require(!it.info.contains("quote_stale")) {"error_refresh_stale"};it.value
                    }
                }
                val newEntries=entries.map {entry ->
                    val (rate,amount)=NativeCore.converted(entry.amount,entry.currency,settings.base,rates.getValue(entry.currency))
                    entry.copy(rate=rate,baseAmount=amount)
                }
                val newAssets=assets.map {asset ->
                    val (rate,amount)=NativeCore.converted(asset.amount,asset.currency,settings.base,rates.getValue(asset.currency))
                    asset.copy(rate=rate,baseAmount=amount,time=System.currentTimeMillis())
                }
                totals(newEntries);NativeCore.total(newAssets.map {it.baseAmount})
                store.changeBase(settings,newEntries,newAssets)
                mutable.update {it.copy(assetRefreshResult=null)}
            }
            refresh()
        }
    }
    private fun validateTotals(entry: Entry) { val all = store.entries().filterNot { it.id == entry.id } + entry; totals(all) }
    private suspend fun mutate(action: () -> Unit) = withContext(Dispatchers.IO) { mutex.withLock { action(); refresh() } }
    suspend fun importPhoto(uri: Uri): String = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val bitmap = if(android.os.Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, uri)) { decoder, info, _ ->
                val ratio = minOf(1.0, 1600.0 / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(maxOf(1,(info.size.width*ratio).toInt()),maxOf(1,(info.size.height*ratio).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            app.contentResolver.openInputStream(uri).use { android.graphics.BitmapFactory.decodeStream(it,null,opts) }
            opts.inSampleSize = maxOf(1,maxOf(opts.outWidth,opts.outHeight)/1600); opts.inJustDecodeBounds = false
            app.contentResolver.openInputStream(uri).use { android.graphics.BitmapFactory.decodeStream(it,null,opts) } ?: error("error_photo")
        }
        val dir = File(app.filesDir,"receipts").apply { mkdirs() }
        val name = "${UUID.randomUUID()}.jpg"
        try { File(dir,name).outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG,88,it)) } } finally { bitmap.recycle() }
        name
    }
    override fun onCleared() { store.close() }
}
