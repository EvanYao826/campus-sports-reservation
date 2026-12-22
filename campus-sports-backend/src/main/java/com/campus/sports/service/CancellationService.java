package com.campus.sports.service;

import com.campus.sports.dto.AdminCancellation;
import com.campus.sports.common.ReservationStatus;
import com.campus.sports.vo.MemberVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class CancellationService {
    private static final Logger log = LoggerFactory.getLogger(CancellationService.class);
    private final ReservationLifecycleService lifecycle;
    private final RefundService refunds;

    public CancellationService(ReservationLifecycleService lifecycle, RefundService refunds) {
        this.lifecycle = lifecycle;
        this.refunds = refunds;
    }

    public record Result(String status, String refundStatus, boolean alreadyCancelled) {}

    public Result cancel(MemberVO actor, String no, AdminCancellation input, ReservationStatus expectedStatus) {
        // 取消和退款登记同事务。提交后独立模拟到账，结果写入失败时仍可按原号恢复。
        var cancellation = lifecycle.cancel(actor, no, input, expectedStatus);
        String result = cancellation.refundNo() == null ? cancellation.refundStatus() :
                settle(cancellation.refundNo(), input != null && input.simulateFailure());
        return new Result(cancellation.status().name(), result, cancellation.alreadyCancelled());
    }

    public record MaintenanceRefund(String no) {}

    @TransactionalEventListener
    public void afterMaintenance(MaintenanceRefund refund) {
        settle(refund.no(), false);
    }

    private String settle(String no, boolean fail) {
        try {
            return refunds.simulate(no, fail);
        } catch (RuntimeException ex) {
            log.error("退款结果待核对，退款号 {}", no, ex);
            return "PENDING";
        }
    }
}
