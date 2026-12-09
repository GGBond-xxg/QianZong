package com.qianzong.app

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class QuoteIntegrationTest {
    @Test fun versionSixUpgradePreservesRecordsAndRequiresConnectionVerification() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="migration-v6-${System.nanoTime()}.db"
        try {
            LedgerStore(context,name).use {store ->
                store.save(Entry(id="old",income=true,amount=100,currency="CNY",rate=100000000,baseAmount=100,category="工资",time=1))
                store.save(store.settings().copy(refreshMinutes=60,refreshOnOpen=false))
                store.writableDatabase.execSQL("ALTER TABLE settings DROP COLUMN quote_verification")
                store.writableDatabase.version=6
            }
            LedgerStore(context,name).use {store ->
                assertEquals(10,store.readableDatabase.version)
                assertEquals(100L,store.entries().single().amount)
                assertEquals(60,store.settings().refreshMinutes)
                assertFalse(store.settings().refreshOnOpen)
                assertFalse(store.settings().quoteServiceVerified)
                val settings=store.settings()
                store.save(settings.copy(quoteVerification=settings.quoteServiceIdentity))
            }
            LedgerStore(context,name).use {store ->
                assertTrue(store.settings().quoteServiceVerified)
                store.save(store.settings().copy(apiToken="changed-fixture"))
                assertFalse(store.settings().quoteServiceVerified)
                assertEquals("",store.settings().quoteVerification)
            }
        } finally {context.deleteDatabase(name)}
    }

    @Test fun quoteParsingPreservesPrecisionAndFlagsStaleData() {
        val stock=QuoteClient.parse(JSONObject("""{"ok":true,"price":342.67999,"provider":"fixture","updatedAt":"2026-11-20","stale":true}"""))
        assertEquals("342.67999",stock.value)
        assertTrue(stock.info.contains("quote_stale"))
        val crypto=QuoteClient.parse(JSONObject("""{"ok":true,"items":[{"price":0.00001234567,"updatedAt":"2026-11-23"}]}"""),true)
        assertEquals("0.00001235",crypto.value)
        assertEquals("6.6697",QuoteClient.parse(JSONObject("""{"ok":true,"rate":6.6697}""")).value)
        assertEquals("NASDAQ",QuoteClient.parse(JSONObject("""{"ok":true,"price":80,"identity":{"exchange":"NASDAQ"}}""")).market)
        val pages=QuoteClient.parse(JSONObject("""{"ok":true,"symbol":"VXUS","quote":"USD","price":78.24,"sourceCurrency":"USD","sourcePrice":78.24,"provider":"Twelve Data/quote + identity","cached":true,"stale":false,"updatedAt":"2026-11-23","raw":{"name":"Vanguard Total International Stock ETF","exchange":"NASDAQ","currency":"USD","close":"78.24"}}"""))
        assertEquals("78.24",pages.value)
        assertEquals("NASDAQ",pages.market)
        assertTrue(pages.info.contains("quote_cached"))
        assertEquals("NYSE Arca",QuoteClient.parse(JSONObject("""{"ok":true,"price":34,"identity":{},"raw":{"exchange":"NYSE Arca"}}""")).market)
        assertEquals("XNAS",QuoteClient.parse(JSONObject("""{"ok":true,"price":34,"raw":{"exchange":null,"mic_code":"XNAS"}}""")).market)
        assertThrows(IllegalArgumentException::class.java) {QuoteClient.parse(JSONObject("""{"ok":false}"""))}
        assertThrows(IllegalArgumentException::class.java) {QuoteClient.parse(JSONObject("""{"ok":true,"price":-1}"""))}
        listOf("http://example.com","https://user:key@example.com","https://example.com?token=abc").forEach {url->
            assertThrows(IllegalArgumentException::class.java) {QuoteClient.validateAddress(url)}
        }
        // High precision unit prices round once, after multiplying by quantity.
        assertEquals(34268L,NativeCore.convert(NativeCore.amount(stock.value,8),8,2,NativeCore.amount("1",8)))
    }

    @Test fun versionOneUpgradeRetainsLedgerAndSavesServiceAndQuoteMetadata() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="migration-${System.nanoTime()}.db"
        try {
            context.openOrCreateDatabase(name,0,null).use {db->
                db.execSQL("CREATE TABLE settings(id INTEGER PRIMARY KEY,style TEXT,appearance TEXT,base TEXT,blur REAL,effects INTEGER)")
                db.execSQL("INSERT INTO settings VALUES(1,'MIUIX','深色','CNY',12,1)")
                db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY,income INTEGER,amount INTEGER,currency TEXT,rate INTEGER,base_amount INTEGER,category TEXT,time INTEGER,note TEXT,photo TEXT)")
                db.execSQL("INSERT INTO entries VALUES('old',0,3500,'CNY',100000000,3500,'吃饭',1234,'保留','')")
                db.execSQL("CREATE TABLE assets(id TEXT PRIMARY KEY,name TEXT,category TEXT,amount INTEGER,currency TEXT,rate INTEGER,base_amount INTEGER,quantity TEXT,unit_price TEXT,note TEXT,time INTEGER)")
                db.execSQL("INSERT INTO assets VALUES('old-asset','黄金','贵金属',10000,'CNY',100000000,10000,'1','100','','1234')")
                db.version=1
            }
            LedgerStore(context,name).use {db->
                assertEquals(3500L,db.entries().single().amount)
                assertEquals(AppStyle.MIUIX,db.settings().style)
                assertEquals("深色",db.settings().appearance)
                assertEquals("zh-CN",db.settings().language)
                val asset=db.assets().single()
                assertEquals("",asset.symbol)
                db.save(asset.copy(symbol="XAU",metalUnit="troy_ounce",quoteInfo="fixture · 2026-11-23"))
                db.save(db.settings().copy(apiUrl="https://example.com",apiToken="test-key",language="en"))
            }
            LedgerStore(context,name).use {db->
                assertEquals("XAU",db.assets().single().symbol)
                assertEquals("troy_ounce",db.assets().single().metalUnit)
                assertEquals("test-key",db.settings().apiToken)
                assertEquals("en",db.settings().language)
                assertEquals(3500L,db.entries().single().amount)
            }
        } finally {context.deleteDatabase(name)}
    }
    @Test fun versionThreeUpgradeKeepsLanguageAndLegacyCategories() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="migration-v3-${System.nanoTime()}.db"
        try {
            LedgerStore(context,name).use {db->
                assertEquals("en",db.settings().language)
                db.save(db.settings().copy(language="zh-TW"))
                db.save(Entry(id="legacy",income=false,amount=100,currency="CNY",rate=100000000,baseAmount=100,category="其他支出",time=1))
                db.writableDatabase.execSQL("DROP TABLE categories")
                db.writableDatabase.version=3
            }
            LedgerStore(context,name).use {db->
                assertEquals("zh-TW",db.settings().language)
                assertEquals("其他支出",db.entries().single().category)
                assertTrue(db.categories().isEmpty())
                val category=db.addCategory(false,"  Pet care  ")
                assertEquals("Pet care",category.name)
                assertThrows(IllegalArgumentException::class.java) {db.addCategory(false,"PET CARE")}
                assertThrows(IllegalArgumentException::class.java) {db.addCategory(false,"   ")}
                db.addCategory(true,"Pet care")
                assertEquals(2,db.categories().size)
            }
        } finally {context.deleteDatabase(name)}
    }

}
