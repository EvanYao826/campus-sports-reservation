package com.campus.sports.user;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Accounts implements UserDetailsService {
    private final AccountMapper mapper;
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public Accounts(AccountMapper mapper, JdbcTemplate db) {
        this.mapper = mapper;
        this.db = db;
    }

    public record Member(long id, String username, String name, String role) {
        public boolean student() { return role.equals("STUDENT"); }
    }

    private AccountMapper.Account find(String username) {
        return mapper.selectOne(Wrappers.<AccountMapper.Account>query().eq("username", username));
    }

    public UserDetails loadUserByUsername(String username) {
        var row = find(username);
        if (row == null || !"ACTIVE".equals(row.status)) throw new UsernameNotFoundException("账号不可用");
        return User.withUsername(row.username).password("{bcrypt}" + row.password).roles(mapper.role(row.id)).build();
    }

    public Member current(String username) {
        var row = find(username);
        if (row == null || !"ACTIVE".equals(row.status)) throw new org.springframework.security.access.AccessDeniedException("账号已停用");
        return new Member(row.id, row.username, row.realName, mapper.role(row.id));
    }

    @Transactional
    public void register(String username, String name, String studentNo, String password) {
        create(username, name, studentNo, password, 1);
    }

    private long create(String username, String name, String number, String password, int role) {
        var row = new AccountMapper.Account();
        row.username = username;
        row.realName = name;
        row.studentNo = number;
        row.password = encoder.encode(password);
        mapper.insert(row);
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
