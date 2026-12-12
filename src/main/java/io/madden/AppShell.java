package io.madden;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.component.page.Viewport;
import com.vaadin.flow.component.page.Inline;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.theme.aura.Aura;

@StyleSheet(Aura.STYLESHEET)
@StyleSheet("styles.css") // Your custom styles
@Push
@Viewport("width=device-width, initial-scale=1, viewport-fit=cover")
public class AppShell implements AppShellConfigurator {

    /**
     * Installable web app (PWA): manifest, icons, theme colour and a small service worker.
     * The manifest comes from {@link PwaManifestController}; the worker and icons are static files.
     */
    @Override
    public void configurePage(AppShellSettings settings) {
        settings.addLink("manifest", "manifest.webmanifest");
        settings.addFavIcon("icon", "icons/icon-192.png", "192x192");
        settings.addLink("apple-touch-icon", "icons/apple-touch-icon.png");
        settings.addMetaTag("theme-color", "#1d1218");
        settings.addMetaTag("mobile-web-app-capable", "yes");
        settings.addMetaTag("apple-mobile-web-app-capable", "yes");
        settings.addMetaTag("apple-mobile-web-app-status-bar-style", "black-translucent");
        settings.addInlineWithContents(Inline.Position.APPEND, """
                if ('serviceWorker' in navigator) {
                  window.addEventListener('load', function () {
                    navigator.serviceWorker.register('oda-sw.js').catch(function (e) {
                      console.warn('[pwa] service worker not registered', e);
                    });
                  });
                }
                """, Inline.Wrapping.JAVASCRIPT);
    }
}