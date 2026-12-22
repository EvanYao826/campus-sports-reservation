package com.campus.sports.service;

import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.UserNoticeMapper;
import com.campus.sports.vo.UserNoticeVO;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserNoticeService {
    private final UserNoticeMapper notices;

    public UserNoticeService(UserNoticeMapper notices) {
        this.notices = notices;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void notifyCancellation(long plan, Reservation order) {
        notices.notifyCancellation(plan, order.id);
    }

    public List<UserNoticeVO> mine(long user) {
        return notices.mine(user);
    }

    public int unread(long user) {
        return notices.unread(user);
    }

    public void read(long user, long id, Integer revision) {
        if (revision == null || revision < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请刷新消息后再阅读");
        if (notices.read(user, id, revision) == 1) return;
        Integer current = notices.revision(user, id);
        if (current == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "通知不存在");
        if (!current.equals(revision)) throw new ResponseStatusException(HttpStatus.CONFLICT, "消息已更新，请重新查看");
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remind() {
        for (long id : notices.upcoming()) {
            notices.send(id, "UPCOMING", "到场后可在订单详情中定位签到");
        }
    }
}
