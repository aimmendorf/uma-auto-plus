package com.steve1316.uma_android_automation.bot

/** A balance drop reserves an entry for replanning. Only a committed receipt feeds recovery and purchase history. */
internal fun publishCommittedSpend(
    committed: Boolean,
    pending: Map<String,Pair<Int,Boolean>>,
    owned: MutableSet<String>,
    onBought: (String,Int,Boolean) -> Unit,
) {
    if (!committed) return
    for ((name, purchase) in pending) {
        if (purchase.first > 0 && owned.add(name)) onBought(name,purchase.first,purchase.second)
    }
}
