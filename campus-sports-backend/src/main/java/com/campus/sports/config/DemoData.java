package com.campus.sports.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sports.dto.ActivityRequest;
import com.campus.sports.dto.ActivityReviewRequest;
import com.campus.sports.entity.Account;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.mapper.ActivityMapper;
import com.campus.sports.service.AccountService;
import com.campus.sports.service.ActivityService;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import static com.campus.sports.utils.CampusTime.now;

@Component
@Profile("demo")
public class DemoData implements ApplicationRunner {
    private final AccountMapper users;
    private final AccountService accounts;
    private final PasswordEncoder encoder;
    private final ActivityMapper events;
    private final ActivityService activities;

    public DemoData(AccountMapper users, AccountService accounts, PasswordEncoder encoder,
                    ActivityMapper events, ActivityService activities) {
        this.users = users;
        this.accounts = accounts;
        this.encoder = encoder;
        this.events = events;
        this.activities = activities;
    }

    private long create(String username, String name, String number, String role) {
        Account account = new Account();
        account.username = username;
        account.realName = name;
        account.studentNo = number;
        account.password = encoder.encode("Sport123");
        account.profileCompletedAt = now();
        users.insert(account);
        users.grantRole(username, role);
        return account.id;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.selectCount(null) == 0) {
            create("student", "林同学", "20260001", "STUDENT");
            create("admin", "系统管理员", null, "ADMIN");
            long manager = create("manager", "东区管理员", null, "VENUE_MANAGER");
            users.assignVenue(manager, 1);
        }
        if (events.selectCount(null) > 0 || users.selectCount(Wrappers.<Account>query()
                .in("username", "student", "admin").eq("status", "ACTIVE")) != 2) return;
        var student = accounts.current(() -> "student");
        var admin = accounts.current(() -> "admin");
        if (!student.student() || !admin.admin()) return;
        var day = now().toLocalDate();
        var game = day.plusDays(3).atTime(15, 0);
        var run = day.plusDays(5).atTime(7, 30);
        var lesson = day.plusDays(8).atTime(16, 0);
        for (ActivityRequest proposal : List.of(
                new ActivityRequest("学院三人篮球交流赛", "篮球", "校篮球协会", "西区室外篮球场",
                        game, game.plusHours(2), 36, "个人报名，现场抽签组队。请提前 15 分钟到场热身，穿运动鞋并自备饮用水。"),
                new ActivityRequest("明湖晨跑 · 5 公里", "跑步", "校园跑团", "明湖东门集合",
                        run, run.plusHours(1), 60, "沿明湖绿道慢跑两圈，设慢跑组和健走组。欢迎第一次参加晨跑的同学。"),
                new ActivityRequest("网球新手体验课", "网球", "校网球社", "南区网球训练场",
                        lesson, lesson.plusMinutes(90), 16, "从握拍、步伐到正手击球，由社团教练分组指导。现场提供球拍和训练用球。"))) {
            activities.review(admin, activities.submit(student, proposal), new ActivityReviewRequest("APPROVED", null));
        }
    }
}
