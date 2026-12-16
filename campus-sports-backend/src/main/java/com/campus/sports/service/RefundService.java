package com.campus.sports.service;

import com.campus.sports.entity.Reservation;
import com.campus.sports.mapper.PaymentMapper;
import com.campus.sports.mapper.RefundMapper;
import com.campus.sports.utils.OrderNumbers;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.CONFLICT;

@Service
public class RefundService {
    private final RefundMapper refunds;
    private final PaymentMapper payments;

    public RefundService(RefundMapper refunds, PaymentMapper payments) {
        this.refunds = refunds;
        this.payments = payments;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void refund(Reservation order, LocalDateTime time) {
        // 退款流水、原支付单和取消操作必须在同一个事务中提交。
        if (refunds.refund(OrderNumbers.next(), order.id, order.amount, time) != 1
                || payments.markRefunded(order.id) != 1) {
            throw new ResponseStatusException(CONFLICT, "未找到对应收款记录");
        }
    }
}
