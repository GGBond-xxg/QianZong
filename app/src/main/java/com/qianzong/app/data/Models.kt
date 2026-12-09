package com.qianzong.app.data

import java.math.BigDecimal
import java.time.*
import java.time.temporal.TemporalAdjusters
import java.util.Currency
import java.util.UUID

object NativeCore {
    init { System.loadLibrary("qianzong") }
    external fun parse(text: String, scale: Int): Long
    external fun convert(amount: Long, fromScale: Int, toScale: Int, rate: Long): Long
    external fun sum(values: LongArray): Long
    fun amount(text: String, scale: Int): Long = parse(text.trim(), scale).also {
        require(it > 0) { "error_amount|${scale}" }
    }
    fun converted(amount: Long, currency: String, base: String, rate: String): Pair<Long, Long> {
        val fx = if (currency == base) 100_000_000L else amount(rate, 8)
        val result = convert(amount, decimals(currency), decimals(base), fx)
        require(result >= 0) { "error_overflow" }
        return fx to result
    }
    fun total(values: List<Long>): Long = sum(values.toLongArray()).also { require(it != Long.MIN_VALUE) { "error_total" } }
}
val currencies = listOf("CNY", "USD", "EUR", "HKD", "JPY", "SGD", "GBP", "AUD", "CAD", "CHF", "KRW", "TWD")
fun decimals(code: String) = Currency.getInstance(code).defaultFractionDigits
fun decimal(value: Long, scale: Int) = BigDecimal.valueOf(value, scale).toPlainString()
fun money(value: Long, code: String): String = "$code ${decimal(value, decimals(code))}"
val expenseCategories = listOf("吃饭", "购物", "交通", "洗车", "住房", "娱乐", "医疗", "教育", "旅行", "理财买入", "现金划转", "其他支出")
val incomeCategories = listOf("工资", "分红", "红包", "奖金", "兼职", "利息", "理财卖出", "其他收入")
val assetCategories = listOf("美股", "A股", "虚拟货币", "贵金属", "外汇", "其他资产")
data class Category(val id: String, val income: Boolean, val name: String,val deleted:Boolean=false)
val protectedCategories=setOf("理财买入","现金划转")
fun managedCategories(income:Boolean,custom:List<Category>):List<Category> =
    (if(income) incomeCategories else expenseCategories).map {id->custom.find {it.id==id}?:Category(id,income,id)} + custom.filter {it.income==income && it.id.startsWith("custom:")}
fun entryCategories(income: Boolean, custom: List<Category>, legacy: String? = null): List<String> =
    (managedCategories(income,custom).filterNot {it.deleted}.map {it.id} + listOfNotNull(legacy)).distinct()

data class Entry(
    val id: String = UUID.randomUUID().toString(), val income: Boolean, val amount: Long,
    val currency: String, val rate: Long, val baseAmount: Long, val category: String,
    val time: Long, val note: String = "", val photo: String = "", val cashAccountId:String = "",
    val investmentId:String = "", val investmentQuantity:String = "", val investmentAmount:Long = 0,
    val investmentPrice:String = "", val settlementRate:String = "",
    val transferAccountId:String="",val transferAmount:Long=0,val transferCurrency:String=""
) { val isTransfer:Boolean get()=transferAccountId.isNotBlank() }
data class Asset(
    val id: String = UUID.randomUUID().toString(), val name: String, val category: String,
    val amount: Long, val currency: String, val rate: Long, val baseAmount: Long,
    val quantity: String = "", val unitPrice: String = "", val note: String = "", val time: Long = System.currentTimeMillis(),
    val symbol: String = "", val metalUnit: String = "gram", val quoteInfo: String = "", val market: String = "", val kind:AssetKind = AssetKind.INVESTMENT
)
enum class AppStyle(val label: String) { MATERIAL("Material 3"), MIUIX("MIUIX"), GLASS("Liquid Glass") }
data class Settings(val style: AppStyle = AppStyle.MATERIAL, val appearance: String = "跟随系统", val base: String = "CNY", val blur: Float = 12f, val effects: Boolean = true,
    val apiUrl: String = "https://eurit.eu.cc", val apiToken: String = "", val language:String = "en",
    val dynamicColor:Boolean = true, val themeColor:String = "GREEN", val refreshOnOpen:Boolean = true, val refreshMinutes:Int = 30,
    val quoteVerification:String = "") {
    val quoteServiceIdentity:String get() = java.security.MessageDigest.getInstance("SHA-256")
        .digest((apiUrl.trim().trimEnd('/')+"\n"+apiToken.trim()).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    val quoteServiceVerified:Boolean get() = quoteVerification.isNotBlank() && quoteVerification==quoteServiceIdentity
}

enum class ThemeColor(val argb:Long) {
    PINK(0xFFFF6B9D), RED(0xFFE8505B), ORANGE(0xFFF28C28), GREEN(0xFF2E9D68),
    TEAL(0xFF008C95), BLUE(0xFF3F6FAE), PURPLE(0xFF7656AF);
    val labelKey get()="theme_color_"+name.lowercase()
}
enum class Period(val label: String) { DAY("日"), WEEK("周"), MONTH("月"), YEAR("年") }
data class DateRange(val start: LocalDate, val end: LocalDate) {
    fun contains(time: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val d = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        return !d.isBefore(start) && d.isBefore(end)
    }
}
fun periodRange(date: LocalDate, period: Period): DateRange = when(period) {
    Period.DAY -> DateRange(date, date.plusDays(1))
    Period.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { DateRange(it, it.plusWeeks(1)) }
    Period.MONTH -> date.withDayOfMonth(1).let { DateRange(it, it.plusMonths(1)) }
    Period.YEAR -> date.withDayOfYear(1).let { DateRange(it, it.plusYears(1)) }
}
fun movePeriod(date: LocalDate, period: Period, count: Long) = when(period) {
    Period.DAY -> date.plusDays(count); Period.WEEK -> date.plusWeeks(count); Period.MONTH -> date.plusMonths(count); Period.YEAR -> date.plusYears(count)
}
data class Totals(val income: Long, val expense: Long) { val balance get() = income - expense }
fun totals(entries: List<Entry>) = Totals(NativeCore.total(entries.filter { it.income && !it.isTransfer }.map { it.baseAmount }), NativeCore.total(entries.filter { !it.income && !it.isTransfer }.map { it.baseAmount }))

enum class AssetKind(val labelKey:String) { CASH("cash_assets"), INVESTMENT("investment_assets") }
data class Loan(val id:String=UUID.randomUUID().toString(),val name:String,val borrowed:Boolean=true,val currency:String,val time:Long=System.currentTimeMillis(),val photo:String="",val note:String="")
data class LoanEvent(val id:String=UUID.randomUUID().toString(),val loanId:String,val repayment:Boolean,val principal:Long,val interest:Long=0,val time:Long=System.currentTimeMillis(),
    val note:String="",val photo:String="",val cashAccountId:String="")
fun loanCashDelta(loan:Loan,event:LoanEvent):Long = Math.multiplyExact(Math.addExact(event.principal,event.interest),if(loan.borrowed!=event.repayment) 1L else -1L)
fun loanOutstanding(events:List<LoanEvent>):Long=events.fold(0L) {balance,event -> Math.addExact(balance,if(event.repayment) -event.principal else event.principal)}
fun nonnegativeAmount(text:String,currency:String):Long=NativeCore.parse(text.trim(),decimals(currency)).also {require(it>=0) {"error_nonnegative"}}
