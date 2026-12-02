package com.oyuki.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/** Sends transactional SMS through Termii. API credentials stay on the server. */
@Service
public class TermiiSmsService {
    private static final Logger log = LoggerFactory.getLogger(TermiiSmsService.class);
    private static final String SEND_URL = "https://api.ng.termii.com/api/sms/send";

    private final boolean enabled;
    private final String apiKey;
    private final String senderId;
    private final String channel;
    private final HttpClient client;
    private final ObjectMapper mapper;

    public TermiiSmsService(
            @Value("${app.sms.enabled:false}") boolean enabled,
            @Value("${termii.api-key:}") String apiKey,
            @Value("${termii.sender-id:}") String senderId,
            @Value("${termii.channel:dnd}") String channel,
            ObjectMapper mapper) {
        this.enabled = enabled;
        this.apiKey = clean(apiKey);
        this.senderId = clean(senderId);
        this.channel = clean(channel).isBlank() ? "dnd" : clean(channel);
        this.mapper = mapper;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    public boolean isEnabled() { return enabled; }

    public void send(String phone, String message) {
        if (!enabled) throw new IllegalStateException("Termii SMS is disabled. Set OYUKI_SMS_ENABLED=true.");
        if (apiKey.isBlank() || senderId.isBlank())
            throw new IllegalStateException("Termii is not configured. Set TERMII_API_KEY and TERMII_SENDER_ID.");
        if (message == null || message.isBlank()) throw new IllegalArgumentException("SMS message is required.");

        String destination = normalizeNigerianPhone(phone);
        try {
            String body = mapper.writeValueAsString(Map.of(
                    "to", destination,
                    "from", senderId,
                    "sms", message,
                    "type", "plain",
                    "channel", channel,
                    "api_key", apiKey
            ));
            HttpRequest request = HttpRequest.newBuilder(URI.create(SEND_URL))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Termii rejected SMS. HTTP status: {}", response.statusCode());
                throw new IllegalStateException("Termii rejected the SMS request (HTTP " + response.statusCode() + ").");
            }
            log.info("Termii accepted an SMS request for {}", mask(destination));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("SMS sending was interrupted.", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not communicate with Termii.", e);
        }
    }

    public String normalizeNigerianPhone(String phone) {
        if (phone == null || phone.isBlank()) throw new IllegalArgumentException("Phone number is required.");
        String digits = phone.trim().replaceAll("[^0-9]", "");
        if (digits.startsWith("0") && digits.length() == 11) digits = "234" + digits.substring(1);
        else if (digits.length() == 10) digits = "234" + digits;
        if (!digits.startsWith("234") || digits.length() != 13)
            throw new IllegalArgumentException("Enter a valid Nigerian phone number, e.g. 08012345678.");
        return digits;
    }

    private String clean(String value) { return value == null ? "" : value.trim(); }
    private String mask(String value) { return value.length() < 7 ? "***" : value.substring(0, 6) + "****" + value.substring(value.length() - 2); }
}
