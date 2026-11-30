package com.qianzong.app

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class InvestmentTradeDataTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app=instrumentation.targetContext.applicationContext as Application
    private val quotes=object:AssetQuotes {
        override suspend fun price(category:String,symbol:String,currency:String,unit:String)=Quote("10","fixture","NASDAQ")
        override suspend fun fx(from:String,to:String)=Quote(if(from=="USD") "7" else "0.14285714","fixture")
    }
    private fun cash(id:String="cash",amount:Long=100000)=Asset(id=id,name=id,category="其他资产",amount=amount,currency="CNY",rate=100000000,baseAmount=amount,kind=AssetKind.CASH)
    private fun stock()=Asset(id="stock",name="VXUS",symbol="VXUS",category="美股",amount=0,currency="USD",rate=700000000,baseAmount=0,quantity="0")
    private fun entry(id:String,income:Boolean=false,cashId:String="cash")=Entry(id=id,income=income,amount=0,currency="CNY",rate=0,baseAmount=0,category=if(income) "理财卖出" else "理财买入",time=System.currentTimeMillis(),cashAccountId=cashId)
    private suspend fun fixture(block:suspend (LedgerViewModel,String)->Unit) {
        val db="investment-${System.nanoTime()}.db"
        val vm=LedgerViewModel(app,db) {quotes};val owner=ViewModelStore().apply {put("vm",vm)}
        try {withTimeout(5000) {vm.state.first {!it.loading}};block(vm,db)}
        finally {instrumentation.runOnMainSync {owner.clear()};app.deleteDatabase(db)}
    }
    private suspend fun rejected(block:suspend ()->Unit) {try {block();fail("Expected rejection")} catch(e:IllegalArgumentException) {assertTrue(e.message.orEmpty().startsWith("error_"))}}
    @Test fun newBuySellToNewCashEditAndBatchUndoAreAtomic()=runBlocking {fixture {vm,db ->
        vm.save(cash())
        vm.saveInvestmentEntry(entry("buy"),InvestmentTradeDraft(stock(),true,"2","",""))
        var asset=vm.state.value.assets.first {it.id=="stock"}
        assertEquals("2.00000000",asset.quantity);assertEquals(2000L,asset.amount)
        assertEquals(86000L,vm.state.value.assets.first {it.id=="cash"}.amount)
        assertEquals(14000L,vm.state.value.entries.single().amount)
        vm.saveInvestmentEntry(entry("sell",true,"proceeds"),InvestmentTradeDraft(asset,false,"0.5","12","",newCash=cash("proceeds",0)))
        assertEquals(4200L,vm.state.value.assets.first {it.id=="proceeds"}.amount)
        asset=vm.state.value.assets.first {it.id=="stock"}
        assertEquals("1.50000000",asset.quantity);assertEquals(1500L,asset.amount)
        vm.saveInvestmentEntry(entry("buy"),InvestmentTradeDraft(asset,false,"3","10",""))
        assertEquals(79000L,vm.state.value.assets.first {it.id=="cash"}.amount)
        assertEquals("2.50000000",vm.state.value.assets.first {it.id=="stock"}.quantity)
        LedgerStore(app,db).use {assertEquals("stock",it.entries().first {e->e.id=="buy"}.investmentId)}
        vm.deleteEntries(setOf("buy","sell"))
        assertTrue(vm.state.value.entries.isEmpty())
        assertEquals(100000L,vm.state.value.assets.first {it.id=="cash"}.amount)
        assertEquals(0L,vm.state.value.assets.first {it.id=="stock"}.amount)
        assertEquals(0L,vm.state.value.assets.first {it.id=="proceeds"}.amount)
        val closed=vm.state.value.assets.first {it.id=="stock"}
        vm.saveAssetDraft(closed.copy(note="closed position"),"7")
        assertEquals(0L,vm.state.value.assets.first {it.id=="stock"}.amount)
        val noQuotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String):Quote=error("Closed position fetched FX")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote=error("Closed position fetched quote")
        }
        assertEquals(1,AssetRefresher(noQuotes).refresh(listOf(closed),"CNY") {_,_->true}.skipped)
    }}
    @Test fun directValueTradingOversellAndUnlinkedCashWork()=runBlocking {fixture {vm,_ ->
        val original=Asset(id="gold",name="支付宝进阶黄金",category="其他资产",currency="CNY",amount=50000,rate=100000000,baseAmount=50000)
        vm.save(original);vm.save(cash())
        vm.saveInvestmentEntry(entry("buy",cashId=""),InvestmentTradeDraft(original,false,"","","100"))
        assertEquals(60000L,vm.state.value.assets.first {it.id=="gold"}.amount)
        assertEquals(100000L,vm.state.value.assets.first {it.id=="cash"}.amount)
        rejected {vm.saveInvestmentEntry(entry("oversell",true),InvestmentTradeDraft(original,false,"","","601"))}
        assertEquals(1,vm.state.value.entries.size)
        assertEquals(100000L,vm.state.value.assets.first {it.id=="cash"}.amount)
        vm.saveInvestmentEntry(entry("sell",true),InvestmentTradeDraft(original,false,"","","600"))
        assertEquals(0L,vm.state.value.assets.first {it.id=="gold"}.amount)
        assertEquals(160000L,vm.state.value.assets.first {it.id=="cash"}.amount)
        rejected {vm.delete(original)}
        vm.deleteEntries(setOf("buy","sell"))
        assertEquals(50000L,vm.state.value.assets.first {it.id=="gold"}.amount)
    }}
    @Test fun failedSavesRollBackNewAssetsAndCash()=runBlocking {fixture {vm,db ->
        rejected {vm.saveInvestmentEntry(entry("buy",cashId="new"),InvestmentTradeDraft(stock(),true,"2","10","",newCash=cash("new",0)))}
        LedgerStore(app,db).use {assertTrue(it.assets().isEmpty());assertTrue(it.entries().isEmpty())}
        vm.save(cash())
        LedgerStore(app,db).use {it.writableDatabase.execSQL("CREATE TRIGGER reject_trade BEFORE INSERT ON entries BEGIN SELECT RAISE(ABORT,'failure'); END")}
        try {vm.saveInvestmentEntry(entry("buy"),InvestmentTradeDraft(stock(),true,"2","10",""));fail()} catch(_:android.database.sqlite.SQLiteException) {}
        LedgerStore(app,db).use {assertEquals(1,it.assets().size);assertEquals(100000L,it.assets().single().amount);assertTrue(it.entries().isEmpty())}
    }}
    @Test fun editsAndDeletesCannotInvalidateLaterSalesAndBaseChangeDoesNotReplay()=runBlocking {fixture {vm,_ ->
        vm.save(cash())
        vm.saveInvestmentEntry(entry("buy"),InvestmentTradeDraft(stock(),true,"2","10",""))
        var asset=vm.state.value.assets.first {it.id=="stock"}
        vm.saveInvestmentEntry(entry("sell",true),InvestmentTradeDraft(asset,false,"1.5","10",""))
        rejected {vm.deleteEntries(setOf("buy"))}
        rejected {vm.saveInvestmentEntry(entry("buy"),InvestmentTradeDraft(asset,false,"1","10",""))}
        rejected {vm.save(asset.copy(symbol="QQQ"))}
        vm.settings(vm.state.value.settings.copy(base="USD"))
        assertEquals("0.50000000",vm.state.value.assets.first {it.id=="stock"}.quantity)
        assertEquals(96500L,vm.state.value.assets.first {it.id=="cash"}.amount)
        asset=vm.state.value.assets.first {it.id=="stock"}
        vm.saveInvestmentEntry(entry("sell",true),InvestmentTradeDraft(asset,false,"1","10","",settlementRate="7",baseRate="0.14285714"))
        assertEquals("1.00000000",vm.state.value.assets.first {it.id=="stock"}.quantity)
        assertEquals(93000L,vm.state.value.assets.first {it.id=="cash"}.amount)
    }}
    @Test fun suppliedRatesAndPricesAllowOfflineNewTrade()=runBlocking {
        val offline=object:AssetQuotes {
            override suspend fun fx(from:String,to:String):Quote=error("Unexpected network call")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote=error("Unexpected network call")
        }
        val result=resolveInvestmentTrade(entry("buy"),InvestmentTradeDraft(stock(),true,"0.25","8","",settlementRate="7"),"CNY",offline)
        assertEquals(1400L,result.entry.amount);assertEquals(700000000L,result.newAssets.single().rate)
    }
    @Test fun versionSevenEntriesMigrateWithoutChangingMoney() {
        val name="investment-migrate-${System.nanoTime()}.db"
        val file=app.getDatabasePath(name)
        SQLiteDatabase.openOrCreateDatabase(file,null).use {db ->
            db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY,income INTEGER,amount INTEGER,currency TEXT,rate INTEGER,base_amount INTEGER,category TEXT,time INTEGER,note TEXT,photo TEXT,cash_id TEXT)")
            db.execSQL("CREATE TABLE categories(id TEXT PRIMARY KEY,income INTEGER NOT NULL,name TEXT NOT NULL,normalized_name TEXT NOT NULL,UNIQUE(income,normalized_name))")
            db.execSQL("INSERT INTO entries VALUES('old',0,1234,'CNY',100000000,1234,'吃饭',1,'kept','','')")
            db.version=7
        }
        try {LedgerStore(app,name).use {store ->
            val entry=store.entries().single();assertEquals(1234L,entry.amount);assertEquals("kept",entry.note)
            assertEquals("",entry.investmentId);assertEquals(0L,entry.investmentAmount);assertEquals(9,store.readableDatabase.version)
        }} finally {app.deleteDatabase(name)}
    }
}
