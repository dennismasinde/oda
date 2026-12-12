package io.madden.shop;

import io.madden.ShopConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Daily window in which online orders are accepted (Nairobi time). Alcohol sales and delivery are usually
 * limited to set hours, and the rules differ by county, so this is configuration, not code:
 * {@code shop.trading.open}, {@code shop.trading.close} (HH:mm; a close earlier than the open means
 * "after midnight") and {@code shop.trading.enforce}. Open equal to close means round the clock.
 */
@Component
public class TradingHours {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final LocalTime open;
    private final LocalTime close;
    private final boolean enforce;

    public TradingHours(@Value("${shop.trading.open:09:00}") String open,
                        @Value("${shop.trading.close:22:00}") String close,
                        @Value("${shop.trading.enforce:true}") boolean enforce) {
        this.open = LocalTime.parse(open.trim());
        this.close = LocalTime.parse(close.trim());
        this.enforce = enforce;
    }

    public boolean isOpenNow() { return isOpen(ZonedDateTime.now(ShopConfig.ZONE).toLocalTime()); }

    public boolean isOpen(LocalTime now) {
        if (!enforce || open.equals(close)) return true;
        if (open.isBefore(close)) return !now.isBefore(open) && now.isBefore(close);
        return !now.isBefore(open) || now.isBefore(close);      // overnight window, e.g. 18:00 to 02:00
    }

    /** "09:00 to 22:00", or "all day" when there is no limit. */
    public String describe() {
        return !enforce || open.equals(close) ? "all day" : open.format(HM) + " to " + close.format(HM);
    }
}
