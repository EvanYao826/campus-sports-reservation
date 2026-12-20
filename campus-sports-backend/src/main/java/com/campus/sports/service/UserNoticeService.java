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

    public void read(long user, long id) {
        if (notices.read(user, id) != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "通知不存在");
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void remind() {
        for (long id : notices.upcoming()) {
            notices.send(id, "UPCOMING", "到场后可在订单详情中定位签到");
        }
    }
}
