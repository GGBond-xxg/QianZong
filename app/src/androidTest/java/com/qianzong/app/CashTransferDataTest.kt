package com.qianzong.app

import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CashTransferDataTest {
    private val a=Asset(id="a",name="银行卡",category="其他资产",amount=10000,currency="CNY",rate=100000000,baseAmount=10000,kind=AssetKind.CASH)
    private val b=a.copy(id="b",name="钱包",amount=1000,baseAmount=1000)
    private fun transfer(id:String="t",amount:Long=3000,target:Asset=b,received:Long=amount)=Entry(id,false,amount,a.currency,100000000,amount,"现金划转",1,cashAccountId=a.id,transferAccountId=target.id,transferAmount=received,transferCurrency=target.currency)
    private fun withStore(block:(LedgerStore)->Unit) {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db="transfer-${System.nanoTime()}.db"
        try {LedgerStore(context,db).use {it.save(a);it.save(b);block(it)}} finally {context.deleteDatabase(db)}
    }
    @Test fun saveEditAndDeleteReverseBothSidesWithoutIncomeOrExpense()=withStore {store ->
        store.saveEntryWithCash(transfer())
        assertEquals(listOf(7000L,4000L),listOf("a","b").map {id->store.assets().first {it.id==id}.amount})
        assertEquals(Totals(0,0),totals(store.entries()))
        store.saveEntryWithCash(transfer(amount=4000))
        assertEquals(listOf(6000L,5000L),listOf("a","b").map {id->store.assets().first {it.id==id}.amount})
        store.deleteEntry("t")
        assertEquals(listOf(10000L,1000L),listOf("a","b").map {id->store.assets().first {it.id==id}.amount})
    }
    @Test fun rejectedTransfersLeaveNoPartialBalancesOrEntries()=withStore {store ->
        val before=store.assets()
        listOf(transfer(amount=10001),transfer(target=a),transfer(received=2000),transfer().copy(transferAccountId="missing"),transfer().copy(income=true)).forEach {
            assertTrue(runCatching {store.saveEntryWithCash(it)}.isFailure)
            assertEquals(before,store.assets());assertTrue(store.entries().isEmpty())
        }
        store.saveEntryWithCash(transfer())
        val after=store.assets()
        assertTrue(runCatching {store.saveEntryWithCash(transfer(amount=10001))}.isFailure)
        assertEquals(after,store.assets());assertEquals(3000L,store.entries().single().amount)
    }
    @Test fun spentIncomingFundsCannotBeDeletedAndBatchReversalIsNetted()=withStore {store ->
        store.saveEntryWithCash(transfer())
        val expense=Entry("spend",false,4000,"CNY",100000000,4000,"吃饭",2,cashAccountId="b")
        store.saveEntryWithCash(expense)
        val before=store.assets()
        assertTrue(runCatching {store.deleteEntry("t")}.isFailure)
        assertEquals(before,store.assets());assertEquals(2,store.entries().size)
        assertTrue(runCatching {store.deleteAsset("b")}.isFailure)
        store.deleteEntries(setOf("t","spend"))
        assertEquals(listOf(10000L,1000L),listOf("a","b").map {id->store.assets().first {it.id==id}.amount})
    }
    @Test fun crossCurrencyUsesReceivedAmountAndAutomaticQuotes()=runBlocking {
        val target=b.copy(currency="HKD",rate=85000000)
        var calls=0
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String):Quote {calls++;assertEquals("CNY",from);assertEquals("HKD",to);return Quote("1.2","fixture")}
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=error("no stock quote")
        }
        val automatic=resolveCashTransfer(transfer(),a,target,"","CNY","",quotes)
        assertEquals(3600L,automatic.transferAmount);assertEquals(1,calls)
        val manual=resolveCashTransfer(transfer(),a,target,"35.55","CNY","",quotes)
        assertEquals(3555L,manual.transferAmount);assertEquals(1,calls)
        withStore {store ->
            store.save(target);store.saveEntryWithCash(manual)
            assertEquals(4555L,store.assets().first {it.id=="b"}.amount)
            assertEquals("HKD",store.entries().single().transferCurrency)
            store.deleteEntry(manual.id);assertEquals(1000L,store.assets().first {it.id=="b"}.amount)
        }
    }
    @Test fun categoriesCanBeRenamedDeletedAndHistoricalIdsRemainStable()=withStore {store ->
        store.save(Entry("old",false,100,"CNY",100000000,100,"吃饭",1))
        store.editCategory("吃饭",false,"餐饮")
        assertEquals("餐饮",store.categories().first {it.id=="吃饭"}.name)
        assertEquals("吃饭",store.entries().single().category)
        store.editCategory("吃饭",false,null,delete=true)
        assertFalse(entryCategories(false,store.categories()).contains("吃饭"))
        assertTrue(entryCategories(false,store.categories(),"吃饭").contains("吃饭"))
        val custom=store.addCategory(false,"话费")
        store.editCategory(custom.id,false,"通讯费")
        val unicode=store.addCategory(false,"İ")
        assertTrue(runCatching {store.editCategory(custom.id,false,"i\u0307")}.isFailure)
        assertTrue(store.categories().any {it.id==unicode.id})
        store.editCategory(custom.id,false,null,delete=true)
        assertEquals(1,store.entries().size)
        listOf("理财买入","现金划转").forEach {id ->
            assertTrue(runCatching {store.editCategory(id,false,"改名")}.isFailure)
            assertTrue(runCatching {store.editCategory(id,false,null,delete=true)}.isFailure)
        }
        store.editCategory("理财卖出",true,"投资变现")
        store.editCategory("理财卖出",true,null,delete=true)
        assertFalse(entryCategories(true,store.categories()).contains("理财卖出"))
    }
    @Test fun versionEightMigrationPreservesHistoricalData() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db="transfer-migration-${System.nanoTime()}.db"
        try {
            LedgerStore(context,db).use {store ->
                store.save(a);store.save(Entry("old",false,100,"CNY",100000000,100,"吃饭",1))
                store.addCategory(false,"话费")
                listOf("transfer_id","transfer_amount","transfer_currency").forEach {store.writableDatabase.execSQL("ALTER TABLE entries DROP COLUMN $it")}
                store.writableDatabase.execSQL("ALTER TABLE categories DROP COLUMN deleted")
                store.writableDatabase.version=8
            }
            LedgerStore(context,db).use {store ->
                assertEquals(10,store.readableDatabase.version)
                assertFalse(store.entries().single().isTransfer)
                assertFalse(store.categories().single().deleted)
                assertEquals(10000L,store.assets().single().amount)
            }
        } finally {context.deleteDatabase(db)}
    }
}
