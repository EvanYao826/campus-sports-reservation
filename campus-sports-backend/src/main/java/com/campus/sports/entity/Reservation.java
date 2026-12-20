package com.campus.sports.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.campus.sports.common.ReservationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("reservation")
public class Reservation {
    @TableId(type = IdType.AUTO)
    public Long id;
    public String reservationNo;
    public long userId;
    public long venueId;
    public String venueNameSnapshot;
    public String locationSnapshot;
    public LocalDateTime startTime;
    public LocalDateTime endTime;
    public BigDecimal amount;
    public String priceSnapshot;
    public int cancelMinutes;
    public Integer checkinRevision;
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    public LocalDateTime checkinDeadline;
    public LocalDateTime expireTime;
    public ReservationStatus status;
}
