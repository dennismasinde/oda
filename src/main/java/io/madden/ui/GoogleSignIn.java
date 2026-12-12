package io.madden.ui;

import com.vaadin.flow.component.UI;

/**
 * Google Identity Services glue, ported from the roose1 project.
 * {@link #install} loads the GSI script once per page and shows the One Tap prompt;
 * {@link #renderButton} draws the classic button into #google-signin-button if present.
 * A successful credential is POSTed to /api/auth/google and the page reloads signed in.
 */
final class GoogleSignIn {
    private GoogleSignIn() {}

    static void install(UI ui, String clientId) {
        if (clientId == null || clientId.isBlank()) return;
        // clientId is passed as a parameter ($0), never string-formatted into the script.
        ui.getPage().executeJs("""
            (function (clientId) {
              if (window.__gsiBootstrapped) { return; }
              window.__gsiBootstrapped = true;
              var tries = 0;

              function showError(msg) {
                console.error('[GoogleSignIn] ' + msg);
                var el = document.getElementById('google-signin-button');
                if (el && !el.querySelector('iframe')) { el.classList.add('google-signin-error'); el.textContent = msg; }
              }

              function onCredential(response) {
                fetch('/api/auth/google', {
                  method: 'POST',
                  credentials: 'same-origin',
                  headers: {'Content-Type': 'application/json'},
                  body: JSON.stringify({credential: response.credential})
                }).then(function (r) {
                  if (!r.ok) {
                    return r.json().catch(function () { return {}; }).then(function (j) {
                      throw new Error(j.message || ('HTTP ' + r.status));
                    });
                  }
                  return r.json();
                }).then(function () {
                  window.location.reload();
                }).catch(function (e) { showError('Google sign-in failed: ' + e.message); });
              }

              window.__gsiRenderButton = function () {
                var btn = document.getElementById('google-signin-button');
                if (!btn || !window.__gsiReady) { return false; }
                if (btn.dataset.rendered) { return true; }
                google.accounts.id.renderButton(btn, {theme: 'outline', size: 'large', width: 300, text: 'continue_with'});
                btn.dataset.rendered = '1';
                return true;
              };

              function init() {
                if (!(window.google && google.accounts && google.accounts.id)) {
                  if (++tries < 100) { setTimeout(init, 150); }
                  else { showError('Could not load Google Sign-In. Check your connection or disable ad/privacy blockers.'); }
                  return;
                }
                google.accounts.id.initialize({
                  client_id: clientId, callback: onCredential,
                  auto_select: false, cancel_on_tap_outside: false, itp_support: true
                });
                window.__gsiReady = true;
                google.accounts.id.prompt();      // One Tap
                window.__gsiRenderButton();
              }

              if (!(window.google && google.accounts && google.accounts.id) && !document.getElementById('gsi-client-script')) {
                var s = document.createElement('script');
                s.id = 'gsi-client-script';
                s.src = 'https://accounts.google.com/gsi/client';
                s.async = true; s.defer = true;
                s.onerror = function () { showError('Could not load Google Sign-In (blocked by network or an extension).'); };
                document.head.appendChild(s);
              }
              init();
            })($0);
            """, clientId);
    }

    /** Safe to call any time after install(); retries until the GSI script is ready. */
    static void renderButton(UI ui) {
        ui.getPage().executeJs("""
            (function r(n) {
              if (window.__gsiRenderButton && window.__gsiRenderButton()) { return; }
              if (n < 80) { setTimeout(function () { r(n + 1); }, 150); }
            })(0);
            """);
    }
}
