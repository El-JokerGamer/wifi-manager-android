// ============================================================
// إجراءات التحكم على صفحات الراوتر (حظر، مواعيد، سرعة)
// ------------------------------------------------------------
// تنبيه صريح: روابط الصفحات وأسماء الحقول تختلف حسب الفيرموير.
// الدوال دي بتحاول تملأ الحقول الشائعة وتضغط حفظ، ولو ما قدرتش
// بتبلّغ التطبيق عشان يعرض الصفحة للمستخدم يأكد بنفسه.
// حصص الجيجات لا تُفرض من هنا: الراوتران مفيهمش عدّاد جيجات
// لكل جهاز، فهي متابعة داخل التطبيق فقط.
// ============================================================
window.WifiActions = (function () {
  function report(ok, msg) {
    if (window.AndroidBridge) AndroidBridge.onActionResult(ok, msg);
  }
  function findFirst(selectors) {
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el) return el;
    }
    return null;
  }
  function setValue(el, value) {
    if (!el) return false;
    el.focus();
    el.value = value;
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  }
  function clickSave() {
    var btn = findFirst([
      '#btnApply', '#apply', '#save', '#btnSave', '#button',
      'input[value*="Apply"]', 'input[value*="Save"]',
      'button[type="submit"]', 'input[type="submit"]'
    ]);
    if (btn) { btn.click(); return true; }
    return false;
  }
  function waitForPage(callback) {
    var tries = 0;
    var timer = setInterval(function () {
      tries++;
      if (document.readyState === 'complete' || tries > 16) {
        clearInterval(timer);
        callback();
      }
    }, 400);
  }

  // حظر/فك حظر جهاز بالـ MAC من صفحة الفلترة أو التحكم الأبوي
  function setBlocked(mac, block, router) {
    waitForPage(function () {
      var macField = findFirst([
        '#txtMac', '#mac', '#MacAddress', '#txt_MacAddress',
        'input[name*="mac" i]', 'input[name*="Mac"]',
        'input[placeholder*="MAC" i]'
      ]);
      if (!macField) {
        report(false, 'مش لاقي حقل MAC في صفحة ' + router + ' — أكمل الحظر يدويًا من الصفحة الظاهرة.');
        return;
      }
      setValue(macField, mac);
      // بعض الواجهات فيها قائمة وضع (حظر/سماح)
      var mode = findFirst(['select[name*="mode" i]', 'select[name*="action" i]', '#selMode']);
      if (mode) {
        for (var i = 0; i < mode.options.length; i++) {
          var t = mode.options[i].text.toLowerCase();
          if ((block && (t.indexOf('block') >= 0 || t.indexOf('deny') >= 0 || t.indexOf('حظر') >= 0)) ||
              (!block && (t.indexOf('allow') >= 0 || t.indexOf('permit') >= 0 || t.indexOf('سماح') >= 0))) {
            mode.selectedIndex = i;
            mode.dispatchEvent(new Event('change', { bubbles: true }));
            break;
          }
        }
      }
      if (clickSave()) {
        report(true, (block ? 'تم إرسال حظر ' : 'تم إرسال فك حظر ') + mac + ' — تأكد من ظهوره في قائمة الراوتر.');
      } else {
        report(false, 'ملّيت حقل MAC لكن مش لاقي زر الحفظ — اضغط حفظ من الصفحة الظاهرة.');
      }
    });
  }

  // تطبيق مواعيد السماح وحد السرعة قدر الإمكان
  function applyLimits(opts) {
    waitForPage(function () {
      var filled = [];
      var macField = findFirst([
        '#txtMac', '#mac', 'input[name*="mac" i]', 'input[placeholder*="MAC" i]'
      ]);
      if (macField && setValue(macField, opts.mac)) filled.push('MAC');

      var fromField = findFirst([
        '#startTime', '#txtStartTime', 'input[name*="start" i]', 'input[type="time"]'
      ]);
      if (opts.allowFrom && fromField && setValue(fromField, opts.allowFrom)) filled.push('وقت البداية');

      var toField = findFirst([
        '#endTime', '#txtEndTime', 'input[name*="end" i]'
      ]);
      if (opts.allowTo && toField && setValue(toField, opts.allowTo)) filled.push('وقت النهاية');

      var speedField = findFirst([
        '#txtRate', '#rate', 'input[name*="rate" i]', 'input[name*="speed" i]',
        'input[name*="bandwidth" i]'
      ]);
      if (opts.speedMbps > 0 && speedField) {
        // أغلب الواجهات بتطلب السرعة بالكيلوبت
        if (setValue(speedField, String(Math.round(opts.speedMbps * 1024)))) filled.push('حد السرعة');
      }

      if (filled.length === 0) {
        report(false, 'مش لاقي حقول المواعيد/السرعة في صفحة الراوتر الحالية — ظبطها يدويًا من الصفحة الظاهرة.');
        return;
      }
      if (clickSave()) {
        report(true, 'تم ملء وحفظ: ' + filled.join('، ') + ' — تأكد من النتيجة في صفحة الراوتر.');
      } else {
        report(false, 'تم ملء: ' + filled.join('، ') + ' — اضغط حفظ من الصفحة الظاهرة.');
      }
    });
  }

  return { setBlocked: setBlocked, applyLimits: applyLimits };
})();
