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

/**
 * يدير WebView يفتح موقع إدارة الراوتر على الشبكة المحلية
 * ويحقن سكربتات JavaScript من مجلد assets/js لتسجيل الدخول
 * وتنفيذ الإجراءات نيابة عن المستخدم.
 *
 * تنبيه صريح: أسماء الحقول والروابط داخل صفحات الراوتر تختلف
 * حسب نسخة الفيرموير، لذلك السكربتات تحاول عدة محددات شائعة،
 * وعند تعذر الأتمتة تُعرض الصفحة للمستخدم ليكمل بنفسه.
 */
class RouterWebViewManager(
    private val context: Context,
    val webView: WebView,
    private val onStatus: (String) -> Unit,
    private val onNeedUser: (String) -> Unit
) {
    var routerType: String = "huawei"
    var routerIp: String = "192.168.1.1"
    private var username: String = ""
    private var password: String = ""
    private var pendingActionJs: String? = null
    private var loginAttempted = false
    private val mainHandler = Handler(Looper.getMainLooper())

    inner class Bridge {
        @JavascriptInterface
        fun onLoginResult(success: Boolean, message: String) {
            mainHandler.post {
                if (success) {
                    onStatus("تم تسجيل الدخول للراوتر بنجاح ✅")
                    pendingActionJs?.let { js ->
                        pendingActionJs = null
                        injectJs(js)
                    }
                } else {
                    onStatus("تعذر تسجيل الدخول تلقائيًا: $message")
                    onNeedUser("افتح صفحة الراوتر وأكمل تسجيل الدخول يدويًا، وبعدها ارجع للوحة التحكم.")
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
                onStatus("جارٍ فتح صفحة الراوتر…")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!loginAttempted) {
                    loginAttempted = true
                    injectLoginScript()
                } else {
                    pendingActionJs?.let { js ->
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
        onStatus("جارٍ الاتصال بـ $routerIp … تأكد أن الفون على نفس شبكة الوايفاي")
        webView.loadUrl("http://$routerIp/")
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
