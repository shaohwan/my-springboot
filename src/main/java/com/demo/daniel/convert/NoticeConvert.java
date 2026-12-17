package com.demo.daniel.convert;

import com.demo.daniel.model.dto.NoticeUpsertDTO;
import com.demo.daniel.model.entity.Notice;
import com.demo.daniel.model.vo.NoticeVO;
import org.springframework.beans.BeanUtils;

public class NoticeConvert {

    private NoticeConvert() {
    }

    public static NoticeVO convertToVO(Notice notice) {
        NoticeVO noticeVO = new NoticeVO();
        BeanUtils.copyProperties(notice, noticeVO);
        return noticeVO;
    }

    public static Notice convertToEntity(NoticeUpsertDTO dto, Notice notice) {
        Notice newNotice = notice == null ? new Notice() : notice;
        BeanUtils.copyProperties(dto, newNotice);
        if (newNotice.getTop() == null) {
            newNotice.setTop(Boolean.FALSE);
        }
        return newNotice;
    }
}
