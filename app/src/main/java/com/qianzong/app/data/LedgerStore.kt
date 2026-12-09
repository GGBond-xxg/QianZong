package com.qianzong.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class LedgerStore(context: Context, databaseName: String = "qianzong.db") : SQLiteOpenHelper(context, databaseName, null, 10) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY, income INTEGER NOT NULL, amount INTEGER NOT NULL CHECK(amount>0), currency TEXT NOT NULL, rate INTEGER NOT NULL CHECK(rate>0), base_amount INTEGER NOT NULL CHECK(base_amount>=0), category TEXT NOT NULL, time INTEGER NOT NULL, note TEXT NOT NULL, photo TEXT NOT NULL)")
        db.execSQL("CREATE INDEX entries_time ON entries(time DESC)")
        db.execSQL("CREATE TABLE assets(id TEXT PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL, amount INTEGER NOT NULL CHECK(amount>0), currency TEXT NOT NULL, rate INTEGER NOT NULL CHECK(rate>0), base_amount INTEGER NOT NULL CHECK(base_amount>=0), quantity TEXT NOT NULL, unit_price TEXT NOT NULL, note TEXT NOT NULL, time INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE settings(id INTEGER PRIMARY KEY CHECK(id=1), style TEXT NOT NULL, appearance TEXT NOT NULL, base TEXT NOT NULL, blur REAL NOT NULL, effects INTEGER NOT NULL)")
        db.execSQL("INSERT INTO settings VALUES(1,'MATERIAL','跟随系统','CNY',12,1)")
        addQuoteColumns(db)
        addLanguageColumn(db)
        db.execSQL("UPDATE settings SET language='en' WHERE id=1")
        addCategories(db)
        addPortfolioSettings(db)
        addCashAndLoans(db)
        addQuoteVerification(db)
        addInvestmentEntries(db)
        addTransfersAndCategoryManagement(db)
        addLoanDetails(db)
    }
    private fun addQuoteColumns(db:SQLiteDatabase) {
        db.execSQL("ALTER TABLE settings ADD COLUMN api_url TEXT NOT NULL DEFAULT 'https://eurit.eu.cc'")
        db.execSQL("ALTER TABLE settings ADD COLUMN api_token TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE assets ADD COLUMN symbol TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE assets ADD COLUMN metal_unit TEXT NOT NULL DEFAULT 'gram'")
        db.execSQL("ALTER TABLE assets ADD COLUMN quote_info TEXT NOT NULL DEFAULT ''")
    }
    private fun addLanguageColumn(db:SQLiteDatabase) {db.execSQL("ALTER TABLE settings ADD COLUMN language TEXT NOT NULL DEFAULT 'zh-CN'")}
    private fun addCategories(db:SQLiteDatabase) {db.execSQL("CREATE TABLE categories(id TEXT PRIMARY KEY, income INTEGER NOT NULL, name TEXT NOT NULL, normalized_name TEXT NOT NULL, UNIQUE(income,normalized_name))")}
    private fun addPortfolioSettings(db:SQLiteDatabase) {
        fun add(table:String,column:String,definition:String) {
            val exists=db.rawQuery("PRAGMA table_info($table)",null).use {cursor ->
                var found=false
                while(cursor.moveToNext()) if(cursor.getString(1)==column) found=true
                found
            }
            if(!exists) db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
        }
        add("assets","market","TEXT NOT NULL DEFAULT ''")
        add("settings","dynamic_color","INTEGER NOT NULL DEFAULT 1")
        add("settings","theme_color","TEXT NOT NULL DEFAULT 'GREEN'")
        add("settings","refresh_on_open","INTEGER NOT NULL DEFAULT 1")
        add("settings","refresh_minutes","INTEGER NOT NULL DEFAULT 30")
        db.execSQL("CREATE TABLE IF NOT EXISTS refresh_state(id INTEGER PRIMARY KEY,last_attempt INTEGER NOT NULL)")
    }
    private fun addQuoteVerification(db:SQLiteDatabase) {
        val exists=db.rawQuery("PRAGMA table_info(settings)",null).use {cursor ->
            var found=false
            while(cursor.moveToNext()) if(cursor.getString(1)=="quote_verification") found=true
            found
        }
        if(!exists) db.execSQL("ALTER TABLE settings ADD COLUMN quote_verification TEXT NOT NULL DEFAULT ''")
    }
    private fun addInvestmentEntries(db:SQLiteDatabase) {
        val existing=db.rawQuery("PRAGMA table_info(entries)",null).use {c->buildSet {while(c.moveToNext()) add(c.getString(1))}}
        listOf("investment_id" to "TEXT NOT NULL DEFAULT ''","investment_quantity" to "TEXT NOT NULL DEFAULT ''",
            "investment_amount" to "INTEGER NOT NULL DEFAULT 0","investment_price" to "TEXT NOT NULL DEFAULT ''",
            "settlement_rate" to "TEXT NOT NULL DEFAULT ''").forEach {(name,type)->if(name !in existing) db.execSQL("ALTER TABLE entries ADD COLUMN $name $type")}
    }
    private fun addTransfersAndCategoryManagement(db:SQLiteDatabase) {
        fun add(table:String,column:String,type:String) {
            val exists=db.rawQuery("PRAGMA table_info($table)",null).use {c->var found=false;while(c.moveToNext()) if(c.getString(1)==column) found=true;found}
            if(!exists) db.execSQL("ALTER TABLE $table ADD COLUMN $column $type")
        }
        add("categories","deleted","INTEGER NOT NULL DEFAULT 0")
        add("entries","transfer_id","TEXT NOT NULL DEFAULT ''")
        add("entries","transfer_amount","INTEGER NOT NULL DEFAULT 0")
        add("entries","transfer_currency","TEXT NOT NULL DEFAULT ''")
    }
    private fun addLoanDetails(db:SQLiteDatabase) {
        listOf("loans" to listOf("note"),"loan_events" to listOf("note","photo","cash_id")).forEach {(table,columns)->
            val existing=db.rawQuery("PRAGMA table_info($table)",null).use {c->buildSet {while(c.moveToNext()) add(c.getString(1))}}
            columns.filterNot {it in existing}.forEach {db.execSQL("ALTER TABLE $table ADD COLUMN $it TEXT NOT NULL DEFAULT ''")}
        }
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { if(oldVersion<2) addQuoteColumns(db);if(oldVersion<3) addLanguageColumn(db);if(oldVersion<4) addCategories(db);if(oldVersion<5) addPortfolioSettings(db);if(oldVersion<6) addCashAndLoans(db);if(oldVersion<7) addQuoteVerification(db);if(oldVersion<8) addInvestmentEntries(db);if(oldVersion<9) addTransfersAndCategoryManagement(db);if(oldVersion<10) addLoanDetails(db) }
    fun categories():List<Category> = readableDatabase.rawQuery("SELECT id,income,name,deleted FROM categories ORDER BY rowid",null).use {c->buildList {
        while(c.moveToNext()) add(Category(c.getString(0),c.getInt(1)==1,c.getString(2),c.getInt(3)==1))
    }}
    fun addCategory(income:Boolean,name:String):Category {
        val clean=java.text.Normalizer.normalize(name.trim(),java.text.Normalizer.Form.NFC)
        require(clean.isNotEmpty() && clean.length<=40) {"error_category_name"}
        val normalized=clean.lowercase(java.util.Locale.ROOT)
        categories().find {it.income==income && it.deleted && it.name.equals(clean,true)}?.let {
            writableDatabase.update("categories",ContentValues().apply {put("deleted",0)},"id=?",arrayOf(it.id))
            return it.copy(deleted=false)
        }
        require(managedCategories(income,categories()).none {it.name.lowercase(java.util.Locale.ROOT)==normalized}) {"error_category_duplicate"}
        val category=Category("custom:"+java.util.UUID.randomUUID(),income,clean)
        writableDatabase.insertOrThrow("categories",null,ContentValues().apply {
            put("id",category.id);put("income",if(income) 1 else 0);put("name",clean);put("normalized_name",normalized)
        })
        return category
    }
    fun editCategory(id:String,income:Boolean,name:String?,delete:Boolean=false)=transaction {
        require(id !in protectedCategories) {"error_category_fixed"}
        val current=managedCategories(income,categories()).find {it.id==id}?:error("error_category")
        val clean=if(delete) current.name else java.text.Normalizer.normalize(name?.trim()?:"",java.text.Normalizer.Form.NFC)
        require(clean.isNotBlank() && clean.length<=40) {"error_category_name"}
        require(managedCategories(income,categories()).none {it.id!=id && it.name.lowercase(java.util.Locale.ROOT)==clean.lowercase(java.util.Locale.ROOT)}) {"error_category_duplicate"}
        writableDatabase.insertWithOnConflict("categories",null,ContentValues().apply {
            put("id",id);put("income",if(income) 1 else 0);put("name",clean)
            put("normalized_name",clean.lowercase(java.util.Locale.ROOT));put("deleted",if(delete) 1 else 0)
        },SQLiteDatabase.CONFLICT_REPLACE).also {check(it!=-1L) {"error_save"}}
    }
    fun entries(): List<Entry> = readableDatabase.rawQuery("SELECT * FROM entries ORDER BY time DESC", null).use { c -> buildList {
        while(c.moveToNext()) add(Entry(c.getString(0),c.getInt(1)==1,c.getLong(2),c.getString(3),c.getLong(4),c.getLong(5),c.getString(6),c.getLong(7),c.getString(8),c.getString(9),c.getString(c.getColumnIndexOrThrow("cash_id")),
            c.getString(c.getColumnIndexOrThrow("investment_id")),c.getString(c.getColumnIndexOrThrow("investment_quantity")),c.getLong(c.getColumnIndexOrThrow("investment_amount")),c.getString(c.getColumnIndexOrThrow("investment_price")),c.getString(c.getColumnIndexOrThrow("settlement_rate")),c.getString(c.getColumnIndexOrThrow("transfer_id")),c.getLong(c.getColumnIndexOrThrow("transfer_amount")),c.getString(c.getColumnIndexOrThrow("transfer_currency"))))
    } }
    fun assets(): List<Asset> = readableDatabase.rawQuery("SELECT * FROM assets ORDER BY time DESC",null).use { c -> buildList {
        while(c.moveToNext()) add(Asset(c.getString(0),c.getString(1),c.getString(2),c.getLong(3),c.getString(4),c.getLong(5),c.getLong(6),c.getString(7),c.getString(8),c.getString(9),c.getLong(10),c.getString(11),c.getString(12),c.getString(13),c.getString(c.getColumnIndexOrThrow("market")),AssetKind.valueOf(c.getString(c.getColumnIndexOrThrow("kind")))))
    } }
    fun settings(): Settings = readableDatabase.rawQuery("SELECT * FROM settings WHERE id=1",null).use { c -> c.moveToFirst(); Settings(AppStyle.valueOf(c.getString(1)),c.getString(2),c.getString(3),c.getFloat(4),c.getInt(5)==1,c.getString(6),c.getString(7),c.getString(8),c.getInt(c.getColumnIndexOrThrow("dynamic_color"))==1,c.getString(c.getColumnIndexOrThrow("theme_color")),c.getInt(c.getColumnIndexOrThrow("refresh_on_open"))==1,c.getInt(c.getColumnIndexOrThrow("refresh_minutes")),c.getString(c.getColumnIndexOrThrow("quote_verification"))) }
    fun lastRefreshAttempt():Long=readableDatabase.rawQuery("SELECT last_attempt FROM refresh_state WHERE id=1",null).use {if(it.moveToFirst()) it.getLong(0) else 0L}
    fun markRefreshAttempt(time:Long) { writableDatabase.execSQL("INSERT OR REPLACE INTO refresh_state(id,last_attempt) VALUES(1,?)",arrayOf(time)) }
    fun save(entry: Entry) { writableDatabase.insertWithOnConflict("entries",null,ContentValues().apply {
        put("id",entry.id); put("income",if(entry.income) 1 else 0); put("amount",entry.amount); put("currency",entry.currency); put("rate",entry.rate); put("base_amount",entry.baseAmount); put("category",entry.category); put("time",entry.time); put("note",entry.note); put("photo",entry.photo);put("cash_id",entry.cashAccountId)
        put("investment_id",entry.investmentId);put("investment_quantity",entry.investmentQuantity);put("investment_amount",entry.investmentAmount);put("investment_price",entry.investmentPrice);put("settlement_rate",entry.settlementRate)
        put("transfer_id",entry.transferAccountId);put("transfer_amount",entry.transferAmount);put("transfer_currency",entry.transferCurrency)
    },SQLiteDatabase.CONFLICT_REPLACE).also { check(it != -1L) { "error_save" } } }
    fun save(asset: Asset) { writableDatabase.insertWithOnConflict("assets",null,ContentValues().apply {
        put("id",asset.id); put("name",asset.name); put("category",asset.category); put("amount",asset.amount); put("currency",asset.currency); put("rate",asset.rate); put("base_amount",asset.baseAmount); put("quantity",asset.quantity); put("unit_price",asset.unitPrice); put("note",asset.note); put("time",asset.time)
        put("symbol",asset.symbol);put("metal_unit",asset.metalUnit);put("quote_info",asset.quoteInfo);put("market",asset.market);put("kind",asset.kind.name)
    },SQLiteDatabase.CONFLICT_REPLACE).also { check(it != -1L) { "error_save" } } }
    fun save(settings: Settings) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if(settings.base != this.settings().base) check(entries().isEmpty() && assets().isEmpty()) { "error_base_locked" }
            writeSettings(settings)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    private fun writeSettings(settings:Settings) {
        writableDatabase.update("settings",ContentValues().apply {
            put("style",settings.style.name);put("appearance",settings.appearance);put("base",settings.base);put("blur",settings.blur);put("effects",if(settings.effects) 1 else 0)
            put("api_url",settings.apiUrl);put("api_token",settings.apiToken);put("language",settings.language)
            put("dynamic_color",if(settings.dynamicColor) 1 else 0);put("theme_color",settings.themeColor)
            put("refresh_on_open",if(settings.refreshOnOpen) 1 else 0);put("refresh_minutes",settings.refreshMinutes)
            put("quote_verification",if(settings.quoteServiceVerified) settings.quoteVerification else "")
        },"id=1",null)
    }
    /** Commit all converted values and their new denomination together, or roll everything back. */
    fun changeBase(settings:Settings,entries:List<Entry>,assets:List<Asset>) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            entries.forEach {save(it)};assets.forEach {save(it)}
            writeSettings(settings)
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }
    fun deleteEntry(id: String) { deleteEntries(setOf(id)) }
    fun deleteEntries(ids: Set<String>) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val removed=entries().filter {it.id in ids}
            adjustCash(removed.flatMap {cashChanges(it,-1)})
            adjustInvestments(removed.map {it to -1})
            NativeCore.total(assets().map {it.baseAmount})
            ids.forEach {db.delete("entries","id=?",arrayOf(it))}
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }
    fun deleteAsset(id: String) {
        require(entries().none {it.cashAccountId==id || it.transferAccountId==id}) {"error_cash_linked"}
        require(loanEvents().none {it.cashAccountId==id}) {"error_cash_linked"}
        require(entries().none {it.investmentId==id}) {"error_investment_linked"}
        writableDatabase.delete("assets","id=?",arrayOf(id))
    }
    private fun addCashAndLoans(db:SQLiteDatabase) {
        val hasCash=db.rawQuery("PRAGMA table_info(entries)",null).use {c->var found=false;while(c.moveToNext()) if(c.getString(1)=="cash_id") found=true;found}
        if(!hasCash) {
        db.execSQL("ALTER TABLE entries ADD COLUMN cash_id TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE assets_v6(id TEXT PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL, amount INTEGER NOT NULL CHECK(amount>=0), currency TEXT NOT NULL, rate INTEGER NOT NULL CHECK(rate>0), base_amount INTEGER NOT NULL CHECK(base_amount>=0), quantity TEXT NOT NULL, unit_price TEXT NOT NULL, note TEXT NOT NULL, time INTEGER NOT NULL, symbol TEXT NOT NULL DEFAULT '', metal_unit TEXT NOT NULL DEFAULT 'gram', quote_info TEXT NOT NULL DEFAULT '', market TEXT NOT NULL DEFAULT '', kind TEXT NOT NULL DEFAULT 'INVESTMENT')")
        db.execSQL("INSERT INTO assets_v6 SELECT id,name,category,amount,currency,rate,base_amount,quantity,unit_price,note,time,symbol,metal_unit,quote_info,market,'INVESTMENT' FROM assets")
        db.execSQL("DROP TABLE assets")
        db.execSQL("ALTER TABLE assets_v6 RENAME TO assets")
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS loans(id TEXT PRIMARY KEY,name TEXT NOT NULL,borrowed INTEGER NOT NULL,currency TEXT NOT NULL,time INTEGER NOT NULL,photo TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS loan_events(id TEXT PRIMARY KEY,loan_id TEXT NOT NULL,repayment INTEGER NOT NULL,principal INTEGER NOT NULL CHECK(principal>0),interest INTEGER NOT NULL CHECK(interest>=0),time INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS loan_events_loan ON loan_events(loan_id,time)")
    }
    fun <T> transaction(action:()->T):T {
        val db=writableDatabase;db.beginTransaction()
        try {val result=action();db.setTransactionSuccessful();return result} finally {db.endTransaction()}
    }
    fun saveEntryWithCash(entry:Entry,newAssets:List<Asset> = emptyList())=transaction {
        newAssets.forEach {asset ->
            require(assets().none {it.id==asset.id} && asset.name.isNotBlank() && asset.currency in currencies && asset.rate>0 && asset.amount>=0) {"error_trade_asset"}
            require(((asset.id==entry.cashAccountId || (entry.isTransfer && asset.id==entry.transferAccountId)) && asset.kind==AssetKind.CASH) ||
                (asset.id==entry.investmentId && !entry.income && asset.amount==0L)) {"error_trade_asset"}
            save(asset)
        }
        val old=entries().find {it.id==entry.id}
        require((entry.investmentId.isNotBlank())==(entry.category in listOf("理财买入","理财卖出"))) {"error_trade_asset"}
        if(entry.investmentId.isNotBlank()) {
            require(entry.category==if(entry.income) "理财卖出" else "理财买入") {"error_trade_asset"}
            require(entry.investmentAmount>0) {"error_asset_value"}
        }
        if(entry.cashAccountId.isNotBlank()) {
            val account=assets().find {it.id==entry.cashAccountId}
            require(account!=null && account.kind==AssetKind.CASH && account.currency==entry.currency) {"error_cash_currency"}
        }
        require(entry.isTransfer==(entry.category=="现金划转")) {"error_transfer_accounts"}
        if(entry.isTransfer) {
            require(!entry.income && entry.investmentId.isBlank() && entry.cashAccountId.isNotBlank() && entry.cashAccountId!=entry.transferAccountId) {"error_transfer_accounts"}
            val target=assets().find {it.id==entry.transferAccountId}
            require(target!=null && target.kind==AssetKind.CASH && target.currency==entry.transferCurrency && entry.transferAmount>0) {"error_transfer_accounts"}
            require(entry.currency!=entry.transferCurrency || entry.amount==entry.transferAmount) {"error_transfer_amount"}
        } else require(entry.transferAmount==0L && entry.transferCurrency.isBlank()) {"error_transfer_accounts"}
        adjustCash((old?.let {cashChanges(it,-1)}?:emptyList())+cashChanges(entry,1))
        adjustInvestments(listOfNotNull(old?.let {it to -1},entry to 1))
        NativeCore.total(assets().map {it.baseAmount})
        save(entry)
    }
    private fun cashChanges(entry:Entry,direction:Int):List<Pair<String,Long>> = buildList {
        add(entry.cashAccountId to Math.multiplyExact(entry.amount,(if(entry.income) direction else -direction).toLong()))
        if(entry.isTransfer) add(entry.transferAccountId to Math.multiplyExact(entry.transferAmount,direction.toLong()))
    }
    private fun adjustCash(changes:List<Pair<String,Long>>) {
        if(changes.none {it.first.isNotBlank()}) return
        val changedIds=changes.map {it.first}.toSet()
        val all=assets().associateBy {it.id}.toMutableMap()
        changes.filter {it.first.isNotBlank()}.groupBy {it.first}.forEach { (id,values) ->
            val account=all[id]?:error("error_cash_currency")
            require(account.kind==AssetKind.CASH) {"error_cash_currency"}
            val delta=values.fold(0L) {sum,it->Math.addExact(sum,it.second)}
            val amount=Math.addExact(account.amount,delta)
            require(amount>=0) {"error_cash_balance"}
            val converted=NativeCore.convert(amount,decimals(account.currency),decimals(settings().base),account.rate)
            all[id]=account.copy(amount=amount,baseAmount=converted,time=System.currentTimeMillis())
        }
        all.values.filter {it.id in changedIds}.forEach {save(it)}
    }
    /** Net edits/deletions before checking balances so a batch can undo matching buys and sells. */
    private fun adjustInvestments(changes:List<Pair<Entry,Int>>) {
        changes.filter {it.first.investmentId.isNotBlank()}.groupBy {it.first.investmentId}.forEach {(id,events)->
            val asset=assets().find {it.id==id}?:error("error_trade_asset")
            require(asset.kind==AssetKind.INVESTMENT) {"error_trade_asset"}
            val byQuantity=asset.quantity.isNotBlank()
            var delta=0L
            events.forEach {(entry,direction)->
                require(!byQuantity || entry.investmentQuantity.isNotBlank()) {"error_investment_linked"}
                val value=if(byQuantity) NativeCore.amount(entry.investmentQuantity,8) else entry.investmentAmount.also {require(it>0) {"error_asset_value"}}
                delta=Math.addExact(delta,Math.multiplyExact(value,(if(entry.income) -direction else direction).toLong()))
            }
            val quantity=if(byQuantity) Math.addExact(NativeCore.parse(asset.quantity,8),delta) else 0L
            val amount=if(byQuantity) {
                require(quantity>=0) {"error_investment_balance"}
                if(quantity==0L) 0L else NativeCore.convert(NativeCore.amount(asset.unitPrice,8),8,decimals(asset.currency),quantity)
            } else Math.addExact(asset.amount,delta)
            require(amount>=0) {"error_investment_balance"}
            val baseAmount=NativeCore.convert(amount,decimals(asset.currency),decimals(settings().base),asset.rate)
            save(asset.copy(quantity=if(byQuantity) decimal(quantity,8) else "",amount=amount,baseAmount=baseAmount,time=System.currentTimeMillis()))
        }
    }
    fun loans():List<Loan> = readableDatabase.rawQuery("SELECT * FROM loans ORDER BY time DESC",null).use {c->buildList {
        while(c.moveToNext()) add(Loan(c.getString(0),c.getString(1),c.getInt(2)==1,c.getString(3),c.getLong(4),c.getString(5),c.getString(6)))
    }}
    fun loanEvents():List<LoanEvent> = readableDatabase.rawQuery("SELECT * FROM loan_events ORDER BY time DESC,rowid DESC",null).use {c->buildList {
        while(c.moveToNext()) add(LoanEvent(c.getString(0),c.getString(1),c.getInt(2)==1,c.getLong(3),c.getLong(4),c.getLong(5),c.getString(6),c.getString(7),c.getString(8)))
    }}
    fun createLoan(loan:Loan,principal:Long,cashAccountId:String="")=transaction {
        require(loan.name.isNotBlank() && loan.currency in currencies && principal>0) {"error_loan"}
        require(loan.name.length<=80 && loan.note.length<=1000) {"error_loan"}
        writableDatabase.insertOrThrow("loans",null,ContentValues().apply {
            put("id",loan.id);put("name",loan.name);put("borrowed",if(loan.borrowed) 1 else 0);put("currency",loan.currency);put("time",loan.time);put("photo",loan.photo);put("note",loan.note)
        })
        recordLoanEvent(LoanEvent(loanId=loan.id,repayment=false,principal=principal,time=loan.time,note=loan.note,photo=loan.photo,cashAccountId=cashAccountId))
    }
    fun recordLoanEvent(event:LoanEvent)=transaction {
        val loan=loans().find {it.id==event.loanId}?:error("error_loan")
        require(event.time>=loan.time) {"error_loan_time"}
        require(event.principal>0 && event.interest>=0 && (event.repayment || event.interest==0L)) {"error_loan"}
        val events=loanEvents().filter {it.loanId==loan.id}
        require(!event.repayment || event.principal<=loanOutstanding(events)) {"error_loan_overpay"}
        // Validate arithmetic before committing, including cumulative interest.
        loanOutstanding(events+event)
        NativeCore.total((events+event).map {it.interest})
        NativeCore.total((events+event).filter {it.repayment}.map {it.principal})
        Math.addExact(event.principal,event.interest)
        require(event.note.length<=1000) {"error_loan"}
        if(event.cashAccountId.isNotBlank()) {
            val account=assets().find {it.id==event.cashAccountId}
            require(account!=null && account.kind==AssetKind.CASH && account.currency==loan.currency) {"error_cash_currency"}
            adjustCash(listOf(event.cashAccountId to loanCashDelta(loan,event)))
            NativeCore.total(assets().map {it.baseAmount})
        }
        writableDatabase.insertOrThrow("loan_events",null,ContentValues().apply {
            put("id",event.id);put("loan_id",event.loanId);put("repayment",if(event.repayment) 1 else 0);put("principal",event.principal);put("interest",event.interest);put("time",event.time);put("note",event.note);put("photo",event.photo);put("cash_id",event.cashAccountId)
        })
    }
    fun deleteLoan(id:String)=transaction {
        val loan=loans().find {it.id==id}?:return@transaction
        adjustCash(loanEvents().filter {it.loanId==id}.map {it.cashAccountId to Math.negateExact(loanCashDelta(loan,it))})
        NativeCore.total(assets().map {it.baseAmount})
        writableDatabase.delete("loan_events","loan_id=?",arrayOf(id))
        writableDatabase.delete("loans","id=?",arrayOf(id))
    }
}
