package com.demo.daniel.model.dto;

import com.demo.daniel.model.entity.NoticeStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
public class NoticeMyQueryDTO extends PageQuery {

    private String title;

    // 查询参数走的是字符串绑定,枚举收不到数字,这里按前端约定收 0/1
    private Integer status;

    // 阅读状态过滤: true 只看已读, false 只看未读, null 不限;小铃铛红点数走 false
    private Boolean read;

    public NoticeStatus statusEnum() {
        return status == null ? null : NoticeStatus.fromValue(status);
    }
}
