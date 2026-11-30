package com.qianzong.app.data

import java.text.Collator
import java.util.Locale

enum class AssetSort(val labelKey:String) {
    UPDATED("sort_updated"), VALUE_HIGH("sort_value_high"), VALUE_LOW("sort_value_low"), NAME("sort_name"), CURRENCY("sort_currency");

    fun sorted(assets:List<Asset>,locale:Locale=Locale.getDefault()):List<Asset> {
        val collator=Collator.getInstance(locale)
        val names=Comparator<Asset> {a,b -> collator.compare(a.name,b.name)}.thenBy {it.id}
        val comparator=when(this) {
            UPDATED -> compareByDescending<Asset> {it.time}.then(names)
            VALUE_HIGH -> compareByDescending<Asset> {it.baseAmount}.then(names)
            VALUE_LOW -> compareBy<Asset> {it.baseAmount}.then(names)
            NAME -> names
            CURRENCY -> compareBy<Asset> {it.currency}.then(names)
        }
        return assets.sortedWith(comparator)
    }
}
