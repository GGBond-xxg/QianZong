package com.qianzong.app

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class TransferAccountCreationTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app=instrumentation.targetContext.applicationContext as Application
    private fun account(id:String,currency:String="CNY",amount:Long=0)=Asset(id=id,name=id,category="其他资产",kind=AssetKind.CASH,
        currency=currency,amount=amount,rate=0,baseAmount=0)
    private suspend fun fixture(block:suspend (LedgerViewModel)->Unit) {
        val db="transfer-create-${System.nanoTime()}.db"
        LedgerStore(app,db).use {it.save(it.settings().copy(base="CNY",refreshOnOpen=false))}
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String)=Quote(if(from=="HKD") "0.85" else "1.2","fixture")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=error("Unexpected stock quote")
        }
        val vm=LedgerViewModel(app,db) {quotes};val owner=ViewModelStore().apply {put("vm",vm)}
        try {withTimeout(5000) {vm.state.first {!it.loading}};block(vm)}
        finally {instrumentation.runOnMainSync {owner.clear()};app.deleteDatabase(db)}
    }
    private fun entry(source:String,amount:Long=3000)=Entry(id="transfer",income=false,amount=amount,currency="CNY",rate=0,baseAmount=0,
        category="现金划转",time=1,cashAccountId=source)
    @Test fun bothNewAccountsSaveEditDeleteAndCrossCurrencyValuations()=runBlocking {fixture {vm->
        vm.saveTransfer(entry("a"),"b","","",listOf(account("a",amount=10000),account("b","HKD",1000)))
        fun balance(id:String)=vm.state.value.assets.first {it.id==id}.amount
        assertEquals(7000L,balance("a"));assertEquals(4600L,balance("b"))
        assertEquals(3910L,vm.state.value.assets.first {it.id=="b"}.baseAmount)
        assertEquals(Totals(0,0),totals(vm.state.value.entries))
        vm.saveTransfer(entry("a",2000),"b","25","1")
        assertEquals(8000L,balance("a"));assertEquals(3500L,balance("b"))
        vm.delete(vm.state.value.entries.single())
        assertEquals(10000L,balance("a"));assertEquals(1000L,balance("b"))
    }}
    @Test fun existingSourceNewTargetAndNewSourceExistingTarget()=runBlocking {fixture {vm->
        vm.save(account("existing",amount=10000).copy(rate=100000000,baseAmount=10000))
        vm.saveTransfer(entry("existing"),"newTarget","","",listOf(account("newTarget")))
        assertEquals(3000L,vm.state.value.assets.first {it.id=="newTarget"}.amount)
        vm.delete(vm.state.value.entries.single())
        vm.saveTransfer(entry("newSource"),"existing","","",listOf(account("newSource",amount=5000)))
        assertEquals(2000L,vm.state.value.assets.first {it.id=="newSource"}.amount)
        assertEquals(13000L,vm.state.value.assets.first {it.id=="existing"}.amount)
    }}
    @Test fun insufficientBalanceInvalidAccountAndDuplicateIdLeaveNoOrphans()=runBlocking {fixture {vm->
        val source=account("a",amount=1000);val target=account("b")
        for(drafts in listOf(listOf(source,target),listOf(source.copy(amount=10000),target.copy(name="")),
            listOf(source.copy(amount=10000),target,target),listOf(source.copy(amount=10000),target.copy(kind=AssetKind.INVESTMENT)))) {
            assertTrue(runCatching {vm.saveTransfer(entry("a"),"b","","",drafts)}.isFailure)
            assertTrue(vm.state.value.assets.isEmpty());assertTrue(vm.state.value.entries.isEmpty())
        }
        // A later valid save proves the failed database transaction left no hidden rows.
        vm.saveTransfer(entry("a"),"b","","",listOf(source.copy(amount=10000),target))
        assertEquals(2,vm.state.value.assets.size)
    }}
}
