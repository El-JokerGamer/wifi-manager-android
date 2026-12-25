package com.abozein.wifimanager

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import kotlin.math.roundToInt

/**
 * الشاشة الرئيسية البسيطة: الأجهزة المتصلة تُجلب تلقائيًا من
 * الراوتر نفسه بعد تسجيل الدخول، وكل جهاز في بطاقة بأزرار
 * مباشرة: حظر/فك حظر، تحديد وقت، تحديد جيجات، تحديد سرعة.
 * حصص الجيجات تُتابع داخل التطبيق فقط لأن الراوترين لا
 * يدعمان عدّاد جيجات لكل جهاز.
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
            },
            // أول ما الدخول ينجح: نجلب الأجهزة تلقائيًا من غير أي خطوة إضافية
            onLoginSuccess = { runOnUiThread { manager.fetchDevices() } },
            onDevices = { found, error ->
                runOnUiThread {
                    if (found.isNotEmpty()) {
                        mergeFetchedDevices(found)
                        renderDevices()
                    } else if (error != null) {
                        Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                        renderDevices()
                    }
                }
            }
        )
        manager.setup()
        manager.connect(routerType, routerIp, user, pass)

        findViewById<Button>(R.id.refreshBtn).setOnClickListener {
            manager.fetchDevices()
        }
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

    /**
     * دمج الأجهزة المجلوبة من الراوتر مع الإعدادات المحفوظة:
     * الجهاز المعروف بالـ MAC يحتفظ بحصصه، والجديد يُضاف تلقائيًا.
     */
    private fun mergeFetchedDevices(found: List<RouterDevice>) {
        val devices = DeviceStore.load(this)
        found.forEach { f ->
            val existing = devices.firstOrNull { it.mac.equals(f.mac, ignoreCase = true) }
            if (existing != null) {
                if (f.name.isNotBlank()) existing.name = f.name
                if (f.ip.isNotBlank()) existing.ip = f.ip
                if (f.connection.isNotBlank()) existing.connection = f.connection
                existing.router = routerType
            } else {
                devices.add(
                    Device(
                        name = f.name.ifBlank { "جهاز ${f.mac.takeLast(5)}" },
                        mac = f.mac,
                        ip = f.ip,
                        connection = f.connection,
                        router = routerType
                    )
                )
            }
        }
        DeviceStore.save(this, devices)
    }

    private fun renderDevices() {
        devicesList.removeAllViews()
        val devices = DeviceStore.load(this)
            .filter { it.router == routerType }
        if (devices.isEmpty()) {
            devicesList.addView(TextView(this).apply {
                text = "لسه مفيش أجهزة ظاهرة.\nدوس «تحديث الأجهزة» عشان التطبيق يجيب الأجهزة المتصلة من الراوتر، وتأكد إن فونك على نفس شبكة الوايفاي وإن تسجيل الدخول نجح."
                setPadding(8, 24, 8, 24)
                textSize = 16f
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

        box.addView(TextView(this).apply {
            text = device.name.ifBlank { "جهاز بدون اسم" } +
                if (device.blocked) "  ⛔ محظور" else ""
            textSize = 19f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        val info = mutableListOf<String>()
        if (device.ip.isNotBlank()) info.add("IP: ${device.ip}")
        info.add("MAC: ${device.mac}")
        if (device.connection.isNotBlank()) info.add(device.connection)
        box.addView(TextView(this).apply {
            text = info.joinToString(" • ")
            textSize = 13f
        })

        // أشرطة المتبقي من الوقت والجيجات
        if (device.hoursPerDay > 0) {
            val totalMin = (device.hoursPerDay * 60).roundToInt()
            val leftMin = (totalMin - device.usedMinutesToday).coerceAtLeast(0)
            box.addView(TextView(this).apply {
                text = "الوقت: متبقي ${formatMinutes(leftMin)} من ${formatMinutes(totalMin)} النهاردة"
                setPadding(0, 14, 0, 4)
            })
            box.addView(progressBar(device.usedMinutesToday, totalMin))
        }
        if (device.gbPerMonth > 0) {
            val leftGb = (device.gbPerMonth - device.usedGb).coerceAtLeast(0.0)
            box.addView(TextView(this).apply {
                text = "الجيجات: متبقي ${trimNum(leftGb)} من ${trimNum(device.gbPerMonth)} جيجا (متابعة داخل التطبيق)"
                setPadding(0, 10, 0, 4)
            })
            box.addView(progressBar(
                (device.usedGb * 100).roundToInt(),
                (device.gbPerMonth * 100).roundToInt()
            ))
        }
        if (device.speedMbps > 0) {
            box.addView(TextView(this).apply {
                text = "حد السرعة: ${trimNum(device.speedMbps)} ميجا"
                setPadding(0, 10, 0, 0)
            })
        }
        if (device.allowFrom.isNotBlank() && device.allowTo.isNotBlank()) {
            box.addView(TextView(this).apply {
                text = "مواعيد السماح: ${device.allowFrom} ← ${device.allowTo}"
            })
        }

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(actionButton(if (device.blocked) "فك الحظر" else "حظر") {
            confirmAndRun(device, block = !device.blocked)
        })
        row1.addView(actionButton("تحديد وقت") { timeDialog(device) })
        box.addView(row1)

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(actionButton("تحديد جيجات") { gbDialog(device) })
        row2.addView(actionButton("تحديد سرعة") { speedDialog(device) })
        box.addView(row2)

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(actionButton("تعديل") {
            startActivity(Intent(this, DeviceEditActivity::class.java)
                .putExtra("deviceId", device.id))
        })
        row3.addView(actionButton("تصفير الاستهلاك") {
            updateDevice(device.id) { it.usedGb = 0.0; it.usedMinutesToday = 0 }
            Toast.makeText(this, "تم تصفير استهلاك ${device.name} داخل التطبيق", Toast.LENGTH_SHORT).show()
        })
        box.addView(row3)

        card.addView(box)
        return card
    }

    private fun progressBar(used: Int, total: Int): ProgressBar =
        ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = if (total > 0) total else 1
            progress = used.coerceIn(0, max)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 28
            )
        }

    private fun actionButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply { marginEnd = 12; topMargin = 10 }
            setOnClickListener { onClick() }
        }

    /** حوار بسيط: قيمة واحدة + حفظ. */
    private fun valueDialog(
        title: String,
        hint: String,
        current: String,
        onSave: (Double) -> Unit
    ) {
        val input = EditText(this).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(current)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                val value = input.text.toString().trim().toDoubleOrNull()
                if (value == null || value < 0) {
                    Toast.makeText(this, "اكتب رقم صحيح (0 يعني بلا حد)", Toast.LENGTH_SHORT).show()
                } else {
                    onSave(value)
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun timeDialog(device: Device) {
        valueDialog(
            "تحديد وقت ${device.name}",
            "عدد الساعات في اليوم (0 = بلا حد)",
            if (device.hoursPerDay > 0) trimNum(device.hoursPerDay) else ""
        ) { hours ->
            updateDevice(device.id) { it.hoursPerDay = hours }
            Toast.makeText(
                this,
                if (hours > 0) "اتحدد وقت ${device.name}: ${trimNum(hours)} ساعة/يوم"
                else "اتلغى حد الوقت عن ${device.name}",
                Toast.LENGTH_SHORT
            ).show()
            // تطبيق المواعيد على الراوتر قدر الإمكان
            applyLimits(device.copy(hoursPerDay = hours))
        }
    }

    private fun gbDialog(device: Device) {
        valueDialog(
            "تحديد جيجات ${device.name}",
            "عدد الجيجات في الشهر (0 = بلا حد)",
            if (device.gbPerMonth > 0) trimNum(device.gbPerMonth) else ""
        ) { gb ->
            updateDevice(device.id) { it.gbPerMonth = gb }
            Toast.makeText(
                this,
                if (gb > 0) "اتحددت جيجات ${device.name}: ${trimNum(gb)} جيجا/شهر — المتابعة جوه التطبيق لأن الراوتر مفيهوش عدّاد لكل جهاز"
                else "اتلغى حد الجيجات عن ${device.name}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun speedDialog(device: Device) {
        valueDialog(
            "تحديد سرعة ${device.name}",
            "السرعة بالميجا (0 = بلا حد)",
            if (device.speedMbps > 0) trimNum(device.speedMbps) else ""
        ) { speed ->
            updateDevice(device.id) { it.speedMbps = speed }
            Toast.makeText(
                this,
                if (speed > 0) "جارٍ تحديد سرعة ${device.name} على ${trimNum(speed)} ميجا على الراوتر…"
                else "اتلغى حد السرعة عن ${device.name}",
                Toast.LENGTH_SHORT
            ).show()
            applyLimits(device.copy(speedMbps = speed))
        }
    }

    private fun updateDevice(id: Long, change: (Device) -> Unit) {
        val devices = DeviceStore.load(this)
        devices.firstOrNull { it.id == id }?.let(change)
        DeviceStore.save(this, devices)
        renderDevices()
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
                updateDevice(device.id) { it.blocked = block }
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
    }

    private fun formatMinutes(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "$h ساعة و$m دقيقة"
            h > 0 -> "$h ساعة"
            else -> "$m دقيقة"
        }
    }

    private fun trimNum(value: Double): String =
        if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
        else value.toString()

    private fun jsStr(value: String): String =
        "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'"
}
