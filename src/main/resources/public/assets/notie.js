/*! notie 4.3.1 | MIT | https://github.com/jaredreich/notie */
(function(global, factory) {
    if (typeof exports === 'object' && typeof module !== 'undefined') {
        module.exports = factory();
    } else if (typeof define === 'function' && define.amd) {
        define(factory);
    } else {
        global.notie = factory();
    }
}(this, function() {
    'use strict';

    var doc = document;
    var win = window;

    var CONTAINER_CLASS = 'notie-container';
    var OVERLAY_CLASS   = 'notie-overlay';

    /* ── internal timers ── */
    var alertTimer = null;

    /* ── helpers ── */
    function getContainer() {
        return doc.querySelector('.' + CONTAINER_CLASS);
    }

    function getOverlay() {
        return doc.querySelector('.' + OVERLAY_CLASS);
    }

    function setTransition(el, value) {
        el.style.transition         = value || '';
        el.style.WebkitTransition   = value || '';
        el.style.MozTransition      = value || '';
        el.style.OTransition        = value || '';
    }

    /* ── hide helpers ── */
    function hideAlert() {
        var el = getContainer();
        if (!el) { return; }
        setTransition(el, 'top 0.3s');
        el.style.top = -el.offsetHeight + 'px';
        setTimeout(function() {
            if (el && el.parentNode) { el.parentNode.removeChild(el); }
        }, 350);
    }

    function hideOverlay() {
        var ov = getOverlay();
        if (!ov) { return; }
        setTransition(ov, 'opacity 0.3s');
        ov.style.opacity = '0';
        setTimeout(function() {
            if (ov && ov.parentNode) { ov.parentNode.removeChild(ov); }
        }, 350);
    }

    function hideAll() {
        hideAlert();
        hideOverlay();
    }

    /* ── show overlay ── */
    function showOverlay(clickCallback) {
        var ov = getOverlay();
        if (!ov) {
            ov = doc.createElement('div');
            ov.className = OVERLAY_CLASS;
            doc.body.appendChild(ov);
        }
        ov.style.transition       = 'none';
        ov.style.WebkitTransition = 'none';
        ov.style.opacity          = '0';
        /* force reflow */
        /*jshint expr:true*/ ov.offsetHeight; /*jshint expr:false*/
        setTransition(ov, 'opacity 0.3s');
        ov.style.opacity = '0.5';
        ov.onclick = clickCallback || null;
    }

    /* ── build and show the top bar ── */
    function showBar(type, text, buttonText, time, buttonCallback) {
        /* remove existing bar */
        var existing = getContainer();
        if (existing) {
            if (alertTimer) { clearTimeout(alertTimer); alertTimer = null; }
            existing.parentNode.removeChild(existing);
        }

        var container = doc.createElement('div');
        container.className = CONTAINER_CLASS;

        var bg = doc.createElement('div');
        bg.className = 'notie-background notie-background-' + type;

        var textEl = doc.createElement('span');
        textEl.className = 'notie-text notie-text-' + type;
        textEl.innerHTML = text;
        bg.appendChild(textEl);

        if (buttonText) {
            var btn = doc.createElement('span');
            btn.className = 'notie-button notie-button-' + type;
            btn.innerHTML = buttonText;
            btn.onclick = function() {
                hideAll();
                if (buttonCallback) { buttonCallback(); }
            };
            bg.appendChild(btn);
        }

        container.appendChild(bg);
        doc.body.insertBefore(container, doc.body.firstChild);

        /* animate in */
        container.style.transition       = 'none';
        container.style.WebkitTransition = 'none';
        container.style.top = -container.offsetHeight + 'px';
        /* force reflow */
        /*jshint expr:true*/ container.offsetHeight; /*jshint expr:false*/
        setTransition(container, 'top 0.3s');
        container.style.top = '0px';

        /* auto-dismiss */
        if (time && time > 0) {
            alertTimer = setTimeout(function() { hideAlert(); }, time * 1000);
        }

        return container;
    }

    /* ══════════════════════════════════════════
       PUBLIC API
    ══════════════════════════════════════════ */

    /**
     * notie.alert({ type, text, time, stay })
     * type: 1=success, 2=warning, 3=error/info, 4=info, 5=neutral
     */
    function alert(options) {
        if (!options) { return; }
        var type = parseInt(options.type, 10) || 1;
        var text = options.text  || '';
        var time = (options.stay === true) ? 0 : (options.time !== undefined ? options.time : 3);
        showBar(type, text, null, time, null);
    }

    /**
     * notie.confirm({ text, submitText, cancelText, submitCallback, cancelCallback })
     */
    function confirm(options) {
        if (!options) { return; }
        var text            = options.text            || 'Are you sure?';
        var submitText      = options.submitText      || 'Yes';
        var cancelText      = options.cancelText      || 'Cancel';
        var submitCallback  = options.submitCallback  || function() {};
        var cancelCallback  = options.cancelCallback  || function() {};

        /* overlay dismisses as cancel */
        showOverlay(function() {
            hideAll();
            cancelCallback();
        });

        var container = showBar(5, text, null, 0, null);
        /* mark as confirm so CSS makes it full-width */
        container.className += ' notie-container--confirm';
        var bg = container.querySelector('.notie-background');

        /* submit button */
        var submitBtn = doc.createElement('span');
        submitBtn.className = 'notie-button notie-button-5';
        submitBtn.innerHTML = submitText;
        submitBtn.onclick = function() {
            hideAll();
            submitCallback();
        };
        bg.appendChild(submitBtn);

        /* cancel button */
        var cancelBtn = doc.createElement('span');
        cancelBtn.className = 'notie-button notie-button-5 notie-button-cancel';
        cancelBtn.innerHTML = cancelText;
        cancelBtn.onclick = function() {
            hideAll();
            cancelCallback();
        };
        bg.appendChild(cancelBtn);
    }

    /**
     * notie.force  — alias for alert (backward compat)
     */
    function force(options) {
        alert(options);
    }

    return {
        alert:        alert,
        force:        force,
        confirm:      confirm,
        hideAlerts:   hideAlert,
        hideOverlay:  hideOverlay,
        hide:         hideAll
    };
}));
