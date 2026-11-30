package com.qianzong.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerIntegrationTest {
    @Test fun jniAndPersistentLedgerRoundTrip() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val dbName="integration-${System.nanoTime()}.db"
        val usd=NativeCore.amount("100.25",2)
        val(fx,cny)=NativeCore.converted(usd,"USD","CNY","7.2")
        assertEquals(72180L,cny)
        val entry=Entry(id="test",income=true,amount=usd,currency="USD",rate=fx,baseAmount=cny,category="工资",time=1795400000000,note="跨币种测试",photo="receipt.jpg")
        try {
            LedgerStore(context,dbName).use { db ->
                db.save(entry)
                db.save(Entry(id="expense",income=false,amount=2000,currency="JPY",rate=4800000,baseAmount=9600,category="购物",time=entry.time))
                assertEquals(62580L,totals(db.entries()).balance)
                assertThrows(IllegalStateException::class.java) {db.save(Settings(base="USD"))}
            }
            LedgerStore(context,dbName).use {db->
                assertEquals(entry,db.entries().first {it.id=="test"})
                db.save(entry.copy(note="已修改")); assertEquals(2,db.entries().size)
                db.deleteEntry("expense"); assertEquals(cny,totals(db.entries()).balance)
                db.save(Asset(id="asset",name="BTC",category="虚拟货币",amount=650000,currency="USD",rate=fx,baseAmount=4680000,quantity="0.1",unitPrice="65000.00"))
                assertEquals(4680000L,db.assets().single().baseAmount)
                db.deleteAsset("asset");assertTrue(db.assets().isEmpty())
            }
        } finally {context.deleteDatabase(dbName)}
    }
}
