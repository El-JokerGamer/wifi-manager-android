package com.abozein.wifimanager

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.webkit.HttpAuthHandler
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray

/**
 * يدير WebView يفتح موقع إدارة الراوتر على الشبكة المحلية
 * ويحقن سكربتات JavaScript من مجلد assets/js لتسجيل الدخول،
 * وجلب قائمة الأجهزة المتصلة، وتنفيذ الإجراءات نيابة عن المستخدم.
 *
 * تنبيه صريح: أسماء الحقول والروابط داخل صفحات الراوتر تختلف
 * حسب نسخة الفيرموير، لذلك السكربتات تحاول عدة محددات وصفحات
 * شائعة، وعند تعذر الأتمتة تُعرض الصفحة للمستخدم ليكمل بنفسه.
 */
class RouterWebViewManager(
    private val context: Context,
    val webView: WebView,
    private val onStatus: (String) -> Unit,
    private val onNeedUser: (String) -> Unit,
    private val onLoginSuccess: () -> Unit = {},
    private val onDevices: (List<RouterDevice>, String?) -> Unit = { _, _ -> }
) {
    var routerType: String = "huawei"
    var routerIp: String = "192.168.1.1"
    private var username: String = ""
    private var password: String = ""
    private var pendingActionJs: String? = null
    private var loginAttempted = false
    private val mainHandler = Handler(Looper.getMainLooper())

    // حالة جلب الأجهزة: نجرب صفحات الراوتر المرشحة واحدة واحدة
    private var fetchingDevices = false
    private var devicePages: List<String> = emptyList()
    private var devicePageIndex = 0
    private var devicePageTimeout: Runnable? = null

    inner class Bridge {
        @JavascriptInterface
        fun onLoginResult(success: Boolean, message: String) {
            mainHandler.post {
                if (success) {
                    onStatus("تم تسجيل الدخول للراوتر بنجاح ✅ جارٍ جلب الأجهزة المتصلة…")
                    onLoginSuccess()
                    pendingActionJs?.let { js ->
                        pendingActionJs = null
                        injectJs(js)
                    }
                } else {
                    onStatus("تعذر تسجيل الدخول تلقائيًا: $message")
                    onNeedUser("افتح صفحة الراوتر وأكمل تسجيل الدخول يدويًا، وبعدها دوس «تحديث الأجهزة».")
                }
            }
        }

        @JavascriptInterface
        fun onActionResult(success: Boolean, message: String) {
            mainHandler.post {
                onStatus(if (success) "تم التنفيذ على الراوتر ✅ $message"
                         else "تعذر التنفيذ التلقائي: $message — أكمل من صفحة الراوتر الظاهرة.")
                if (!success) onNeedUser(message)
            }
        }

        /** نتيجة استخراج الأجهزة من الصفحة الحالية (JSON). */
        @JavascriptInterface
        fun onDevicesResult(json: String) {
            mainHandler.post {
                if (!fetchingDevices) return@post
                cancelDeviceTimeout()
                val devices = parseDevices(json)
                if (devices.isNotEmpty()) {
                    fetchingDevices = false
                    onStatus("تم جلب ${devices.size} جهاز متصل ✅")
                    onDevices(devices, null)
                } else {
                    nextDevicePage()
                }
            }
        }

        @JavascriptInterface
        fun log(message: String) {
            mainHandler.post { onStatus(message) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun setup() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
        }
        webView.addJavascriptInterface(Bridge(), "AndroidBridge")
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!fetchingDevices) onStatus("جارٍ فتح صفحة الراوتر…")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                when {
                    fetchingDevices -> injectDevicesScript()
                    !loginAttempted -> {
                        loginAttempted = true
                        injectLoginScript()
                    }
                    else -> pendingActionJs?.let { js ->
                        pendingActionJs = null
                        injectJs(js)
                    }
                }
            }

            // بعض فيرمويرات TP-Link القديمة تستخدم HTTP Basic Auth
            override fun onReceivedHttpAuthRequest(
                view: WebView?, handler: HttpAuthHandler?, host: String?, realm: String?
            ) {
                handler?.proceed(username, password)
            }

            // شهادات الراوتر المحلية غالبًا ذاتية التوقيع
            override fun onReceivedSslError(
                view: WebView?, handler: SslErrorHandler?, error: SslError?
            ) {
                handler?.proceed()
            }
        }
    }

    fun connect(routerType: String, ip: String, user: String, pass: String) {
        this.routerType = routerType
        this.routerIp = ip.ifBlank { "192.168.1.1" }
        this.username = user
        this.password = pass
        loginAttempted = false
        fetchingDevices = false
        onStatus("جارٍ الاتصال بـ $routerIp … تأكد أن الفون على نفس شبكة الوايفاي")
        webView.loadUrl("http://$routerIp/")
    }

    /**
     * جلب الأجهزة المتصلة من صفحات الراوتر نفسه.
     * بنجرب الصفحات المرشحة بالترتيب لحد ما نلاقي أجهزة.
     * الروابط تقريبية وتختلف حسب الفيرموير.
     */
    fun fetchDevices() {
        if (fetchingDevices) return
        fetchingDevices = true
        devicePages = if (routerType == "tplink") listOf(
            "/basic/home_dhcp.htm",          // DHCP Clients List
            "/wireless/wlan_client.htm",     // Wireless Statistics / Clients
            "/status/status_deviceinfo.htm",
            "/basic/home_wlan.htm",
            "/"
        ) else listOf(
            "/html/bbsp/common/GetLanUserDevInfo.asp",
            "/html/bbsp/userdeviceinfo/userdeviceinfo.asp",
            "/html/bbsp/lanuserinfo/lanuserinfo.asp",
            "/html/amp/wlanbasic/wlanstate.asp",
            "/html/bbsp/dhcp/dhcpinfo.asp",
            "/"
        )
        devicePageIndex = 0
        onStatus("جارٍ جلب الأجهزة المتصلة من الراوتر…")
        loadDevicePage()
    }

    private fun loadDevicePage() {
        if (devicePageIndex >= devicePages.size) {
            fetchingDevices = false
            onStatus("مش لاقي أجهزة في صفحات الراوتر. تأكد من تسجيل الدخول، أو دوس «إظهار صفحة الراوتر» وشوف قائمة الأجهزة بنفسك.")
            onDevices(emptyList(), "لم يتم العثور على أجهزة متصلة في صفحات الراوتر.")
            return
        }
        val page = devicePages[devicePageIndex]
        // مهلة لكل صفحة: لو ما ردتش ننتقل للي بعدها
        cancelDeviceTimeout()
        val timeout = Runnable {
            if (fetchingDevices) nextDevicePage()
        }
        devicePageTimeout = timeout
        mainHandler.postDelayed(timeout, 12000)
        webView.loadUrl("http://$routerIp$page")
    }

    private fun nextDevicePage() {
        cancelDeviceTimeout()
        devicePageIndex++
        loadDevicePage()
    }

    private fun cancelDeviceTimeout() {
        devicePageTimeout?.let { mainHandler.removeCallbacks(it) }
        devicePageTimeout = null
    }

    private fun injectDevicesScript() {
        val file = if (routerType == "tplink") "js/devices-tplink.js" else "js/devices-huawei.js"
        val script = try { readAsset(file) } catch (e: Exception) {
            onStatus("تعذر قراءة سكربت جلب الأجهزة: ${e.message}")
            fetchingDevices = false
            onDevices(emptyList(), "تعذر قراءة سكربت جلب الأجهزة.")
            return
        }
        injectJs(script)
    }

    private fun parseDevices(json: String): List<RouterDevice> {
        val result = mutableListOf<RouterDevice>()
        val seen = mutableSetOf<String>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val mac = o.optString("mac").trim().uppercase()
                if (mac.isBlank() || !seen.add(mac)) continue
                result.add(
                    RouterDevice(
                        name = o.optString("name").trim(),
                        mac = mac,
                        ip = o.optString("ip").trim(),
                        connection = o.optString("connection").trim()
                    )
                )
            }
        } catch (e: Exception) {
            // JSON غير سليم = صفحة بلا أجهزة، نجرب اللي بعدها
        }
        return result
    }

    private fun readAsset(path: String): String =
        context.assets.open(path).bufferedReader().use { it.readText() }

    private fun injectJs(js: String) {
        webView.evaluateJavascript(js, null)
    }

    /** يمرر بيانات الدخول للسكربت ثم يحقن سكربت الراوتر المناسب. */
    private fun injectLoginScript() {
        val file = if (routerType == "tplink") "js/tplink.js" else "js/huawei.js"
        val script = try { readAsset(file) } catch (e: Exception) {
            onStatus("تعذر قراءة سكربت الدخول: ${e.message}")
            return
        }
        val vars = "window.__ROUTER_USER__ = ${jsString(username)};" +
            "window.__ROUTER_PASS__ = ${jsString(password)};" +
            "window.__ROUTER_IP__ = ${jsString(routerIp)};"
        injectJs(vars + "\n" + script)
    }

    /**
     * تنفيذ إجراء على صفحة معينة في الراوتر:
     * نفتح الرابط ثم نحقن سكربت الإجراء بعد تحميل الصفحة.
     * روابط الصفحات تقريبية وتختلف حسب الفيرموير — راجع assets/js/actions.js
     */
    fun runAction(pagePath: String, actionJs: String) {
        pendingActionJs = actionJs
        val url = if (pagePath.startsWith("http")) pagePath else "http://$routerIp$pagePath"
        onStatus("جارٍ تنفيذ الإجراء على الراوتر…")
        webView.loadUrl(url)
    }

    fun actionScript(functionCall: String): String {
        val base = try { readAsset("js/actions.js") } catch (e: Exception) { "" }
        return base + "\n" + functionCall
    }

    private fun jsString(value: String): String =
        "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'"
}
