package com.campus.sports.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("sys_user")
public class Account {
    @TableId(type = IdType.AUTO)
    public Long id;
    public String username;
    public String contact;
    public String password;
    public String realName;
    public String studentNo;
    public String status;
    public Long authVersion;
    public LocalDateTime profileCompletedAt;
}
