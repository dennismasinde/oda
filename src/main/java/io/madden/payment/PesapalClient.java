package io.madden.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thin Pesapal v3 HTTP client (no database access). Flow: submit an order, send the
 * shopper's browser to the returned hosted checkout, then ask Pesapal for the status.
 * NEVER log: consumer key/secret, bearer tokens, phone numbers, emails, names.
 */
@Component
public class PesapalClient {

    private static final Logger log = LoggerFactory.getLogger(PesapalClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    public record BillingAddress(String email, String phone, String firstName, String middleName, String lastName, String line1, String city, String county) {}
    public record SubmitRequest(String reference, String currency, long amount, String description, BillingAddress billing) {}
    public record SubmitResult(String orderTrackingId, String redirectUrl) {}
    public record StatusResult(String merchantReference, String statusDescription, BigDecimal amount, String currency, String confirmationCode) {}

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String consumerKey, consumerSecret, baseUrl, callbackUrl, ipnUrl, defaultPostalCode;

    private volatile String cachedToken;
    private volatile Instant tokenExpiry = Instant.EPOCH;
    private final Object tokenLock = new Object();
    private volatile String cachedIpnId;
    private final Object ipnLock = new Object();

    public PesapalClient(ObjectMapper mapper,
                         @Value("${pesapal.consumer-key:}") String consumerKey,
                         @Value("${pesapal.consumer-secret:}") String consumerSecret,
                         @Value("${pesapal.base-url:https://cybqa.pesapal.com/pesapalv3}") String baseUrl,
                         @Value("${pesapal.callback-url:}") String callbackUrl,
                         @Value("${pesapal.ipn-url:}") String ipnUrl,
                         @Value("${pesapal.default-postal-code:00100}") String defaultPostalCode) {
        this.mapper = mapper;
        this.consumerKey = consumerKey;
        this.consumerSecret = consumerSecret;
        this.baseUrl = baseUrl;
        this.callbackUrl = callbackUrl;
        this.ipnUrl = ipnUrl;
        this.defaultPostalCode = defaultPostalCode == null || defaultPostalCode.isBlank() ? "00100" : defaultPostalCode.trim();
        log.info("Pesapal configured: baseUrl={} ipnUrl={} callbackUrl={} credentialsPresent={}",
                baseUrl, ipnUrl, callbackUrl, !consumerKey.isBlank() && !consumerSecret.isBlank());
    }

    /** Pesapal rejects null or empty billing fields, so send a dash instead. */
    private static String orDash(String v) { return v == null || v.isBlank() ? "-" : v.trim(); }

    public SubmitResult submitOrder(SubmitRequest r) {
        requireConfigured();
        Map<String, Object> billing = new LinkedHashMap<>();
        billing.put("email_address", r.billing().email());
        billing.put("phone_number", r.billing().phone());
        billing.put("country_code", "KE");
        billing.put("first_name", r.billing().firstName());
        billing.put("middle_name", r.billing().middleName());
        billing.put("last_name", r.billing().lastName());
        billing.put("line_1", orDash(r.billing().line1()));
        billing.put("line_2", orDash(r.billing().county()));   // Pesapal rejects an empty second address line
        billing.put("city", orDash(r.billing().city()));
        billing.put("state", orDash(r.billing().county()));
        // Checkout doesn't ask for a postal code (few Kenyan shoppers know theirs), but Pesapal insists on one.
        billing.put("postal_code", defaultPostalCode);
        billing.put("zip_code", defaultPostalCode);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", r.reference());
        payload.put("currency", r.currency());
        payload.put("amount", r.amount());
        payload.put("description", r.description());
        payload.put("callback_url", callbackUrl);
        payload.put("notification_id", ipnId());
        payload.put("billing_address", billing);

        JsonNode data = post("/api/Transactions/SubmitOrderRequest", payload);
        String trackingId = data.path("order_tracking_id").asText("");
        String redirect = data.path("redirect_url").asText("");
        if (trackingId.isBlank() || redirect.isBlank()) {
            String err = data.path("error").path("message").asText("");
            log.warn("Pesapal order rejected: reference={} reason={}", r.reference(), err.isBlank() ? "no checkout URL returned" : err);
            throw new PesapalException(err.isBlank() ? "Pesapal did not return a checkout URL." : err);
        }
        log.info("Pesapal order created: reference={} trackingId={} amount={} {}", r.reference(), trackingId, r.amount(), r.currency());
        return new SubmitResult(trackingId, redirect);
    }

    public StatusResult getStatus(String orderTrackingId) {
        requireConfigured();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/Transactions/GetTransactionStatus?orderTrackingId="
                        + URLEncoder.encode(orderTrackingId, StandardCharsets.UTF_8)))
                .timeout(TIMEOUT)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .GET().build();
        HttpResponse<String> resp = send(req);
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            log.warn("Pesapal status lookup failed: trackingId={} http={}", orderTrackingId, resp.statusCode());
            throw new PesapalException("Could not check the payment status right now.");
        }
        JsonNode d = mapper.readTree(resp.body());
        BigDecimal amount = null;
        String amountText = d.path("amount").asText("");
        if (!amountText.isBlank()) {
            try { amount = new BigDecimal(amountText); } catch (NumberFormatException ignored) { /* treated as missing */ }
        }
        StatusResult result = new StatusResult(d.path("merchant_reference").asText(""),
                d.path("payment_status_description").asText(""), amount,
                d.path("currency").asText(""), d.path("confirmation_code").asText(""));
        log.info("Pesapal status: trackingId={} reference={} status={}", orderTrackingId, result.merchantReference(),
                result.statusDescription().isBlank() ? "<none>" : result.statusDescription());
        return result;
    }

    private String ipnId() {
        if (cachedIpnId != null) return cachedIpnId;
        synchronized (ipnLock) {
            if (cachedIpnId != null) return cachedIpnId;
            if (ipnUrl.isBlank()) throw new PesapalException("PESAPAL_IPN_URL is not configured.");
            HttpRequest list = HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/URLSetup/GetIpnList")).timeout(TIMEOUT)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE).GET().build();
            JsonNode existing = mapper.readTree(send(list).body());
            if (existing.isArray()) {
                for (JsonNode n : existing) {
                    if (ipnUrl.equals(n.path("url").asText(""))) {
                        cachedIpnId = n.path("ipn_id").asText("");
                        if (!cachedIpnId.isBlank()) return cachedIpnId;
                    }
                }
            }
            JsonNode registered = post("/api/URLSetup/RegisterIPN", Map.of("url", ipnUrl, "ipn_notification_type", "GET"));
            String id = registered.path("ipn_id").asText("");
            if (id.isBlank()) throw new PesapalException("Could not register the Pesapal IPN URL.");
            cachedIpnId = id;
            log.info("Pesapal IPN registered: ipnId={} url={}", id, ipnUrl);
            return id;
        }
    }

    private JsonNode post(String path, Map<String, Object> payload) {
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(baseUrl + path)).timeout(TIMEOUT)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload))).build();
        HttpResponse<String> resp = send(req);
        JsonNode root = mapper.readTree(resp.body());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            log.warn("Pesapal API call failed: path={} http={} message={}", path, resp.statusCode(), root.path("message").asText(""));
            throw new PesapalException(root.path("message").asText("Pesapal request failed."));
        }
        return root;
    }

    private String accessToken() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpiry)) return cachedToken;
        synchronized (tokenLock) {
            if (cachedToken != null && Instant.now().isBefore(tokenExpiry)) return cachedToken;
            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(baseUrl + "/api/Auth/RequestToken")).timeout(TIMEOUT)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(
                            Map.of("consumer_key", consumerKey, "consumer_secret", consumerSecret)))).build();
            HttpResponse<String> resp = send(req);
            JsonNode root = mapper.readTree(resp.body());
            String token = root.path("token").asText("");
            if (resp.statusCode() < 200 || resp.statusCode() >= 300 || token.isBlank()) {
                log.error("Pesapal authentication failed: http={} baseUrl={} (check the key/secret match this base URL)", resp.statusCode(), baseUrl);
                throw new PesapalException("Could not authenticate with Pesapal.");
            }
            cachedToken = token;
            tokenExpiry = Instant.now().plusSeconds(270); // tokens live ~5 minutes
            return token;
        }
    }

    private HttpResponse<String> send(HttpRequest req) {
        try {
            return http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PesapalException("Interrupted while contacting Pesapal.", e);
        } catch (IOException e) {
            throw new PesapalException("Could not reach Pesapal.", e);
        }
    }

    private void requireConfigured() {
        if (consumerKey.isBlank() || consumerSecret.isBlank()) {
            throw new PesapalException("Pesapal is not configured. Set PESAPAL_CONSUMER_KEY and PESAPAL_CONSUMER_SECRET.");
        }
        if (callbackUrl.isBlank()) throw new PesapalException("PESAPAL_CALLBACK_URL is not configured.");
    }
}
