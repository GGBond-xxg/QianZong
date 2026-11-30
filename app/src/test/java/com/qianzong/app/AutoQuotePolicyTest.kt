package com.qianzong.app

import com.qianzong.app.data.*
import org.junit.Assert.*
import org.junit.Test

class AutoQuotePolicyTest {
    private fun verified(settings:Settings=Settings())=settings.copy(quoteVerification=settings.quoteServiceIdentity)
    private fun holding(symbol:String)=Asset(name=symbol,symbol=symbol,category="美股",amount=100,currency="USD",rate=700000000,baseAmount=700,quantity="1",unitPrice="1")

    @Test fun estimatesDistinctQuotesAndSharesFxWithManualAssets() {
        val assets=listOf(holding("VXUS"),holding("SGOV"),holding("VXUS"),holding("cash").copy(quantity="",category="其他资产"))
        assertEquals(3,AutoQuotePolicy.requestsPerRefresh(assets,"CNY"))
        assertEquals(2,AutoQuotePolicy.requestsPerRefresh(assets,"USD"))
        assertEquals(30,AutoQuotePolicy.intervalMinutes(Settings(),assets))
    }

    @Test fun respectsOpenToggleIntervalCooldownAndBudgetFloor() {
        val assets=listOf(holding("VXUS"))
        val now=3_600_000L
        assertFalse(AutoQuotePolicy.due(Settings(),assets,0,now,true))
        assertFalse(AutoQuotePolicy.due(Settings(),assets,0,now,false))
        assertTrue(AutoQuotePolicy.due(verified(),assets,0,now,true))
        assertFalse(AutoQuotePolicy.due(verified().copy(apiUrl="https://changed.example"),assets,0,now,true))
        assertFalse(AutoQuotePolicy.due(verified().copy(apiToken="changed"),assets,0,now,false))
        assertFalse(AutoQuotePolicy.due(verified(),assets,now-60_000,now,true))
        assertFalse(AutoQuotePolicy.due(verified(Settings(refreshOnOpen=false)),assets,0,now,true))
        assertFalse(AutoQuotePolicy.due(verified(Settings(refreshMinutes=0)),assets,0,now,false))
        assertTrue(AutoQuotePolicy.due(verified(),assets,now-30*60_000,now,false))
        assertFalse(AutoQuotePolicy.due(verified(),emptyList(),0,now,true))
        val many=(1..20).map {holding("S$it")}
        assertEquals(60,AutoQuotePolicy.intervalMinutes(Settings(refreshMinutes=15),many))
        assertEquals(60,AutoQuotePolicy.intervalMinutes(Settings(),many,onOpen=true))
    }
}
