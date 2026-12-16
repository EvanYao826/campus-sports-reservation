package com.campus.sports.user;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.HttpStatus.*;

@Service
public class RegistrationCodes {
    private static final int COOLDOWN = 60;
    private static final int CODE_TTL = 300;
    private static final int WINDOW = 600;
    private static final int MAX_SENDS = 30;
    private static final int MAX_ATTEMPTS = 5;
    private static final RedisScript<Long> RESERVE = script("reserve-code");
    private static final RedisScript<Long> FINISH = script("finish-code");
    private static final RedisScript<Long> CONSUME = script("consume-code");

    public record Receipt(String demoCode, int retryAfter) {}
    private final SecureRandom random = new SecureRandom();
    private final CodeDelivery delivery;
    private final StringRedisTemplate redis;
    private final SecretKeySpec key;

    public RegistrationCodes(CodeDelivery delivery, StringRedisTemplate redis, @Value("${OTP_HMAC_KEY}") String secret) {
        this.delivery = delivery;
        this.redis = redis;
        this.key = new SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256");
    }

    private static RedisScript<Long> script(String name) {
        return RedisScript.of(new ClassPathResource("redis/" + name + ".lua"), Long.class);
    }

    private String digest(String purpose, String... fields) {
        try {
            Mac mac = Mac.getInstance(key.getAlgorithm());
            mac.init(key);
            mac.update(purpose.getBytes(UTF_8));
            for (String field : fields) {
                mac.update((byte) 0);
                mac.update(field.getBytes(UTF_8));
            }
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String normalize(String raw) {
        String value = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
        if (value.matches("1[3-9][0-9]{9}")) return value;
        if (value.length() <= 254 && value.matches("[a-z0-9_+%-]+(?:[.][a-z0-9_+%-]+)*@[a-z0-9-]+(?:[.][a-z0-9-]+)+"))
            return value;
        throw new ResponseStatusException(BAD_REQUEST, "请输入有效的手机号或邮箱");
    }

    public Receipt send(String contact, String session, String ip) {
        String recipient = digest("recipient", contact);
        String cooldown = "sports:otp:cooldown:" + recipient;
        String challenge = "sports:otp:challenge:" + recipient;
        String window = "sports:otp:ip:" + digest("ip", ip);
        String request = UUID.randomUUID().toString();
        long result = redis.execute(RESERVE, List.of(cooldown, window, challenge), request,
                Integer.toString(COOLDOWN), Integer.toString(WINDOW), Integer.toString(MAX_SENDS));
        if (result == 1) throw new ResponseStatusException(TOO_MANY_REQUESTS, "请在 60 秒后重新获取验证码");
        if (result == 2) throw new ResponseStatusException(TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试");

        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        try {
            delivery.deliver(contact, code);
        } catch (RuntimeException failure) {
            // Keep the IP budget, release only this request's recipient cooldown.
            redis.execute(FINISH, List.of(cooldown, challenge), request);
            throw failure;
        }
        long published = redis.execute(FINISH, List.of(cooldown, challenge), request,
                digest("session", session), digest("code", contact, session, code), Integer.toString(CODE_TTL));
        if (published != 1) throw new ResponseStatusException(CONFLICT, "本次发送已超时，请重新获取验证码");
        return new Receipt(delivery.demo() ? code : null, COOLDOWN);
    }

    public void consume(String contact, String session, String code) {
        String challenge = "sports:otp:challenge:" + digest("recipient", contact);
        long result = redis.execute(CONSUME, List.of(challenge), digest("session", session),
                digest("code", contact, session, code == null ? "" : code), Integer.toString(MAX_ATTEMPTS));
        if (result == 1) return;
        String message = switch ((int) result) {
            case -1 -> "验证码错误";
            case -2 -> "错误次数过多，请重新获取";
            default -> "验证码已失效，请重新获取";
        };
        throw new ResponseStatusException(BAD_REQUEST, message);
    }
}
