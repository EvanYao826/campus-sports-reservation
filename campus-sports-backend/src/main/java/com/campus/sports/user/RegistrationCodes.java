package com.campus.sports.user;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
public class RegistrationCodes {
    private record Challenge(String session, String code, Instant sent, int attempts) {}
    public record Receipt(String demoCode, int retryAfter) {}
    private final Map<String, Challenge> codes = new HashMap<>();
    private final Map<String, Deque<Instant>> sends = new HashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final CodeDelivery delivery;

    public RegistrationCodes(CodeDelivery delivery) {
        this.delivery = delivery;
    }

    public static String normalize(String raw) {
        String value = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
        if (value.matches("1[3-9][0-9]{9}")) return value;
        if (value.length() <= 254 && value.matches("[a-z0-9_+%-]+(?:[.][a-z0-9_+%-]+)*@[a-z0-9-]+(?:[.][a-z0-9-]+)+"))
            return value;
        throw new ResponseStatusException(BAD_REQUEST, "请输入有效的手机号或邮箱");
    }

    public Receipt send(String contact, String session, String ip) {
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        Challenge challenge = new Challenge(session, code, Instant.now(), 0);
        synchronized (this) {
            Instant now = challenge.sent;
            Challenge previous = codes.get(contact);
            if (previous != null && previous.sent.plusSeconds(60).isAfter(now))
                throw new ResponseStatusException(TOO_MANY_REQUESTS, "请在 60 秒后重新获取验证码");
            Deque<Instant> recent = sends.computeIfAbsent(ip, ignored -> new ArrayDeque<>());
            recent.removeIf(time -> !time.plusSeconds(600).isAfter(now));
            if (recent.size() >= 30)
                throw new ResponseStatusException(TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试");
            recent.addLast(now);
            codes.put(contact, challenge);
        }
        try {
            delivery.deliver(contact, code);
        } catch (RuntimeException e) {
            synchronized (this) { codes.remove(contact, challenge); }
            throw e;
        }
        return new Receipt(delivery.demo() ? code : null, 60);
    }

    public synchronized void consume(String contact, String session, String code) {
        Challenge c = codes.get(contact);
        if (c == null || !c.session.equals(session) || !c.sent.plusSeconds(300).isAfter(Instant.now()) || c.attempts >= 5)
            throw new ResponseStatusException(BAD_REQUEST, "验证码已失效，请重新获取");
        if (!c.code.equals(code)) {
            codes.put(contact, new Challenge(session, c.code, c.sent, c.attempts + 1));
            throw new ResponseStatusException(BAD_REQUEST, c.attempts == 4 ? "错误次数过多，请重新获取" : "验证码错误");
        }
        codes.remove(contact);
    }

    @Scheduled(fixedDelay=60000)
    synchronized void clean() {
        Instant now = Instant.now();
        codes.values().removeIf(c -> !c.sent.plusSeconds(300).isAfter(now));
        sends.values().removeIf(q -> q.isEmpty() || !q.getLast().plusSeconds(600).isAfter(now));
    }
}
