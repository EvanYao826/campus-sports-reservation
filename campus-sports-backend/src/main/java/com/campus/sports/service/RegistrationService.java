package com.campus.sports.service;

import com.campus.sports.dto.ProfileRequest;
import com.campus.sports.dto.RegistrationRequest;
import com.campus.sports.entity.Account;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.vo.CodeReceiptVO;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
public class RegistrationService {
    private final AccountMapper accounts;
    private final VerificationCodeService codes;
    private final PasswordEncoder encoder;

    public RegistrationService(AccountMapper accounts, VerificationCodeService codes, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.codes = codes;
        this.encoder = encoder;
    }

    public CodeReceiptVO send(String raw, String sessionId, String ip) {
        String contact = VerificationCodeService.normalize(raw);
        if (accounts.findByLogin(contact) != null) {
            throw new ResponseStatusException(CONFLICT, "该手机号或邮箱已注册，请直接登录");
        }
        return codes.send(contact, sessionId, ip);
    }

    public void register(RegistrationRequest input, String sessionId) {
        String contact = VerificationCodeService.normalize(input.contact());
        String password = input.password();
        if (password == null || password.isBlank() || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(BAD_REQUEST, "密码至少 8 位且不超过 72 字节");
        }
        codes.consume(contact, sessionId, input.code());
        Account account = new Account();
        account.contact = contact;
        account.password = encoder.encode(password);
        account.status = "INCOMPLETE";
        try {
            accounts.insert(account);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "账号已注册，请直接登录");
        }
    }

    @Transactional
    public String completeProfile(String contact, ProfileRequest input) {
        ProfileRequest profile = validate(input);
        // 以条件更新争取唯一的资料提交权，角色分配失败时一并回滚。
        try {
            if (accounts.completeProfile(contact, profile) != 1) {
                throw new ResponseStatusException(CONFLICT, "个人资料已锁定，请重新登录");
            }
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "用户名或学号已被使用，请核对后重新提交");
        }
        if (accounts.grantRole(profile.username(), "STUDENT") != 1) {
            throw new IllegalStateException("学生角色配置缺失");
        }
        return profile.username();
    }

    private ProfileRequest validate(ProfileRequest input) {
        String username = field(input.username(), 24, "用户名");
        String realName = field(input.realName(), 32, "真实姓名");
        String studentNo = field(input.studentNo(), 24, "学号");
        if (!username.matches("[a-zA-Z0-9_一-龥]{2,24}") || username.matches("[0-9]+")) {
            throw new ResponseStatusException(BAD_REQUEST, "用户名为 2–24 位中文、字母、数字或下划线，不能为纯数字");
        }
        if (username.equalsIgnoreCase(realName)) {
            throw new ResponseStatusException(BAD_REQUEST, "请使用与真实姓名不同的公开用户名");
        }
        if (!studentNo.matches("[a-zA-Z0-9]{4,24}")) {
            throw new ResponseStatusException(BAD_REQUEST, "学号为 4–24 位字母或数字");
        }
        return new ProfileRequest(username, realName, studentNo, field(input.college(), 80, "学院"),
                field(input.grade(), 20, "年级"));
    }

    private String field(String raw, int limit, String label) {
        if (raw == null || raw.isBlank() || raw.strip().length() > limit || raw.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(BAD_REQUEST, "请正确填写" + label);
        }
        return raw.strip();
    }
}
