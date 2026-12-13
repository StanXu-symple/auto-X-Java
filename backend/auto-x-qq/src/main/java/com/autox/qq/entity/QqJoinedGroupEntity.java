package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * QQ 机器人已加入群记录实体（对应表：qq_joined_groups）
 */
@Data
@TableName("qq_joined_groups")
public class QqJoinedGroupEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private Integer botId;

    private String appId;

    private String groupOpenid;

    private String groupName;

    private Boolean isJoined;

    private Instant lastEventAt;

    private Instant createdAt;

    private Instant updatedAt;
}
