package com.temzit.quran

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * المقترح 18: هل كاين اتصال بالإنترنت دابا؟ كيتستعمل غير باش زر «تفسير الآية» يقول
 * للمستعمل واش التفسير ممكن بلا حزمة. ما كيتخزن والو، و ما كاين حتى تتبع.
 */
internal object Connectivity {
    fun online(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val net = cm?.activeNetwork
        val caps = if (net != null) cm.getNetworkCapabilities(net) else null
        caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    /** واش الشبكة الحالية Wi-Fi؟ كيتستعمل ف «التنزيل على Wi-Fi فقط» (المقترح 8). */
    fun wifi(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val net = cm?.activeNetwork
        val caps = if (net != null) cm.getNetworkCapabilities(net) else null
        caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)
}
