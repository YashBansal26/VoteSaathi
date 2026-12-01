package com.votesaathi.service;

import com.votesaathi.model.Voter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Properties;

/**
 * Sends OTPs by SMS (Twilio or Fast2SMS) or by email (any SMTP server). All credentials come from
 * environment variables (see README). When nothing is configured, the OTP is shown on screen as a demo.
 */
@Service
public class OtpDeliveryService {
    private static final Logger log = LoggerFactory.getLogger(OtpDeliveryService.class);

    public record Delivery(String channel, String destinationHint, String demoOtp) {}

    private final String smsProvider, twilioSid, twilioToken, twilioFrom, fast2smsKey;
    private final String mailHost, mailUser, mailPassword, mailFrom;
    private final int mailPort;
    private final boolean showDemoOtp;
    private HttpClient http; // created on first SMS, so nothing network-related starts in demo mode
    private JavaMailSenderImpl mail;

    public OtpDeliveryService(
            @Value("${votesaathi.sms.provider:none}") String smsProvider,
            @Value("${votesaathi.sms.twilio.account-sid:}") String twilioSid,
            @Value("${votesaathi.sms.twilio.auth-token:}") String twilioToken,
            @Value("${votesaathi.sms.twilio.from:}") String twilioFrom,
            @Value("${votesaathi.sms.fast2sms.api-key:}") String fast2smsKey,
            @Value("${votesaathi.mail.host:}") String mailHost,
            @Value("${votesaathi.mail.port:587}") int mailPort,
            @Value("${votesaathi.mail.username:}") String mailUser,
            @Value("${votesaathi.mail.password:}") String mailPassword,
            @Value("${votesaathi.mail.from:}") String mailFrom,
            @Value("${votesaathi.show-demo-otp:true}") boolean showDemoOtp) {
        this.smsProvider = smsProvider.trim().toLowerCase();
        this.twilioSid = twilioSid; this.twilioToken = twilioToken; this.twilioFrom = twilioFrom; this.fast2smsKey = fast2smsKey;
        this.mailHost = mailHost; this.mailPort = mailPort; this.mailUser = mailUser; this.mailPassword = mailPassword;
        this.mailFrom = mailFrom.isBlank() ? mailUser : mailFrom;
        this.showDemoOtp = showDemoOtp;
        log.info("OTP delivery: SMS={}, email={}", smsConfigured() ? this.smsProvider : "off", emailConfigured() ? "on" : "off");
    }

    public boolean smsConfigured() {
        return switch (smsProvider) {
            case "twilio" -> !twilioSid.isBlank() && !twilioToken.isBlank() && !twilioFrom.isBlank();
            case "fast2sms" -> !fast2smsKey.isBlank();
            default -> false;
        };
    }

    public boolean emailConfigured() { return !mailHost.isBlank() && !mailFrom.isBlank(); }

    /** Sends the OTP by the best available channel. */
    public Delivery deliver(Voter v, String otp) {
        String text = "Your VoteSaathi OTP is " + otp + ". It is valid for 5 minutes. Do not share it with anyone.";
        if (smsConfigured()) {
            try {
                sendSms(v.getMobile(), otp, text);
                return new Delivery("sms", "+91 ••••••" + last4(v.getMobile()), null);
            } catch (Exception e) {
                log.warn("SMS delivery failed: {}", e.getMessage());
                if (!(emailConfigured() && hasEmail(v)))
                    throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not send the OTP. Try again in a minute.");
            }
        }
        if (emailConfigured() && hasEmail(v)) {
            try {
                sendEmail(v.getEmail(), text);
                return new Delivery("email", maskEmail(v.getEmail()), null);
            } catch (Exception e) {
                log.warn("Email delivery failed: {}", e.getMessage());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not send the OTP. Try again in a minute.");
            }
        }
        if (!showDemoOtp) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "OTP delivery is not set up on this server.");
        return new Delivery("demo", "+91 ••••••" + last4(v.getMobile()), otp);
    }

    private void sendSms(String mobile, String otp, String text) throws Exception {
        HttpRequest req;
        if (smsProvider.equals("twilio")) {
            String body = "To=" + enc("+91" + mobile) + "&From=" + enc(twilioFrom) + "&Body=" + enc(text);
            req = HttpRequest.newBuilder(URI.create("https://api.twilio.com/2010-04-01/Accounts/" + enc(twilioSid) + "/Messages.json"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString((twilioSid + ":" + twilioToken).getBytes(StandardCharsets.UTF_8)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        } else { // fast2sms OTP route: sends "Your OTP is <otp>" with the provider's template
            String json = "{\"route\":\"otp\",\"variables_values\":\"" + otp + "\",\"numbers\":\"" + mobile + "\"}";
            req = HttpRequest.newBuilder(URI.create("https://www.fast2sms.com/dev/bulkV2"))
                .timeout(Duration.ofSeconds(15))
                .header("authorization", fast2smsKey).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build();
        }
        synchronized (this) { if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(); }
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) throw new IllegalStateException(smsProvider + " returned HTTP " + r.statusCode());
    }

    private synchronized void sendEmail(String to, String text) {
        if (mail == null) {
            mail = new JavaMailSenderImpl();
            mail.setHost(mailHost);
            mail.setPort(mailPort);
            if (!mailUser.isBlank()) { mail.setUsername(mailUser); mail.setPassword(mailPassword); }
            Properties p = mail.getJavaMailProperties();
            p.put("mail.smtp.auth", String.valueOf(!mailUser.isBlank()));
            p.put("mail.smtp.starttls.enable", "true");
            p.put("mail.smtp.connectiontimeout", "10000");
            p.put("mail.smtp.timeout", "10000");
        }
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(mailFrom);
        m.setTo(to);
        m.setSubject("Your VoteSaathi OTP");
        m.setText(text + "\n\nIf you did not ask for this, ignore this email.");
        mail.send(m);
    }

    private static boolean hasEmail(Voter v) { return v.getEmail() != null && !v.getEmail().isBlank(); }
    private static String last4(String s) { return s == null || s.length() < 4 ? "????" : s.substring(s.length() - 4); }
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    static String maskEmail(String e) {
        int at = e.indexOf('@');
        return at <= 1 ? "•••" + e.substring(Math.max(at, 0)) : e.charAt(0) + "•••" + e.substring(at);
    }
}
