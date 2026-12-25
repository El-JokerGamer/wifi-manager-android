// ============================================================
// تسجيل الدخول التلقائي لراوتر TP-Link TD-W8961N
// ------------------------------------------------------------
// تنبيه: بعض فيرمويرات هذا الموديل تستخدم HTTP Basic Auth
// (التطبيق بيرد عليها تلقائيًا من كود Kotlin)، وبعضها صفحة
// دخول بحقول عادية. السكربت ده بيعالج حالة صفحة الدخول،
// وبيجرّب المحددات الشائعة. عدّلها هنا لو فيرمويرك مختلف.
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
  function alreadyLoggedIn() {
    var text = (document.body && document.body.innerText) || '';
    return /logout|quick setup|status|تسجيل الخروج/i.test(text) &&
           !document.querySelector('input[type="password"]');
  }
  if (alreadyLoggedIn()) { report(true, 'مسجل دخول بالفعل'); return; }

  var userField = findFirst([
    '#userName', '#username', '#UserName',
    'input[name="userName"]', 'input[name="username"]',
    'input[name="UserName"]', 'input[type="text"]'
  ]);
  var passField = findFirst([
    '#pcPassword', '#password', '#Password',
    'input[name="pcPassword"]', 'input[name="password"]',
    'input[name="Password"]', 'input[type="password"]'
  ]);

  if (!passField) {
    // مفيش حقل كلمة مرور: غالبًا Basic Auth واتعامل معاه التطبيق،
    // أو إحنا جوه اللوحة أصلًا.
    report(true, 'لا توجد صفحة دخول — غالبًا تم الدخول عبر Basic Auth');
    return;
  }
  if (userField) setValue(userField, window.__ROUTER_USER__ || '');
  setValue(passField, window.__ROUTER_PASS__ || '');

  var btn = findFirst([
    '#loginBtn', '#btnLogin', '#button',
    'input[type="submit"]', 'button[type="submit"]',
    'input[type="button"]', 'button'
  ]);
  if (btn) { btn.click(); }
  else if (passField.form) { passField.form.submit(); }
  else { report(false, 'مش لاقي زر تسجيل الدخول في صفحة TP-Link.'); return; }

  var tries = 0;
  var timer = setInterval(function () {
    tries++;
    if (alreadyLoggedIn()) {
      clearInterval(timer);
      report(true, 'تم الدخول');
    } else if (tries > 20) {
      clearInterval(timer);
      report(false, 'ما تأكدتش من نجاح الدخول — راجع صفحة الراوتر وكلمة المرور.');
    }
  }, 500);
})();
