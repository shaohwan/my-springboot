package com.demo.daniel.service;

import com.demo.daniel.exception.BusinessException;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.MailLogQueryDTO;
import com.demo.daniel.model.dto.MailSendDTO;
import com.demo.daniel.model.entity.LogStatus;
import com.demo.daniel.model.entity.MailLog;
import com.demo.daniel.properties.MailProperties;
import com.demo.daniel.repository.MailLogRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.MailLogSpecifications;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.UnsupportedEncodingException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Service
@Slf4j
public class MailService {

    /**
     * 只做形状校验。能不能真正收到信不是发信方说了算
     */
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$");

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private MailProperties mailProperties;

    @Autowired
    private MailLogRepository mailLogRepository;

    /**
     * 发件人就是登录账号,163 不允许写别的地址
     */
    @Value("${spring.mail.username:}")
    private String mailUsername;

    /**
     * 发送并留档。成功失败都要落库,失败再抛给前端,日志表才是排查入口
     */
    public MailLog send(MailSendDTO request) {
        if (!mailProperties.isEnabled()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "邮件服务未启用");
        }
        if (StringUtils.isBlank(mailUsername)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "未配置发件邮箱,请检查 spring.mail.username");
        }

        List<String> to = normalize(request.getTo());
        List<String> cc = normalize(request.getCc());
        String subject = StringUtils.trimToEmpty(request.getSubject());
        String content = StringUtils.trimToEmpty(request.getContent());
        boolean html = Boolean.TRUE.equals(request.getHtml());
        validate(to, cc, subject, content);

        MailLog record = new MailLog();
        record.setToAddresses(cut(String.join(",", to), AppConstants.MAIL_ADDRESS_LENGTH_LIMIT));
        record.setCcAddresses(cc.isEmpty() ? null : cut(String.join(",", cc), AppConstants.MAIL_ADDRESS_LENGTH_LIMIT));
        record.setSubject(cut(subject, AppConstants.LOG_TEXT_LENGTH_LIMIT));
        record.setContent(content);
        record.setHtml(html);
        record.setUsername(currentUsername());

        long start = System.currentTimeMillis();
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(fromAddress());
            helper.setTo(to.toArray(new String[0]));
            if (!cc.isEmpty()) {
                helper.setCc(cc.toArray(new String[0]));
            }
            helper.setSubject(subject);
            // 第二个参数决定是否按 HTML 渲染,纯文本时保留换行
            helper.setText(content, html);
            mailSender.send(message);
            record.setStatus(LogStatus.SUCCESS);
            log.info("邮件发送成功: to={}, subject={}, 耗时 {}ms", record.getToAddresses(), subject,
                    System.currentTimeMillis() - start);
        } catch (Exception e) {
            // 不细分异常类型:不管挂在建信、发送还是网络,都得先落日志再把原因回给前端
            record.setStatus(LogStatus.FAILURE);
            record.setErrorMessage(cut(StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName()),
                    AppConstants.LOG_TEXT_LENGTH_LIMIT));
            log.error("邮件发送失败: to={}", record.getToAddresses(), e);
        } finally {
            record.setDuration(System.currentTimeMillis() - start);
        }

        MailLog saved = mailLogRepository.save(record);
        if (saved.getStatus() == LogStatus.FAILURE) {
            throw new BusinessException(ErrorCode.MAIL_SEND_FAILED.getCode(), "邮件发送失败: " + saved.getErrorMessage());
        }
        return saved;
    }

    public Page<MailLog> getLogs(MailLogQueryDTO request) {
        Specification<MailLog> spec = MailLogSpecifications.buildSpecification(request.getUsername(),
                request.getToAddresses(), request.getSubject(), request.getStatus());
        Sort sort = Sort.by(Sort.Direction.DESC, "createTime");
        return mailLogRepository.findAll(spec, PageRequest.of(request.getPage(), request.getSize(), sort));
    }

    public MailLog getLog(Long id) {
        return mailLogRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MAIL_LOG_NOT_EXIST.getCode(), "Mail Log " + id + " not found"));
    }

    @Transactional
    public void deleteLogs(List<Long> ids) {
        mailLogRepository.deleteAll(mailLogRepository.findAllById(ids));
    }

    /**
     * 收件人可能是粘贴的一串,前端也会用可输入多选传数组,两种都吃下来再判重
     */
    private List<String> normalize(List<String> addresses) {
        if (addresses == null) {
            return List.of();
        }
        return addresses.stream()
                .filter(StringUtils::isNotBlank)
                .flatMap(address -> Arrays.stream(address.split("[,;\\s]+")))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
    }

    private void validate(List<String> to, List<String> cc, String subject, String content) {
        if (to.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "收件人不能为空");
        }
        int total = to.size() + cc.size();
        if (total > mailProperties.getMaxRecipients()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(),
                    "收件人过多,单次最多 " + mailProperties.getMaxRecipients() + " 个");
        }
        String invalid = Stream.concat(to.stream(), cc.stream())
                .filter(address -> !EMAIL_PATTERN.matcher(address).matches())
                .findFirst()
                .orElse(null);
        if (invalid != null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "邮箱格式不正确: " + invalid);
        }
        if (StringUtils.isBlank(subject)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "邮件主题不能为空");
        }
        if (StringUtils.isBlank(content)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST.getCode(), "邮件正文不能为空");
        }
    }

    private InternetAddress fromAddress() throws MessagingException {
        try {
            return new InternetAddress(mailUsername, mailProperties.getFromName(), "UTF-8");
        } catch (UnsupportedEncodingException e) {
            // 显示名编码不支持时退回纯地址,不影响投递
            return new InternetAddress(mailUsername);
        }
    }

    private String cut(String text, int limit) {
        if (text == null) {
            return null;
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
