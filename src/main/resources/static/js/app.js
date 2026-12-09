/* IIUC UMS - small progressive enhancements (no inline scripts anywhere: CSP script-src 'self'). */
(function () {
    'use strict';

    // 1. Logo placeholder: if the configured logo file is missing, show the bundled emblem.
    function useFallback(img) {
        var fallback = img.getAttribute('data-fallback');
        if (fallback && img.getAttribute('src') !== fallback) {
            img.setAttribute('src', fallback);
        }
    }
    document.querySelectorAll('img[data-fallback]').forEach(function (img) {
        if (img.complete && img.naturalWidth === 0) {
            useFallback(img);
        } else {
            img.addEventListener('error', function () { useFallback(img); }, { once: true });
        }
    });

    // 2. On phones/tablets, close the expanded public menu after a link is tapped.
    var menu = document.getElementById('mainNavMenu');
    if (menu && window.bootstrap) {
        menu.querySelectorAll('a').forEach(function (link) {
            link.addEventListener('click', function () {
                if (menu.classList.contains('show')) {
                    window.bootstrap.Collapse.getOrCreateInstance(menu).hide();
                }
            });
        });
    }

    // 3. Hide the thin contact strip once the user scrolls (two thresholds avoid flicker).
    var header = document.querySelector('.site-header');
    if (header) {
        var onScroll = function () {
            if (window.scrollY > 120) {
                header.classList.add('scrolled');
            } else if (window.scrollY < 40) {
                header.classList.remove('scrolled');
            }
        };
        window.addEventListener('scroll', onScroll, { passive: true });
        onScroll();
    }

    // 4. Show / hide password: <button data-toggle-password="inputId">
    document.querySelectorAll('[data-toggle-password]').forEach(function (button) {
        button.addEventListener('click', function () {
            var input = document.getElementById(button.getAttribute('data-toggle-password'));
            if (!input) { return; }
            var show = input.type === 'password';
            input.type = show ? 'text' : 'password';
            button.setAttribute('aria-label', show ? 'Hide password' : 'Show password');
            var icon = button.querySelector('i');
            if (icon) {
                icon.classList.toggle('bi-eye', !show);
                icon.classList.toggle('bi-eye-slash', show);
            }
        });
    });

    // 5. Client-side validation for forms marked .needs-validation (the server validates again).
    document.querySelectorAll('form.needs-validation').forEach(function (form) {
        form.addEventListener('submit', function (event) {
            if (!form.checkValidity()) {
                event.preventDefault();
                event.stopImmediatePropagation();
            }
            form.classList.add('was-validated');
        });
    });

    // 6. Confirmation dialog for sensitive actions: <form data-confirm="Question?">
    var modalEl = document.getElementById('confirmModal');
    if (modalEl && window.bootstrap) {
        var modal = window.bootstrap.Modal.getOrCreateInstance(modalEl);
        var body = document.getElementById('confirmModalBody');
        var ok = document.getElementById('confirmModalOk');
        var pendingForm = null;

        document.querySelectorAll('form[data-confirm]').forEach(function (form) {
            form.addEventListener('submit', function (event) {
                if (form.dataset.confirmed === 'true') {
                    return; // already confirmed: let it submit
                }
                event.preventDefault();
                if (!form.checkValidity()) {          // e.g. reason missing
                    form.reportValidity();
                    return;
                }
                pendingForm = form;
                body.textContent = form.getAttribute('data-confirm'); // textContent: no HTML injection
                modal.show();
            });
        });

        ok.addEventListener('click', function () {
            if (pendingForm) {
                pendingForm.dataset.confirmed = 'true';
                ok.disabled = true;                     // prevent double submission
                pendingForm.requestSubmit ? pendingForm.requestSubmit() : pendingForm.submit();
            }
        });
        modalEl.addEventListener('hidden.bs.modal', function () {
            if (pendingForm && pendingForm.dataset.confirmed !== 'true') {
                pendingForm = null;
            }
        });
    }

    // 7. <select data-autosubmit> submits its form on change (semester pickers, filters)
    document.querySelectorAll('select[data-autosubmit]').forEach(function (select) {
        select.addEventListener('change', function () {
            if (select.form) { select.form.submit(); }
        });
    });

    // 8. <button data-print> opens the browser print dialog ("Save as PDF")
    document.querySelectorAll('[data-print]').forEach(function (button) {
        button.addEventListener('click', function () { window.print(); });
    });

    // 9. Attendance sheet: "mark all" buttons set every radio in the sheet to one status
    document.querySelectorAll('[data-mark-all]').forEach(function (button) {
        button.addEventListener('click', function () {
            var value = button.getAttribute('data-mark-all');
            document.querySelectorAll('input[type=radio][value="' + value + '"]').forEach(function (r) { r.checked = true; });
        });
    });
})();
