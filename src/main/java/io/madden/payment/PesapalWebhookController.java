package io.madden.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 *  - /api/pesapal/ipn:      server-to-server, fires even if the shopper closes the tab.
 *  - /api/pesapal/callback: the shopper's browser is sent here when they leave Pesapal's checkout.
 * Both just trigger a verified status check, so forged requests can't mark anything paid.
 */
@RestController
@RequestMapping("/api/pesapal")
public class PesapalWebhookController {

    private static final Logger log = LoggerFactory.getLogger(PesapalWebhookController.class);
    private static final String TRACKING_ID = "[A-Za-z0-9-]{8,64}";

    private final PaymentService payments;

    public PesapalWebhookController(PaymentService payments) { this.payments = payments; }

    @GetMapping("/ipn")
    public ResponseEntity<?> ipn(@RequestParam("OrderTrackingId") String trackingId,
                                 @RequestParam("OrderMerchantReference") String reference,
                                 @RequestParam(value = "OrderNotificationType", defaultValue = "IPNCHANGE") String type) {
        if (!trackingId.matches(TRACKING_ID)) return ResponseEntity.badRequest().build();
        log.info("Pesapal IPN: type={} trackingId={} reference={}", type, trackingId, reference);
        try {
            payments.refresh(trackingId);
        } catch (PesapalException e) {
            log.warn("IPN status check failed, Pesapal should retry: trackingId={} reason={}", trackingId, e.getMessage());
            return ResponseEntity.status(500).body(Map.of("status", 500));
        }
        // Pesapal expects this echo shape to treat the IPN as delivered.
        return ResponseEntity.ok(Map.of("orderNotificationType", type, "orderTrackingId", trackingId,
                "orderMerchantReference", reference, "status", 200));
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam("OrderTrackingId") String trackingId) {
        String target = "/orders";
        if (trackingId.matches(TRACKING_ID)) {
            try {
                PaymentService.Outcome o = payments.refresh(trackingId);
                if (o.orderNumber() != null) {
                    target = "/order/" + URLEncoder.encode(o.orderNumber(), StandardCharsets.UTF_8) + "?from=pesapal";
                }
            } catch (PesapalException e) {
                log.warn("Callback status check failed: trackingId={} reason={}", trackingId, e.getMessage());
                String number = payments.orderNumberForTrackingId(trackingId);
                if (number != null) target = "/order/" + URLEncoder.encode(number, StandardCharsets.UTF_8) + "?from=pesapal";
            }
        }
        return ResponseEntity.status(302).location(URI.create(target)).build();
    }
}
