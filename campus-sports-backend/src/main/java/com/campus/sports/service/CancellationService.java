package com.campus.sports.service;

import com.campus.sports.dto.AdminCancellation;
import com.campus.sports.vo.MemberVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class CancellationService {
    private static final Logger log = LoggerFactory.getLogger(CancellationService.class);
    private final ReservationLifecycleService lifecycle;
    private final RefundService refunds;

    public CancellationService(ReservationLifecycleService lifecycle, RefundService refunds) {
        this.lifecycle = lifecycle;
        this.refunds = refunds;
    }

    public record Result(String status, String refundStatus) {}

    public Result cancel(MemberVO actor, String no, AdminCancellation input) {
        // 取消和退款登记同事务。提交后独立模拟到账，结果写入失败时仍可按原号恢复。
        var cancellation = lifecycle.cancel(actor, no, input);
        String result = null;
        if (cancellation.refundNo() != null) {
            try {
                result = refunds.simulate(cancellation.refundNo(), input != null && input.simulateFailure());
            } catch (RuntimeException ex) {
                log.error("退款结果待核对，退款号 {}", cancellation.refundNo(), ex);
                result = "PENDING";
            }
        }
        return new Result(cancellation.status().name(), result);
    }
}
