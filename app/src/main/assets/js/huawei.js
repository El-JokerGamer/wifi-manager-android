// ============================================================
// تسجيل الدخول التلقائي لراوتر هواوي DN8245V
// ------------------------------------------------------------
// تنبيه: أسماء الحقول تختلف حسب نسخة الفيرموير (WE وغيرها).
// السكربت بيجرّب المحددات الشائعة في واجهات هواوي، ولو ما لقاش
// صفحة الدخول أو ظهر CAPTCHA بيبلّغ التطبيق عشان يعرض الصفحة
// للمستخدم يكمل بنفسه. عدّل المحددات هنا لو فيرمويرك مختلف.
// البيانات بتوصل من التطبيق في window.__ROUTER_USER__/__ROUTER_PASS__
// ============================================================
(function () {
  function report(ok, msg) {
    if (window.AndroidBridge) AndroidBridge.onLoginResult(ok, msg);
  }
  function findFirst(selectors) {
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el) return el;
    }
    return null;
  }
  function setValue(el, value) {
    el.focus();
    el.value = value;
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    el.dispatchEvent(new Event('keyup', { bubbles: true }));
  }

  // لو إحنا أصلًا جوه لوحة التحكم (فيه زر خروج) يبقى الدخول تم
  function alreadyLoggedIn() {
    var text = (document.body && document.body.innerText) || '';
    return /logout|تسجيل الخروج|خروج/i.test(text) &&
           !document.querySelector('input[type="password"]');
  }
  if (alreadyLoggedIn()) { report(true, 'مسجل دخول بالفعل'); return; }

  var userField = findFirst([
    '#txt_Username', '#username', '#userName', '#UserName',
    'input[name="txt_Username"]', 'input[name="username"]',
    'input[name="userName"]', 'input[type="text"]'
  ]);
  var passField = findFirst([
    '#txt_Password', '#password', '#Password', '#pwd',
    'input[name="txt_Password"]', 'input[name="password"]',
    'input[type="password"]'
  ]);

  if (!userField || !passField) {
    report(false, 'مش لاقي حقول الدخول في صفحة الهواوي — ممكن الفيرموير مختلف أو الصفحة لسه بتحمّل.');
    return;
  }

  // كشف CAPTCHA: لو موجود ما نحاولش نتجاوزه، نعرض الصفحة للمستخدم
  var captcha = findFirst(['#txt_code', '#captcha', 'input[name="captcha"]', 'img[src*="captcha"]']);
  setValue(userField, window.__ROUTER_USER__ || '');
  setValue(passField, window.__ROUTER_PASS__ || '');
  if (captcha) {
    report(false, 'صفحة الراوتر طالبة كود تحقق (CAPTCHA) — أكمله من الصفحة الظاهرة.');
    return;
  }

  var btn = findFirst([
    '#loginbutton', '#btnLogin', '#loginBtn', '#button',
    'input[type="submit"]', 'button[type="submit"]', 'button'
  ]);
  if (btn) { btn.click(); }
  else if (passField.form) { passField.form.submit(); }
  else { report(false, 'مش لاقي زر تسجيل الدخول.'); return; }

  // متابعة نتيجة الدخول: اختفاء حقل كلمة المرور أو ظهور زر خروج
  var tries = 0;
  var timer = setInterval(function () {
    tries++;
    if (alreadyLoggedIn()) {
      clearInterval(timer);
      report(true, 'تم الدخول');
    } else if (tries > 20) {
      clearInterval(timer);
      var text = (document.body && document.body.innerText) || '';
      if (/incorrect|invalid|خطأ|غير صحيح/i.test(text)) {
        report(false, 'اسم المستخدم أو كلمة المرور غير صحيحة.');
      } else {
        report(false, 'ما تأكدتش من نجاح الدخول — راجع صفحة الراوتر.');
      }
    }
  }, 500);
})();
