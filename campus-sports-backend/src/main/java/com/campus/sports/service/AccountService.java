package com.campus.sports.service;

import com.campus.sports.entity.Account;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.vo.MemberVO;
import java.security.Principal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
public class AccountService implements UserDetailsService {
    private final AccountMapper accounts;

    public AccountService(AccountMapper accounts) {
        this.accounts = accounts;
    }

    @Override
    public UserDetails loadUserByUsername(String login) {
        Account account = accounts.findByLogin(login);
        MemberVO member = resolve(account);
        if (member == null) throw new UsernameNotFoundException("账号不可用");
        String name = member.username() == null ? login : member.username();
        return User.withUsername(name).password(account.password)
                .authorities("ROLE_" + member.role(), "REV_" + account.authVersion).build();
    }

    public MemberVO current(Principal principal) {
        MemberVO member = resolve(accounts.findByLogin(principal.getName()));
        if (member == null) throw new AccessDeniedException("账号已停用");
        return member;
    }

    public MemberVO viewer(Principal principal) {
        if (principal == null) return null;
        MemberVO member = current(principal);
        return "PENDING".equals(member.role()) ? null : member;
    }

    private MemberVO resolve(Account account) {
        if (account == null) return null;
        if ("INCOMPLETE".equals(account.status)) return new MemberVO(account.id, null, "PENDING");
        if (!"ACTIVE".equals(account.status)) return null;
        String role = accounts.role(account.id);
        return role == null ? null : new MemberVO(account.id, account.username, role);
    }
}
