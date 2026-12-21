package com.campus.sports.service;

import com.campus.sports.mapper.AnnouncementMapper;
import com.campus.sports.vo.Announcement;
import com.campus.sports.vo.MemberVO;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class AnnouncementService {
    private static final Set<String> CATEGORIES = Set.of("校园通知", "场地维护", "开放调整", "赛事活动");
    private static final Set<String> COVERS = Set.of("campus","track","basketball","badminton","tennis","pingpong");
    private final AnnouncementMapper data;
    private final RoleService roles;

    public AnnouncementService(AnnouncementMapper data, RoleService roles) {
        this.data = data;
        this.roles = roles;
    }

    private String text(String value, int max) {
        if (value == null || value.isBlank() || value.strip().length() > max) {
            throw new ResponseStatusException(BAD_REQUEST, "请填写公告标题和正文，并核对字数");
        }
        return value.strip();
    }

    @Transactional
    public void save(MemberVO actor, Long id, Announcement input) {
        roles.lockAdmin(actor);
        if (input.category() == null || !CATEGORIES.contains(input.category())
                || input.cover() != null && !COVERS.contains(input.cover())
                || !("DRAFT".equals(input.status()) || "PUBLISHED".equals(input.status()))) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对分类、封面和发布方式");
        }
        var time = now();
        var publish = input.publishTime() == null ? null : input.publishTime().withNano(0);
        var expires = input.expiresAt() == null ? null : input.expiresAt().withNano(0);
        if (publish == null && "PUBLISHED".equals(input.status())) publish = time;
        if (publish != null && (publish.getYear() < 1000 || publish.getYear() > 9999)
                || expires != null && (expires.getYear() > 9999 || !expires.isAfter(time)
                        || publish != null && !expires.isAfter(publish))) {
            throw new ResponseStatusException(BAD_REQUEST, "截止时间须晚于发布时间和当前时间，请核对日期");
        }
        var a = new Announcement(id, input.category(), text(input.title(), 128), text(input.content(), 10000),
                input.cover(), input.pinned(), input.status(), publish, expires, input.revision());
        if (id == null) data.create(a, actor.id());
        else changed(data.edit(a, actor.id()));
    }

    @Transactional
    public void withdraw(MemberVO actor, long id, int revision) {
        roles.lockAdmin(actor);
        changed(data.withdraw(id, revision, actor.id()));
    }

    @Transactional
    public void delete(MemberVO actor, long id, int revision) {
        roles.lockAdmin(actor);
        changed(data.delete(id, revision));
    }

    private void changed(int count) {
        if (count != 1) throw new ResponseStatusException(CONFLICT, "公告已变更或仍在发布中，请刷新后核对");
    }
}
