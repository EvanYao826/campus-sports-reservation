package com.campus.sports.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("sport_activity")
public class Activity {
    @TableId(type = IdType.AUTO)
    public Long id;
    public long applicantId;
    public String title;
    public String sport;
    public String organizer;
    public String leader;
    public String location;
    public LocalDateTime startTime;
    public LocalDateTime endTime;
    public int capacity;
    public int revision;
    public String description;
}
