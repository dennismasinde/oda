package io.madden;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

/** Who we are: name, currency and the contact details shown to customers. */
@Component
public class ShopConfig {

    /** The shop's clock. Trading hours and "today" are always in this zone. */
    public static final ZoneId ZONE = ZoneId.of("Africa/Nairobi");

    private final String name, currency, tagline, address, phone, hours, region;
    private final int minAge;

    @Autowired
    public ShopConfig(@Value("${shop.name:Oda}") String name,
                      @Value("${shop.currency:KES}") String currency,
                      @Value("${shop.tagline:Drinks delivered, responsibly.}") String tagline,
                      @Value("${shop.address:}") String address,
                      @Value("${shop.phone:}") String phone,
                      @Value("${shop.hours:}") String hours,
                      @Value("${shop.region:Nairobi}") String region,
                      @Value("${shop.min-age:18}") int minAge) {
        this.name = name;
        this.currency = currency;
        this.tagline = tagline;
        this.address = address;
        this.phone = phone;
        this.hours = hours;
        this.region = region;
        this.minAge = minAge;
    }

    /** Convenience for tests. */
    public ShopConfig(String name, String currency) {
        this(name, currency, "", "", "", "", "Nairobi", 18);
    }

    public static LocalDate today() { return LocalDate.now(ZONE); }

    public String name() { return name; }
    public String currency() { return currency; }
    public String tagline() { return tagline; }
    public String address() { return address; }
    public String phone() { return phone; }
    public String hours() { return hours; }
    /** County/region sent to Pesapal as the billing state. */
    public String region() { return region; }
    /** Legal minimum age to buy alcohol. */
    public int minAge() { return minAge; }

    /** e.g. "KES 1,250" */
    public String money(long amount) {
        return currency + " " + String.format(Locale.ENGLISH, "%,d", amount);
    }
}
