package com.campus.sports.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@Component
public class CodeDeliveryService {
    private final Environment env;
    private final ObjectMapper json;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public CodeDeliveryService(Environment env, ObjectMapper json) {
        this.env = env;
        this.json = json;
    }

    public boolean demo() {
        return env.acceptsProfiles(Profiles.of("demo"))
                && env.getProperty("OTP_DEMO", Boolean.class, false);
    }

    public void deliver(String contact, String code) {
        if (demo()) return;
        boolean email = contact.contains("@");
        try {
            if (email) sendEmail(contact, code);
            else sendSms(contact, code);
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ResponseStatusException(SERVICE_UNAVAILABLE,
                    (email ? "邮件" : "短信") + "发送失败，请稍后重试或联系管理员");
        }
    }

    private String config(String key) {
        String value = env.getRequiredProperty(key);
        if (value.isBlank()) throw new IllegalStateException(key);
        return value;
    }

    private void sendEmail(String email, String code) {
        JavaMailSenderImpl smtp = new JavaMailSenderImpl();
        smtp.setHost(config("SMTP_HOST"));
        smtp.setPort(env.getProperty("SMTP_PORT", Integer.class, 587));
        smtp.setUsername(config("SMTP_USERNAME"));
        smtp.setPassword(config("SMTP_PASSWORD"));
        smtp.setDefaultEncoding("UTF-8");
        var settings = smtp.getJavaMailProperties();
        settings.setProperty("mail.smtp.auth", "true");
        settings.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        if (smtp.getPort() == 465) settings.setProperty("mail.smtp.ssl.enable", "true");
        else {
            settings.setProperty("mail.smtp.starttls.enable", "true");
            settings.setProperty("mail.smtp.starttls.required", "true");
        }
        for (String timeout : new String[]{"connectiontimeout","timeout","writetimeout"})
            settings.setProperty("mail.smtp." + timeout, "5000");
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(config("SMTP_FROM"));
        message.setTo(email);
        message.setSubject("跃动校园 · 注册验证码");
        message.setText("你的注册验证码为 " + code + "，5 分钟内有效。请勿转发。如非本人操作，请忽略。");
        smtp.send(message);
    }

    private void sendSms(String phone, String code) throws Exception {
        URI gateway = URI.create(config("SMS_URL"));
        if (!"https".equalsIgnoreCase(gateway.getScheme())) throw new IllegalArgumentException();
        var body = json.writeValueAsString(Map.of("phone", phone, "code", code, "expiresIn", 300));
        var request = HttpRequest.newBuilder(gateway).timeout(Duration.ofSeconds(8))
                .header("Authorization", "Bearer " + config("SMS_TOKEN"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() / 100 != 2) throw new IllegalStateException();
    }
}
