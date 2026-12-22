/* ============================================================
   زر الدعم الفني العائم: دائري، بيتسحب بالماوس، وبيفتح بيانات
   التواصل (واتساب واتصال). الرقم الوحيد: 01550222550.
   بيتحمّل على كل صفحة، فمش محتاج أي HTML في الصفحات.
   ============================================================ */
(function () {
  'use strict';

  var DISPLAY = '01550222550';          // كما يظهر في مصر
  var WA = 'https://wa.me/201550222550'; // واتساب بالكود الدولي
  var TEL = 'tel:+201550222550';         // اتصال
  var KEY = 'court-support-button';

  var HEADSET = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"'
    + ' stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'
    + '<path d="M4 14v-2a8 8 0 0 1 16 0v2"/>'
    + '<path d="M4 14h3v5H5.5A1.5 1.5 0 0 1 4 17.5z"/>'
    + '<path d="M20 14h-3v5h1.5a1.5 1.5 0 0 0 1.5-1.5z"/>'
    + '<path d="M12 21h3"/></svg>';
  var WA_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">'
    + '<path d="M12 2a10 10 0 0 0-8.6 15.1L2 22l5-1.3A10 10 0 1 0 12 2zm0 18a8 8 0 0 1-4.1-1.1l-.3-.2-3 .8.8-2.9-.2-.3A8 8 0 1 1 12 20zm4.5-5.7c-.2-.1-1.5-.7-1.7-.8-.2-.1-.4-.1-.6.1l-.6.7c-.1.1-.2.2-.4.1a6.4 6.4 0 0 1-3.2-2.8c-.1-.2 0-.3.1-.4l.4-.5c.1-.2.1-.3 0-.5l-.7-1.7c-.1-.3-.3-.3-.5-.3h-.5c-.2 0-.5.1-.7.4-.3.3-.9 1-.9 2.2s.9 2.5 1 2.6c.1.2 1.7 2.7 4.2 3.6 2 .8 2.5.7 3 .6.4-.1 1.4-.6 1.6-1.1.2-.5.2-1 .1-1.1 0-.1-.2-.2-.4-.3z"/></svg>';
  var PHONE_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">'
    + '<path d="M6.6 10.8c1 2 2.6 3.6 4.6 4.6l1.6-1.6c.2-.2.5-.3.8-.2 1 .3 2 .5 3.1.5.4 0 .8.3.8.8V18c0 .4-.3.8-.8.8A15.8 15.8 0 0 1 5.2 6.8c0-.4.3-.8.8-.8h3.1c.4 0 .8.3.8.8 0 1 .2 2.1.5 3.1.1.3 0 .6-.2.8z"/></svg>';

  function start() {
    if (document.getElementById('spWrap')) return;

    var wrap = document.createElement('div');
    wrap.className = 'sp-wrap';
    wrap.id = 'spWrap';
    wrap.innerHTML =
      '<div class="sp-panel" id="spPanel" hidden>'
      + '<div class="sp-head"><span class="sp-title">الدعم الفني</span>'
      + '<button class="sp-close" type="button" id="spClose" aria-label="إغلاق">&times;</button></div>'
      + '<p class="sp-sub">لو محتاج مساعدة في التسجيل، كلّم المسؤول.</p>'
      + '<a class="sp-row" href="' + WA + '" target="_blank" rel="noopener">'
      + '<span class="sp-ic wa">' + WA_ICON + '</span>'
      + '<span class="sp-txt"><b>واتساب</b><span class="sp-num">' + DISPLAY + '</span></span></a>'
      + '<a class="sp-row" href="' + TEL + '">'
      + '<span class="sp-ic ph">' + PHONE_ICON + '</span>'
      + '<span class="sp-txt"><b>اتصال</b><span class="sp-num">' + DISPLAY + '</span></span></a>'
      + '</div>'
      + '<button class="sp-btn" type="button" id="spBtn" aria-label="الدعم الفني"'
      + ' aria-haspopup="true" aria-expanded="false" title="الدعم الفني">' + HEADSET + '</button>';
    document.body.appendChild(wrap);

    var btn = document.getElementById('spBtn');
    var panel = document.getElementById('spPanel');
    var SIZE = 58;
    var pos = null;

    function clamp(x, y) {
      var maxX = Math.max(6, window.innerWidth - SIZE - 6);
      var maxY = Math.max(6, window.innerHeight - SIZE - 6);
      return { x: Math.min(Math.max(6, x), maxX), y: Math.min(Math.max(6, y), maxY) };
    }

    function place(x, y) {
      pos = clamp(x, y);
      wrap.style.left = pos.x + 'px';
      wrap.style.top = pos.y + 'px';
      wrap.style.right = 'auto';
      wrap.style.bottom = 'auto';
    }

    function load() {
      var saved = null;
      try { saved = JSON.parse(window.localStorage.getItem(KEY) || 'null'); } catch (e) { saved = null; }
      if (saved && typeof saved.x === 'number' && typeof saved.y === 'number') {
        place(saved.x, saved.y);
      } else {
        // الافتراضي: تحت على الشمال، بعيد عن زر الحفظ في نص الصفحة
        place(20, window.innerHeight - SIZE - 24);
      }
    }

    function save() {
      try { window.localStorage.setItem(KEY, JSON.stringify(pos)); } catch (e) { /* التخزين مقفول */ }
    }

    function openPanel() {
      panel.hidden = false;
      btn.setAttribute('aria-expanded', 'true');
      // البانل فوق الزر، ولو مفيش مكان فوق يبقى تحته، وبيتزحزح جوه الشاشة
      var w = panel.offsetWidth || 286;
      var h = panel.offsetHeight || 210;
      var gap = 10;
      var left = pos.x;
      if (left + w > window.innerWidth - 8) left = window.innerWidth - w - 8;
      if (left < 8) left = 8;
      panel.style.left = (left - pos.x) + 'px';
      if (pos.y - gap - h >= 8) {
        panel.classList.remove('below');
        panel.style.top = 'auto';
        panel.style.bottom = (SIZE + gap) + 'px';
      } else {
        panel.classList.add('below');
        panel.style.bottom = 'auto';
        panel.style.top = (SIZE + gap) + 'px';
      }
    }

    function closePanel() {
      panel.hidden = true;
      btn.setAttribute('aria-expanded', 'false');
    }

    var drag = null;
    var moved = false;

    btn.addEventListener('pointerdown', function (e) {
      if (e.button !== undefined && e.button !== 0) return;
      drag = { px: e.clientX, py: e.clientY, x: pos.x, y: pos.y, id: e.pointerId };
      moved = false;
      try { btn.setPointerCapture(e.pointerId); } catch (err) { /* متصفح قديم */ }
      e.preventDefault();
    });

    btn.addEventListener('pointermove', function (e) {
      if (!drag || drag.id !== e.pointerId) return;
      var dx = e.clientX - drag.px;
      var dy = e.clientY - drag.py;
      if (!moved && Math.abs(dx) + Math.abs(dy) < 5) return;
      moved = true;
      place(drag.x + dx, drag.y + dy);
      if (!panel.hidden) openPanel();
    });

    function endDrag(e) {
      if (!drag || drag.id !== e.pointerId) return;
      drag = null;
      if (moved) save();
      else if (panel.hidden) openPanel();
      else closePanel();
    }
    btn.addEventListener('pointerup', endDrag);
    btn.addEventListener('pointercancel', function (e) { if (drag && drag.id === e.pointerId) { drag = null; } });

    btn.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        if (panel.hidden) openPanel(); else closePanel();
      }
    });

    document.getElementById('spClose').addEventListener('click', function (e) {
      e.stopPropagation();
      closePanel();
    });

    document.addEventListener('keydown', function (e) {
      if (e.key === 'Escape' && !panel.hidden) closePanel();
    });

    document.addEventListener('click', function (e) {
      if (panel.hidden) return;
      if (wrap.contains(e.target)) return;
      closePanel();
    });

    window.addEventListener('resize', function () {
      if (!pos) return;
      var before = pos;
      place(pos.x, pos.y);
      if (before.x !== pos.x || before.y !== pos.y) save();
      if (!panel.hidden) openPanel();
    });

    load();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start);
  } else {
    start();
  }
})();
