package com.demo.daniel.model.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;

/**
 * 公告状态: 0-草稿 1-已发布,只有已发布的才会出现在小铃铛里
 */
@AllArgsConstructor
public enum NoticeStatus {

    DRAFT(0),

    PUBLISHED(1);

    private final int value;

    @JsonCreator
    public static NoticeStatus fromValue(int value) {
        for (NoticeStatus status : NoticeStatus.values()) {
            if (status.value == value) {
                return status;
            }
        }
        throw new IllegalArgumentException("Invalid NoticeStatus value: " + value);
    }

    @JsonValue
    public int getValue() {
        return value;
    }
}
