package com.campus.sports.activity;

import com.campus.sports.user.Accounts;
import java.util.List;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import static com.campus.sports.activity.ActivityService.*;
import static com.campus.sports.venue.VenueService.now;

@Component
@Profile("demo")
public class DemoActivities {
    private final JdbcTemplate db;
    private final Accounts accounts;
    private final ActivityService activities;

    public DemoActivities(JdbcTemplate db, Accounts accounts, ActivityService activities) {
        this.db = db;
        this.accounts = accounts;
        this.activities = activities;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        if (db.queryForObject("SELECT COUNT(*) FROM sport_activity", Integer.class) > 0 ||
                db.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username IN ('student','admin') AND status='ACTIVE'",
                        Integer.class) != 2) return;
        var student = accounts.current("student");
        var admin = accounts.current("admin");
        if (!student.student() || !"ADMIN".equals(admin.role())) return;
        var day = now().toLocalDate();
        var game = day.plusDays(3).atTime(15, 0);
        var run = day.plusDays(5).atTime(7, 30);
        var lesson = day.plusDays(8).atTime(16, 0);
        for (Proposal proposal : List.of(
                new Proposal("学院三人篮球交流赛", "篮球", "校篮球协会", "西区室外篮球场",
                        game, game.plusHours(2), 36, "个人报名，现场抽签组队。请提前 15 分钟到场热身，穿运动鞋并自备饮用水。"),
                new Proposal("明湖晨跑 · 5 公里", "跑步", "校园跑团", "明湖东门集合",
                        run, run.plusHours(1), 60, "沿明湖绿道慢跑两圈，设慢跑组和健走组。欢迎第一次参加晨跑的同学。"),
                new Proposal("网球新手体验课", "网球", "校网球社", "南区网球训练场",
                        lesson, lesson.plusMinutes(90), 16, "从握拍、步伐到正手击球，由社团教练分组指导。现场提供球拍和训练用球。"))) {
            activities.review(admin, activities.submit(student, proposal), new Review("APPROVED", null));
        }
    }
}
