package com.qianzong.app

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class LoanDetailsDataTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app=instrumentation.targetContext.applicationContext as Application
    private fun cash(id:String="cash",amount:Long=100000,currency:String="CNY")=Asset(id=id,name=id,kind=AssetKind.CASH,category="其他资产",amount=amount,currency=currency,rate=100000000,baseAmount=amount)
    private suspend fun fixture(block:suspend (LedgerViewModel,String)->Unit) {
        val db="loan-details-${System.nanoTime()}.db"
        val vm=LedgerViewModel(app,db);val owner=ViewModelStore().apply {put("vm",vm)}
        try {withTimeout(5000) {vm.state.first {!it.loading}};block(vm,db)}
        finally {instrumentation.runOnMainSync {owner.clear()};app.deleteDatabase(db)}
    }
    private suspend fun rejected(block:suspend ()->Unit) {try {block();fail("Expected rejection")} catch(_:IllegalArgumentException) {}}

    @Test fun bothLoanDirectionsMovePrincipalAndInterestAndDeleteRestoresBalances()=runBlocking {fixture {vm,db->
        vm.save(cash());vm.save(cash("other",50000))
        listOf(true,false).forEach {borrowed->
            val loan=Loan(name="loan",borrowed=borrowed,currency="CNY",time=1,note="original note")
            val direction=if(borrowed) 1 else -1
            vm.createLoan(loan,10000,"cash")
            assertEquals(100000L+direction*10000L,vm.state.value.assets.first {it.id=="cash"}.amount)
            vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=false,principal=2000,time=2,note="append note",cashAccountId="cash"))
            vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=3000,interest=100,time=3,note="repay note",cashAccountId="other"))
            assertEquals(50000L-direction*3100L,vm.state.value.assets.first {it.id=="other"}.amount)
            vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=1,interest=200,time=4,cashAccountId="cash"),settle=true)
            assertEquals(0L,loanOutstanding(vm.state.value.loanEvents))
            assertEquals(100000L+direction*2800L,vm.state.value.assets.first {it.id=="cash"}.amount)
            assertTrue(vm.state.value.entries.isEmpty())
            LedgerStore(app,db).use {
                assertEquals("original note",it.loans().single().note)
                assertEquals("append note",it.loanEvents().first {e->!e.repayment&&e.time==2L}.note)
                assertEquals("other",it.loanEvents().first {e->e.time==3L}.cashAccountId)
            }
            vm.deleteLoan(loan.id)
            assertEquals(100000L,vm.state.value.assets.first {it.id=="cash"}.amount)
            assertEquals(50000L,vm.state.value.assets.first {it.id=="other"}.amount)
        }
    }}

    @Test fun failedWritesAndAccountChangesCannotCorruptBalances()=runBlocking {fixture {vm,db->
        vm.save(cash(amount=1000));vm.save(cash("usd",1000,"USD"))
        val loan=Loan(name="lent",borrowed=false,currency="CNY",time=1)
        rejected {vm.createLoan(loan,1001,"cash")}
        assertTrue(vm.state.value.loans.isEmpty())
        rejected {vm.createLoan(loan,100,"usd")}
        assertTrue(vm.state.value.loanEvents.isEmpty())
        vm.createLoan(loan,500,"cash")
        rejected {vm.delete(vm.state.value.assets.first {it.id=="cash"})}
        rejected {vm.save(vm.state.value.assets.first {it.id=="cash"}.copy(currency="USD"))}
        rejected {vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=501,cashAccountId="cash"))}
        LedgerStore(app,db).use {it.writableDatabase.execSQL("CREATE TRIGGER reject_loan_event BEFORE INSERT ON loan_events BEGIN SELECT RAISE(ABORT,'failure'); END")}
        try {vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=true,principal=100,cashAccountId="cash"));fail()} catch(_:android.database.sqlite.SQLiteException) {}
        LedgerStore(app,db).use {assertEquals(500L,it.assets().first {a->a.id=="cash"}.amount);assertEquals(1,it.loanEvents().size)}
    }}

    @Test fun blockedDeletionPreservesRecordsAndReceipts()=runBlocking {fixture {vm,_->
        val photo="loan-test-${UUID.randomUUID()}.jpg";val file=File(app.filesDir,"receipts/$photo").apply {parentFile!!.mkdirs();writeBytes(byteArrayOf(1))}
        try {
            vm.save(cash(amount=1000))
            val loan=Loan(name="borrowed",currency="CNY",photo=photo)
            vm.createLoan(loan,500,"cash")
            vm.save(Entry(income=false,amount=1200,currency="CNY",rate=100000000,baseAmount=1200,category="吃饭",time=loan.time,cashAccountId="cash",photo=photo))
            rejected {vm.deleteLoan(loan.id)}
            assertEquals(300L,vm.state.value.assets.single().amount);assertEquals(1,vm.state.value.loans.size);assertTrue(file.exists())
            vm.deleteEntries(vm.state.value.entries.map {it.id}.toSet())
            assertTrue("Loan event still references the receipt",file.exists())
            vm.deleteLoan(loan.id)
            assertFalse(file.exists());assertEquals(1000L,vm.state.value.assets.single().amount)
        } finally {file.delete()}
    }}

    @Test fun versionNineMigrationPreservesEvidenceAndNeverReplaysCash() {
        val db="loan-v9-${System.nanoTime()}.db"
        try {
            LedgerStore(app,db).use {store->
                store.save(cash())
                store.createLoan(Loan(name="legacy",currency="CNY",time=1,photo="legacy.jpg"),10000)
                store.writableDatabase.execSQL("ALTER TABLE loans DROP COLUMN note")
                listOf("note","photo","cash_id").forEach {store.writableDatabase.execSQL("ALTER TABLE loan_events DROP COLUMN $it")}
                store.writableDatabase.version=9
            }
            repeat(2) {LedgerStore(app,db).use {store->
                assertEquals(10,store.readableDatabase.version)
                assertEquals("legacy.jpg",store.loans().single().photo)
                assertEquals("",store.loans().single().note)
                assertEquals("",store.loanEvents().single().cashAccountId)
                assertEquals(100000L,store.assets().single().amount)
            }}
        } finally {app.deleteDatabase(db)}
    }
}
