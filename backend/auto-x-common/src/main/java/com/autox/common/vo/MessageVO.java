package com.autox.common.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 通用操作消息响应对象
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MessageVO {

    private String message;

    public static MessageVO of(String message) {
        return new MessageVO(message);
    }
}
