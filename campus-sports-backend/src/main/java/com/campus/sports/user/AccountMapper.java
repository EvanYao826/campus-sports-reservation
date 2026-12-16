package com.campus.sports.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.annotation.TableName;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AccountMapper extends BaseMapper<AccountMapper.Account> {
    @TableName("sys_user")
    class Account {
        public Long id;
        public String username, realName, studentNo, password, status;
    }

    @Select("""
        SELECT r.role_code FROM sys_role r JOIN sys_user_role ur ON ur.role_id=r.id
        WHERE ur.user_id=#{id}
        """)
    String role(long id);
}
