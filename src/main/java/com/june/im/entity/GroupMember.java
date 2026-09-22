package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_group_member")
public class GroupMember {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long groupId;

    private Long userId;

    // 0: 群主 1: 成员
    private Integer role;

    private String groupNickname;

    private LocalDateTime createTime;
}
