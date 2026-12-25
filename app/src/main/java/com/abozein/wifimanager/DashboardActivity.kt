package com.abozein.wifimanager

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView

/**
 * لوحة التحكم: قائمة الأجهزة وحصصها، والإجراءات تُنفذ عبر
 * أتمتة WebView على موقع الراوتر. حصص الجيجات تُتابع داخل
 * التطبيق فقط لأن الراوترين لا يدعمان عدّاد جيجات لكل جهاز.
 */
class DashboardActivity : AppCompatActivity() {

    private lateinit var manager: RouterWebViewManager
    private lateinit var webContainer: FrameLayout
    private lateinit var statusText: TextView
    private lateinit var devicesList: LinearLayout
    private var routerType = "huawei"
    private var routerIp = "192.168.1.1"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        routerType = intent.getStringExtra("router") ?: "huawei"
        routerIp = intent.getStringExtra("ip") ?: "192.168.1.1"
        val user = intent.getStringExtra("username") ?: ""
        val pass = intent.getStringExtra("password") ?: ""

        statusText = findViewById(R.id.statusText)
        devicesList = findViewById(R.id.devicesList)
        webContainer = findViewById(R.id.webContainer)

        val webView = WebView(this)
        webContainer.addView(webView)
        manager = RouterWebViewManager(
            context = this,
            webView = webView,
            onStatus = { msg -> runOnUiThread { statusText.text = msg } },
            onNeedUser = { msg ->
                runOnUiThread {
                    showWeb(true)
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                }
            }
        )
        manager.setup()
        manager.connect(routerType, routerIp, user, pass)

        findViewById<Button>(R.id.addDeviceBtn).setOnClickListener {
            startActivity(Intent(this, DeviceEditActivity::class.java)
                .putExtra("router", routerType))
        }
        findViewById<Button>(R.id.toggleWebBtn).setOnClickListener {
            showWeb(webContainer.visibility != View.VISIBLE)
        }
        findViewById<Button>(R.id.logoutBtn).setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        renderDevices()
    }

    private fun showWeb(show: Boolean) {
        webContainer.visibility = if (show) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.toggleWebBtn).text =
            getString(if (show) R.string.hide_router_page else R.string.show_router_page)
    }

    private fun renderDevices() {
        devicesList.removeAllViews()
        val devices = DeviceStore.load(this)
        if (devices.isEmpty()) {
            devicesList.addView(TextView(this).apply {
                text = "لسه مفيش أجهزة. دوس «إضافة جهاز» واكتب اسم الجهاز وعنوان MAC بتاعه وحصته."
                setPadding(8, 24, 8, 24)
            })
            return
        }
        devices.forEach { device -> devicesList.addView(deviceCard(device)) }
    }

    private fun deviceCard(device: Device): View {
        val card = CardView(this).apply {
            radius = 36f
            cardElevation = 6f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
            setContentPadding(36, 28, 36, 28)
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val routerName = if (device.router == "tplink") "TP-Link" else "هواوي"
        box.addView(TextView(this).apply {
            text = device.name + if (device.blocked) "  ⛔ محظور" else ""
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        box.addView(TextView(this).apply {
            text = "MAC: ${device.mac} • الراوتر: $routerName"
            textSize = 13f
        })

        val limits = mutableListOf<String>()
        if (device.hoursPerDay > 0) limits.add("المدة: ${device.hoursPerDay} ساعة/يوم (المستخدم اليوم: ${device.usedMinutesToday} دقيقة)")
        if (device.gbPerMonth > 0) limits.add("الجيجات: ${device.usedGb} من ${device.gbPerMonth} جيجا (متابعة داخل التطبيق)")
        if (device.speedMbps > 0) limits.add("حد السرعة: ${device.speedMbps} ميجا")
        if (device.allowFrom.isNotBlank() && device.allowTo.isNotBlank())
            limits.add("مواعيد السماح: ${device.allowFrom} ← ${device.allowTo}")
        if (limits.isEmpty()) limits.add("بدون حدود")
        box.addView(TextView(this).apply {
            text = limits.joinToString("\n")
            setPadding(0, 12, 0, 12)
        })

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(actionButton(if (device.blocked) "فك الحظر" else "حظر") {
            confirmAndRun(device, block = !device.blocked)
        })
        row1.addView(actionButton("تطبيق المواعيد والسرعة") { applyLimits(device) })
        box.addView(row1)

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(actionButton("تعديل") {
            startActivity(Intent(this, DeviceEditActivity::class.java)
                .putExtra("deviceId", device.id))
        })
        row2.addView(actionButton("تصفير الاستهلاك") {
            val devices = DeviceStore.load(this)
            devices.firstOrNull { it.id == device.id }?.let {
                it.usedGb = 0.0; it.usedMinutesToday = 0
            }
            DeviceStore.save(this, devices)
            renderDevices()
            Toast.makeText(this, "تم تصفير استهلاك ${device.name} داخل التطبيق", Toast.LENGTH_SHORT).show()
        })
        box.addView(row2)

        card.addView(box)
        return card
    }

    private fun actionButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply { marginEnd = 12; topMargin = 8 }
            setOnClickListener { onClick() }
        }

    /**
     * الحظر/فك الحظر عبر أتمتة صفحة الفلترة في الراوتر.
     * روابط الصفحات تقريبية حسب الفيرموير — انظر assets/js/actions.js
     */
    private fun confirmAndRun(device: Device, block: Boolean) {
        AlertDialog.Builder(this)
            .setTitle(if (block) "حظر ${device.name}؟" else "فك حظر ${device.name}؟")
            .setMessage("التطبيق هيفتح صفحة التحكم في الراوتر وينفذ الإجراء بدالك. لو الأتمتة ما كملتش هتظهر لك الصفحة لتأكيد الحفظ بنفسك.")
            .setPositiveButton("تنفيذ") { _, _ ->
                val page = if (routerType == "tplink") "/"
                    else "/html/bbsp/common/parentalctrl.asp"
                val call = "WifiActions.setBlocked(${jsStr(device.mac)}, $block, ${jsStr(routerType)});"
                manager.runAction(page, manager.actionScript(call))
                // تحديث الحالة المحلية بعد إرسال الإجراء
                val devices = DeviceStore.load(this)
                devices.firstOrNull { it.id == device.id }?.blocked = block
                DeviceStore.save(this, devices)
                renderDevices()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun applyLimits(device: Device) {
        val page = if (routerType == "tplink") "/"
            else "/html/bbsp/common/parentalctrl.asp"
        val call = "WifiActions.applyLimits({" +
            "mac:${jsStr(device.mac)},name:${jsStr(device.name)}," +
            "allowFrom:${jsStr(device.allowFrom)},allowTo:${jsStr(device.allowTo)}," +
            "speedMbps:${device.speedMbps},router:${jsStr(routerType)}});"
        manager.runAction(page, manager.actionScript(call))
        Toast.makeText(this,
            "جارٍ تطبيق المواعيد والسرعة على الراوتر… لو ظهرت صفحة الراوتر أكّد الحفظ منها.",
            Toast.LENGTH_LONG).show()
    }

    private fun jsStr(value: String): String =
        "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'"
}
