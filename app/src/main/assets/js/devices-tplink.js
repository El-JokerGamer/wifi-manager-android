// ============================================================
// استخراج الأجهزة المتصلة — TP-Link TD-W8961N
// الصفحات المستهدفة: DHCP Clients List وWireless Statistics
// الشائعة في TD-W8961N (تُفتح من التطبيق بالترتيب).
// ------------------------------------------------------------
// بيستخرج قائمة الأجهزة المتصلة من صفحة الراوتر الحالية
// (جداول HTML + كل الإطارات frames + نص الصفحة + متغيرات JS)
// ويرجعها للتطبيق عبر AndroidBridge.onDevicesResult(JSON).
// لكل جهاز: الاسم (إن وجد)، MAC، IP، نوع الاتصال إن أمكن.
// تنبيه: شكل الصفحات بيختلف حسب الفيرموير، عشان كده الاستخراج
// مرن وبيعتمد على أنماط MAC/IP كبديل لو الجداول اختلفت.
// ============================================================
(function () {
  var MAC_ALL = /\b([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\b/g;
  var MAC_ONE = /\b([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\b/;
  var IP_ONE = /\b(?:\d{1,3}\.){3}\d{1,3}\b/;

  function normMac(m) { return m.replace(/-/g, ':').toUpperCase(); }
  function clean(s) { return (s || '').replace(/\s+/g, ' ').trim(); }

  function connType(text) {
    var t = (text || '').toLowerCase();
    if (/5g|5ghz/.test(t)) return 'Wi-Fi 5G';
    if (/2\.4g|2\.4ghz|wlan|wi-?fi|wireless|لاسلكي/.test(t)) return 'Wi-Fi';
    if (/lan|ethernet|wired|سلكي/.test(t)) return 'سلكي LAN';
    return '';
  }

  function collectDocs(win, out, depth) {
    try { if (win.document) out.push(win.document); } catch (e) {}
    if (depth > 3) return;
    try {
      for (var i = 0; i < win.frames.length; i++) {
        collectDocs(win.frames[i], out, depth + 1);
      }
    } catch (e) {}
  }

  function extract() {
    var byMac = {};
    function add(name, mac, ip, conn) {
      if (!mac) return;
      mac = normMac(mac);
      if (mac === '00:00:00:00:00:00' || mac === 'FF:FF:FF:FF:FF:FF') return;
      var cur = byMac[mac] || { name: '', mac: mac, ip: '', connection: '' };
      name = clean(name);
      if (name && !cur.name && name.length <= 60) cur.name = name;
      if (ip && !cur.ip) cur.ip = ip;
      if (conn && !cur.connection) cur.connection = conn;
      byMac[mac] = cur;
    }

    var docs = [];
    collectDocs(window, docs, 0);

    docs.forEach(function (doc) {
      // 1) صفوف الجداول: الاسم + MAC + IP من نفس الصف
      var rows = doc.querySelectorAll('tr');
      rows.forEach(function (row) {
        var cells = [];
        row.querySelectorAll('td, th').forEach(function (c) {
          cells.push(clean(c.innerText || c.textContent));
        });
        var text = cells.join(' | ');
        var macMatch = text.match(MAC_ONE);
        if (!macMatch) return;
        var ip = (text.match(IP_ONE) || [''])[0];
        var name = '';
        for (var i = 0; i < cells.length; i++) {
          var c = cells[i];
          if (!c || MAC_ONE.test(c) || IP_ONE.test(c)) continue;
          if (/^\d+$/.test(c)) continue;
          if (/^(mac|ip|host ?name|device|status|الاسم|الجهاز|الحالة)$/i.test(c)) continue;
          name = c;
          break;
        }
        add(name, macMatch[0], ip, connType(text));
      });

      // 2) نص الصفحة كله (بيغطي الصفحات النصية وصيغ البيانات الخام)
      var bodyText = clean(doc.body ? (doc.body.innerText || doc.body.textContent || '') : '');
      (bodyText.match(MAC_ALL) || []).forEach(function (mac) {
        var idx = bodyText.indexOf(mac);
        var around = bodyText.substring(Math.max(0, idx - 120), idx + 160);
        add('', mac, (around.match(IP_ONE) || [''])[0], connType(around));
      });

      // 3) متغيرات JavaScript داخل الصفحة (شائعة في واجهات هواوي)
      doc.querySelectorAll('script').forEach(function (s) {
        var t = s.textContent || '';
        (t.match(MAC_ALL) || []).forEach(function (mac) {
          var idx = t.indexOf(mac);
          var around = t.substring(Math.max(0, idx - 220), idx + 220);
          var ip = (around.match(IP_ONE) || [''])[0];
          var quoted = around.match(/"([^"]{2,40})"|'([^']{2,40})'/g) || [];
          var name = '';
          for (var i = 0; i < quoted.length; i++) {
            var q = quoted[i].replace(/["']/g, '');
            if (!MAC_ONE.test(q) && !IP_ONE.test(q) && !/^\d+$/.test(q)) { name = q; break; }
          }
          add(name, mac, ip, connType(around));
        });
      });
    });

    return Object.keys(byMac).map(function (k) { return byMac[k]; });
  }

  // الصفحة ممكن تحمّل البيانات بعد شوية (AJAX) — بنحاول كذا مرة
  var tries = 0;
  var timer = setInterval(function () {
    tries++;
    var devices = extract();
    if (devices.length > 0 || tries >= 8) {
      clearInterval(timer);
      if (window.AndroidBridge && AndroidBridge.onDevicesResult) {
        AndroidBridge.onDevicesResult(JSON.stringify(devices));
      }
    }
  }, 700);
})();
