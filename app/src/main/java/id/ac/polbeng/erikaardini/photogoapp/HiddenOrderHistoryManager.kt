package id.ac.polbeng.erikaardini.photogoapp

import android.content.Context

object HiddenOrderHistoryManager {
    private const val PREF_NAME = "photogo_hidden_order_history"
    private const val KEY_HIDDEN_KEYS = "hidden_order_keys"

    fun buildOrderKey(order: ClientOrder): String {
        val cleanCode = order.orderCode.trim()
        return if (cleanCode.isNotEmpty()) {
            "code:$cleanCode"
        } else {
            "id:${order.id}"
        }
    }

    fun getHiddenKeys(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_HIDDEN_KEYS, emptySet())?.toSet() ?: emptySet()
    }

    fun hideOrder(context: Context, order: ClientOrder) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_HIDDEN_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        updated.add(buildOrderKey(order))
        prefs.edit().putStringSet(KEY_HIDDEN_KEYS, updated).apply()
    }

    fun hideOrders(context: Context, orders: Collection<ClientOrder>) {
        if (orders.isEmpty()) return
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_HIDDEN_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        orders.forEach { order ->
            updated.add(buildOrderKey(order))
        }
        prefs.edit().putStringSet(KEY_HIDDEN_KEYS, updated).apply()
    }

    fun filterVisibleOrders(context: Context, orders: List<ClientOrder>): List<ClientOrder> {
        val hiddenKeys = getHiddenKeys(context)
        if (hiddenKeys.isEmpty()) return orders
        return orders.filterNot { order -> buildOrderKey(order) in hiddenKeys }
    }
}