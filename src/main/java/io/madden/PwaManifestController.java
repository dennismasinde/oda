package io.madden;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Web app manifest, built from {@link ShopConfig} so the installed app carries the shop's own name
 * (SHOP_NAME). All URLs are relative to the manifest, so a context path does not break them.
 */
@RestController
public class PwaManifestController {

    private final ShopConfig shop;

    public PwaManifestController(ShopConfig shop) {
        this.shop = shop;
    }

    @GetMapping(value = "/manifest.webmanifest", produces = "application/manifest+json")
    public ResponseEntity<Map<String, Object>> manifest() {
        String name = shop.name();
        String shortName = name.length() <= 14 ? name : name.substring(0, 14).trim();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "./");
        m.put("name", name);
        m.put("short_name", shortName);
        m.put("description", shop.tagline().isBlank() ? "Order drinks online" : shop.tagline());
        m.put("start_url", "./");
        m.put("scope", "./");
        m.put("display", "standalone");
        m.put("orientation", "portrait");
        m.put("background_color", "#faf7f5");
        m.put("theme_color", "#1d1218");
        m.put("lang", "en");
        m.put("categories", List.of("shopping", "food"));
        m.put("icons", List.of(
                icon("icons/icon-192.png", "192x192", "any"),
                icon("icons/icon-512.png", "512x512", "any"),
                icon("icons/icon-maskable-512.png", "512x512", "maskable")));
        m.put("shortcuts", List.of(
                shortcut("Shop", "./"),
                shortcut("My orders", "orders")));

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(m);
    }

    private static Map<String, Object> icon(String src, String sizes, String purpose) {
        Map<String, Object> i = new LinkedHashMap<>();
        i.put("src", src);
        i.put("sizes", sizes);
        i.put("type", "image/png");
        i.put("purpose", purpose);
        return i;
    }

    private static Map<String, Object> shortcut(String name, String url) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("name", name);
        s.put("url", url);
        return s;
    }
}