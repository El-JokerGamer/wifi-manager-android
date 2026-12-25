package com.abozein.wifimanager

import org.json.JSONArray
import org.json.JSONObject

/** جهاز واحد على الشبكة وحصصه كما حددها المستخدم داخل التطبيق. */
data class Device(
    var id: Long = System.currentTimeMillis(),
    var name: String = "",
    var mac: String = "",
    var ip: String = "",
    var connection: String = "", // Wi-Fi / Wi-Fi 5G / سلكي LAN
    var router: String = "huawei", // huawei أو tplink
    var hoursPerDay: Double = 0.0, // 0 = بلا حد
    var gbPerMonth: Double = 0.0,  // 0 = بلا حد
    var speedMbps: Double = 0.0,   // 0 = بلا حد
    var allowFrom: String = "",    // مثال 08:00
    var allowTo: String = "",      // مثال 23:00
    var usedGb: Double = 0.0,      // متابعة داخل التطبيق فقط
    var usedMinutesToday: Int = 0, // متابعة داخل التطبيق فقط
    var blocked: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("mac", mac); put("ip", ip)
        put("connection", connection); put("router", router)
        put("hoursPerDay", hoursPerDay); put("gbPerMonth", gbPerMonth)
        put("speedMbps", speedMbps); put("allowFrom", allowFrom); put("allowTo", allowTo)
        put("usedGb", usedGb); put("usedMinutesToday", usedMinutesToday)
        put("blocked", blocked)
    }

    companion object {
        fun fromJson(o: JSONObject): Device = Device(
            id = o.optLong("id", System.currentTimeMillis()),
            name = o.optString("name"),
            mac = o.optString("mac"),
            ip = o.optString("ip"),
            connection = o.optString("connection"),
            router = o.optString("router", "huawei"),
            hoursPerDay = o.optDouble("hoursPerDay", 0.0),
            gbPerMonth = o.optDouble("gbPerMonth", 0.0),
            speedMbps = o.optDouble("speedMbps", 0.0),
            allowFrom = o.optString("allowFrom"),
            allowTo = o.optString("allowTo"),
            usedGb = o.optDouble("usedGb", 0.0),
            usedMinutesToday = o.optInt("usedMinutesToday", 0),
            blocked = o.optBoolean("blocked", false)
        )
    }
}

/** حفظ قائمة الأجهزة محليًا بصيغة JSON داخل SharedPreferences. */
object DeviceStore {
    private const val PREFS = "devices_prefs"
    private const val KEY = "devices_json"

    fun load(context: android.content.Context): MutableList<Device> {
        val raw = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (e: Exception) { JSONArray() }
        val list = mutableListOf<Device>()
        for (i in 0 until arr.length()) list.add(Device.fromJson(arr.getJSONObject(i)))
        return list
    }

    fun save(context: android.content.Context, devices: List<Device>) {
        val arr = JSONArray()
        devices.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }
}

/** جهاز متصل كما جلبه التطبيق من صفحة الراوتر نفسه. */
data class RouterDevice(
    val name: String = "",
    val mac: String = "",
    val ip: String = "",
    val connection: String = ""
)
