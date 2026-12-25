package com.fincore.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Twilio REST SMS strategy implementing {@link NotificationProvider} using Java 17's {@link HttpClient}.
 *
 * <p><b>Previous Flow:</b> Checked via {@link #isConfigured()} and invoked by
 * {@link NotificationService#executeDelivery} when SMS provider mode is {@code TWILIO}.
 *
 * <p><b>Current Responsibility:</b> Sends SMS messages directly to Twilio's Messages REST endpoint
 * with zero extra SDK dependency using Java's built-in {@link HttpClient} (5s connect timeout,
 * 8s request timeout), HTTP Basic Auth, URL-encoded form parameters, and regex-based JSON parsing
 * to extract Twilio's message {@code sid} or structured error {@code code}/{@code message}.
 *
 * <p><b>Next Flow:</b> Performs an HTTPS {@code POST} to
 * {@code https://api.twilio.com/2010-04-01/Accounts/{sid}/Messages.json} and returns a normalized
 * {@link DeliveryResult} back to {@link NotificationService#dispatchSingle}.
 */
@Component
public class TwilioSmsProvider implements NotificationProvider {

    private static final Logger log = LoggerFactory.getLogger(TwilioSmsProvider.class);
    private static final Pattern SID_PATTERN = Pattern.compile("\"sid\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ERR_CODE_PATTERN = Pattern.compile("\"code\"\\s*:\\s*(\\d+)");
    private static final Pattern ERR_MSG_PATTERN = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final String accountSid;
    private final String authToken;
    private final String fromNumber;
    private final String defaultCountryCode;

    public TwilioSmsProvider(
            @Value("${fincore.notification.sms.twilio.account-sid:}") String accountSid,
            @Value("${fincore.notification.sms.twilio.auth-token:}") String authToken,
            @Value("${fincore.notification.sms.twilio.from-number:}") String fromNumber,
            @Value("${fincore.notification.sms.default-country-code:+91}") String defaultCountryCode) {
        this.accountSid = accountSid;
        this.authToken = authToken;
        this.fromNumber = fromNumber;
        this.defaultCountryCode = defaultCountryCode;
    }

    @Override
    public String getChannel() {
        return "SMS";
    }

    @Override
    public String getProviderName() {
        return "TWILIO";
    }

    @Override
    public boolean isConfigured() {
        return !accountSid.isBlank() && !authToken.isBlank() && !fromNumber.isBlank();
    }

    // Sends an SMS via Twilio's form-encoded REST API using Basic Auth and parses sid/error from JSON.
    @Override
    public DeliveryResult send(Long customerId, String recipient, String subject, String plainBody, String htmlBody) {
        if (!isConfigured()) {
            return DeliveryResult.fail("TWILIO",
                    "Twilio credentials missing. Set FINCORE_TWILIO_SID, FINCORE_TWILIO_AUTH_TOKEN, and FINCORE_TWILIO_FROM.");
        }

        try {
            String to = normalizePhone(recipient);
            String url = "https://api.twilio.com/2010-04-01/Accounts/" + accountSid + "/Messages.json";
            String form = "To=" + encode(to)
                    + "&From=" + encode(fromNumber)
                    + "&Body=" + encode(plainBody);
            String basicAuth = Base64.getEncoder()
                    .encodeToString((accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("Authorization", "Basic " + basicAuth)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                String sid = extractSid(response.body());
                log.info("Twilio SMS delivered for customerId={} sid={}", customerId, sid);
                return DeliveryResult.ok("TWILIO", sid);
            }

            String details = extractTwilioError(response.body());
            log.warn("Twilio SMS failed for customerId={} status={} detail={}", customerId, response.statusCode(), details);
            return DeliveryResult.fail("TWILIO", "Twilio HTTP " + response.statusCode() + (details.isEmpty() ? "" : " — " + details));
        } catch (Exception ex) {
            log.warn("Twilio SMS error for customerId={}: {}", customerId, ex.getMessage());
            return DeliveryResult.fail("TWILIO", truncate(ex.getMessage(), 450));
        }
    }

    // Strips formatting characters and prepends defaultCountryCode (e.g., +91) when not in E.164 format.
    private String normalizePhone(String phone) {
        String trimmed = phone == null ? "" : phone.trim().replaceAll("[\\s\\-()]", "");
        if (trimmed.startsWith("+")) {
            return trimmed;
        }
        return defaultCountryCode + trimmed;
    }

    // Lightweight regex extraction avoids adding a JSON parser dependency for Twilio's error payload.
    private String extractTwilioError(String json) {
        if (json == null || json.isBlank()) return "";
        Matcher codeMatcher = ERR_CODE_PATTERN.matcher(json);
        Matcher msgMatcher = ERR_MSG_PATTERN.matcher(json);
        String code = codeMatcher.find() ? codeMatcher.group(1) : "";
        String msg = msgMatcher.find() ? msgMatcher.group(1) : "";
        if (!code.isEmpty() && !msg.isEmpty()) {
            return truncate("[" + code + "] " + msg, 350);
        }
        return truncate(!msg.isEmpty() ? msg : json, 350);
    }

    // Extracts the Twilio message SID (e.g., "SM...") from a successful 2xx JSON response.
    private String extractSid(String json) {
        if (json == null) return "twilio-ok";
        Matcher m = SID_PATTERN.matcher(json);
        return m.find() ? m.group(1) : "twilio-ok";
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String truncate(String s, int max) {
        if (s == null) return "Unknown Twilio error";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
