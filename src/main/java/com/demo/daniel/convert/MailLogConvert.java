package com.demo.daniel.convert;

import com.demo.daniel.model.entity.MailLog;
import com.demo.daniel.model.vo.MailLogVO;
import org.springframework.beans.BeanUtils;

public class MailLogConvert {

    private MailLogConvert() {
    }

    public static MailLogVO convertToVO(MailLog mailLog) {
        MailLogVO mailLogVO = new MailLogVO();
        BeanUtils.copyProperties(mailLog, mailLogVO);
        return mailLogVO;
    }
}
