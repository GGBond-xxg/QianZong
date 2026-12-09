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

class CashLoanDataTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app=instrumentation.targetContext.applicationContext as Application
    private fun cash(id:String,amount:Long=10000,currency:String="CNY")=Asset(id=id,name=id,category="其他资产",amount=amount,currency=currency,rate=100000000,baseAmount=amount,kind=AssetKind.CASH)
    private fun entry(id:String,amount:Long=1000,income:Boolean=false,account:String="a")=Entry(id=id,income=income,amount=amount,currency="CNY",rate=100000000,baseAmount=amount,category="吃饭",time=1,cashAccountId=account)
    private suspend fun fixture(block:suspend (LedgerViewModel,String)->Unit) {
        val db="cash-data-${System.nanoTime()}.db"
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String)=Quote("0.14","fixture")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=error("Cash must not fetch market prices")
        }
        val vm=LedgerViewModel(app,db) {quotes};val owner=ViewModelStore().apply {put("vm",vm)}
        try {withTimeout(5000) {vm.state.first {!it.loading}};block(vm,db)}
        finally {instrumentation.runOnMainSync {owner.clear()};app.deleteDatabase(db)}
    }
    private suspend fun rejected(block:suspend ()->Unit) {try {block();fail("Expected rejection")} catch(e:IllegalArgumentException) {assertTrue(e.message.orEmpty().startsWith("error_"))}}

    @Test fun editsMovesUnlinkingAndBatchDeleteApplyOnlyTheirCashDelta()=runBlocking {fixture {vm,db ->
        vm.save(cash("a"));vm.save(cash("b"))
        vm.save(entry("spend"));assertEquals(9000L,vm.state.value.assets.first {it.id=="a"}.amount)
        vm.save(entry("spend",2500));assertEquals(7500L,vm.state.value.assets.first {it.id=="a"}.amount)
        vm.save(entry("spend",2500,account="b"))
        assertEquals(10000L,vm.state.value.assets.first {it.id=="a"}.amount)
        assertEquals(7500L,vm.state.value.assets.first {it.id=="b"}.amount)
        vm.save(entry("spend",2500,income=true,account="b"))
        assertEquals(12500L,vm.state.value.assets.first {it.id=="b"}.amount)
        vm.save(entry("spend",2500,income=true,account=""))
        assertEquals(10000L,vm.state.value.assets.first {it.id=="b"}.amount)
        vm.save(entry("one",800));vm.save(entry("two",1500));vm.save(entry("income",500,true))
        vm.deleteEntries(setOf("one","two","income"))
        assertEquals(10000L,vm.state.value.assets.first {it.id=="a"}.amount)
        LedgerStore(app,db).use {assertEquals(listOf("spend"),it.entries().map {e->e.id});assertTrue(it.assets().all {a->a.amount==10000L})}
    }}
    @Test fun insufficientBalanceMismatchedCurrencyAndLinkedDeletionLeaveStateIntact()=runBlocking {fixture {vm,db ->
        vm.save(cash("a",1000));vm.save(entry("spend",1000))
        assertEquals(0L,vm.state.value.assets.single().amount)
        rejected {vm.save(entry("over",1))};assertEquals(1,vm.state.value.entries.size)
        rejected {vm.save(entry("wrong",1).copy(currency="USD"))}
        rejected {vm.delete(vm.state.value.assets.single())}
        rejected {vm.save(vm.state.value.assets.single().copy(currency="USD"))}
        vm.save(entry("income",1000,true));vm.save(entry("next",1000))
        rejected {vm.deleteEntries(setOf("income"))}
        LedgerStore(app,db).use {assertEquals(3,it.entries().size);assertEquals(0L,it.assets().single().amount)}
    }}
    @Test fun databaseFailureRollsBackCashAndBaseChangeDoesNotReplayEntries()=runBlocking {fixture {vm,db ->
        vm.save(cash("a"));vm.save(entry("one"));vm.save(entry("two"))
        LedgerStore(app,db).use {it.writableDatabase.execSQL("CREATE TRIGGER reject_delete BEFORE DELETE ON entries WHEN OLD.id='two' BEGIN SELECT RAISE(ABORT,'failure'); END")}
        try {vm.deleteEntries(linkedSetOf("one","two"));fail()} catch(_:android.database.sqlite.SQLiteException) {}
        LedgerStore(app,db).use {assertEquals(8000L,it.assets().single().amount);assertEquals(2,it.entries().size)}
        vm.settings(vm.state.value.settings.copy(base="USD"))
        assertEquals(8000L,vm.state.value.assets.single().amount)
        assertEquals(1120L,vm.state.value.assets.single().baseAmount)
        vm.save(entry("one",2000).copy(rate=14000000,baseAmount=280))
        assertEquals(7000L,vm.state.value.assets.single().amount)
        assertEquals(980L,vm.state.value.assets.single().baseAmount)
    }}
    @Test fun loansAppendRepayInterestSettleAndReopenWithoutTouchingCash()=runBlocking {fixture {vm,db ->
        vm.save(cash("a"))
        val loan=Loan(id="loan",name="测试借款",currency="USD",time=1)
        vm.createLoan(loan,10000)
        vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=false,principal=5000,time=2))
        vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=3000,interest=100,time=3))
        assertEquals(12000L,loanOutstanding(vm.state.value.loanEvents))
        rejected {vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=12001))}
        rejected {vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=100,time=0))}
        vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=1,interest=200,time=4),settle=true)
        assertEquals(0L,loanOutstanding(vm.state.value.loanEvents))
        assertEquals(300L,vm.state.value.loanEvents.sumOf {it.interest})
        assertEquals(10000L,vm.state.value.assets.single().amount);assertTrue(vm.state.value.entries.isEmpty())
        vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=false,principal=500,time=5))
        LedgerStore(app,db).use {assertEquals(500L,loanOutstanding(it.loanEvents()));assertEquals(loan,it.loans().single())}
        vm.deleteLoan(loan.id);assertTrue(vm.state.value.loans.isEmpty());assertTrue(vm.state.value.loanEvents.isEmpty())
    }}
    @Test fun versionFiveMigrationPreservesExistingAssetsAndEntries() {
        val source="schema-${System.nanoTime()}.db";val target="migration-five-${System.nanoTime()}.db"
        try {
            val schemas=LedgerStore(app,source).use {store->
                store.writableDatabase.rawQuery("SELECT name,sql FROM sqlite_master WHERE type='table' AND name IN ('entries','assets','settings','categories','refresh_state')",null).use {c->buildList {while(c.moveToNext()) add(c.getString(0) to c.getString(1))}}
            }
            SQLiteDatabase.openOrCreateDatabase(app.getDatabasePath(target),null).use {db->
                schemas.forEach {(_,sql)->db.execSQL(sql.replace(", cash_id TEXT NOT NULL DEFAULT ''","").replace(", kind TEXT NOT NULL DEFAULT 'INVESTMENT'","").replace("amount>=0","amount>0"))}
                db.execSQL("INSERT INTO settings(id,style,appearance,base,blur,effects) VALUES(1,'MATERIAL','深色','CNY',12,1)")
                db.execSQL("INSERT INTO entries(id,income,amount,currency,rate,base_amount,category,time,note,photo) VALUES('old',0,100,'CNY',100000000,100,'吃饭',1,'','')")
                db.execSQL("INSERT INTO assets(id,name,category,amount,currency,rate,base_amount,quantity,unit_price,note,time) VALUES('old-asset','VXUS','美股',100,'USD',700000000,700,'1','1','',1)")
                db.version=5
            }
            LedgerStore(app,target).use {store ->
                assertEquals(10,store.writableDatabase.version)
                assertEquals("",store.entries().single().cashAccountId)
                assertEquals(AssetKind.INVESTMENT,store.assets().single().kind)
                assertEquals(100L,store.assets().single().amount)
                store.save(cash("zero",0));assertEquals(0L,store.assets().first {it.id=="zero"}.amount)
                assertTrue(store.loans().isEmpty())
            }
        } finally {app.deleteDatabase(source);app.deleteDatabase(target)}
    }
}
