package com.campus.sports.user;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class Accounts implements UserDetailsService {
    private final AccountMapper mapper;
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public Accounts(AccountMapper mapper, JdbcTemplate db) {
        this.mapper = mapper;
        this.db = db;
    }

    public record Member(long id, String username, String role) {
        public boolean student() { return role.equals("STUDENT"); }
    }

    private AccountMapper.Account find(String login) {
        return mapper.selectOne(Wrappers.<AccountMapper.Account>query()
                .eq("username", login).or().eq("contact", login));
    }

    public UserDetails loadUserByUsername(String username) {
        var row = find(username);
        if (row != null && "INCOMPLETE".equals(row.status))
            return User.withUsername(username).password("{bcrypt}" + row.password).roles("PENDING").build();
        if (row == null || !"ACTIVE".equals(row.status)) throw new UsernameNotFoundException("账号不可用");
        return User.withUsername(row.username).password("{bcrypt}" + row.password).roles(mapper.role(row.id)).build();
    }

    public Member current(String username) {
        var row = find(username);
        if (row != null && "INCOMPLETE".equals(row.status)) return new Member(row.id, null, "PENDING");
        if (row == null || !"ACTIVE".equals(row.status)) throw new org.springframework.security.access.AccessDeniedException("账号已停用");
        return new Member(row.id, row.username, mapper.role(row.id));
    }

    public void checkAvailable(String contact) {
        if (find(contact) != null) throw new ResponseStatusException(CONFLICT, "该手机号或邮箱已注册，请直接登录");
    }

    public void register(String contact, String password) {
        db.update("INSERT INTO sys_user(contact,password,status) VALUES (?,?,'INCOMPLETE')",
                contact, encoder.encode(password));
    }

    public record ProfileData(String username, String realName, String studentNo, String college, String grade) {}

    private String field(String raw, int limit, String label) {
        if (raw == null || raw.isBlank() || raw.strip().length() > limit || raw.chars().anyMatch(Character::isISOControl))
            throw new ResponseStatusException(BAD_REQUEST, "请正确填写" + label);
        return raw.strip();
    }

    @Transactional
    public String completeProfile(String contact, ProfileData profile) {
        String username = field(profile.username, 24, "用户名");
        String realName = field(profile.realName, 32, "真实姓名");
        String studentNo = field(profile.studentNo, 24, "学号");
        if (!username.matches("[a-zA-Z0-9_一-龥]{2,24}") || username.matches("[0-9]+"))
            throw new ResponseStatusException(BAD_REQUEST, "用户名为 2–24 位中文、字母、数字或下划线，不能为纯数字");
        if (username.equalsIgnoreCase(realName))
            throw new ResponseStatusException(BAD_REQUEST, "请使用与真实姓名不同的公开用户名");
        if (!studentNo.matches("[a-zA-Z0-9]{4,24}"))
            throw new ResponseStatusException(BAD_REQUEST, "学号为 4–24 位字母或数字");
        // Only the first submission can move this verified account into the student role.
        int updated = db.update("""
                UPDATE sys_user SET username=?, real_name=?, student_no=?, college=?, grade=?,
                    profile_completed_at=CURRENT_TIMESTAMP, status='ACTIVE'
                WHERE contact=? AND status='INCOMPLETE' AND profile_completed_at IS NULL
                """, username, realName, studentNo, field(profile.college,80,"学院"),
                field(profile.grade,20,"年级"), contact);
        if (updated != 1) throw new ResponseStatusException(CONFLICT, "个人资料已锁定，请重新登录");
        db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT id,1 FROM sys_user WHERE contact=?", contact);
        return username;
    }

    private long create(String username, String name, String number, String password, int role) {
        var row = new AccountMapper.Account();
        row.username = username;
        row.realName = name;
        row.studentNo = number;
        row.password = encoder.encode(password);
        mapper.insert(row);
        db.update("UPDATE sys_user SET profile_completed_at=CURRENT_TIMESTAMP WHERE id=?", row.id);
        db.update("INSERT INTO sys_user_role VALUES (?,?)", row.id, role);
        return row.id;
    }

    @Transactional
    public void seedDemo() {
        if (db.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class) > 0) return;
        create("student", "林同学", "20260001", "Sport123", 1);
        create("admin", "系统管理员", null, "Sport123", 2);
        long manager = create("manager", "东区管理员", null, "Sport123", 3);
        db.update("INSERT INTO venue_manager VALUES (?,1)", manager);
    }
}
