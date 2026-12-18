package com.demo.daniel.aspect;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.model.entity.LogOperate;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.entity.LogStatus;
import com.demo.daniel.repository.LogOperateRepository;
import com.demo.daniel.util.IpUtils;
import com.demo.daniel.util.JsonUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.time.StopWatch;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.demo.daniel.util.AppConstants.*;

@Slf4j
@Aspect
@Component
public class LogOperateAspect {

    @Autowired
    private LogOperateRepository logOperateRepository;

    @Around("@annotation(operateLog)")
    public Object logOperation(ProceedingJoinPoint joinPoint, OperateLog operateLog) throws Throwable {
        StopWatch stopwatch = StopWatch.createStarted();
        String username = String.valueOf(SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        HttpServletRequest request = IpUtils.getCurrentRequest();
        String ip = IpUtils.getClientIp(request);

        LogOperate logOperate = new LogOperate();
        logOperate.setModule(operateLog.module());
        logOperate.setName(operateLog.name());
        logOperate.setType(operateLog.type().length > 0 ? operateLog.type()[0] : LogOperateType.OTHER);
        logOperate.setCreateTime(LocalDateTime.now());
        logOperate.setUsername(StringUtils.abbreviate(username, LOG_TEXT_LENGTH_LIMIT));
        logOperate.setIp(ip);
        logOperate.setAddress(IpUtils.getLocationByIp(ip));
        logOperate.setUserAgent(StringUtils.abbreviate(IpUtils.getUserAgent(request), LOG_TEXT_LENGTH_LIMIT));
        logOperate.setRequestUri(request.getRequestURI());
        logOperate.setRequestMethod(request.getMethod());
        // 富文本正文整段都在参数里,不给上限日志表会无限膨胀
        logOperate.setRequestParameters(
                StringUtils.abbreviate(getRequestParameters(request, joinPoint), REQUEST_PARAMETERS_LENGTH_LIMIT));

        // Execute the method and handle result
        try {
            Object result = joinPoint.proceed();
            logOperate.setStatus(LogStatus.SUCCESS);
            logOperate.setResultMessage("Operation successful");
            return result;
        } catch (Throwable cause) {
            logOperate.setStatus(LogStatus.FAILURE);
            // 很多异常没有 message,不能直接取长度
            logOperate.setResultMessage(StringUtils.abbreviate(cause.getMessage(), RESULT_MESSAGE_LENGTH_LIMIT));
            throw cause;
        } finally {
            // Set duration
            stopwatch.stop();
            logOperate.setDuration(stopwatch.getTime(TimeUnit.MILLISECONDS));
            // Save to database
            saveQuietly(logOperate);
        }
    }

    /**
     * 日志只是旁路记录,写失败不能把业务一起带崩
     */
    private void saveQuietly(LogOperate logOperate) {
        try {
            logOperateRepository.save(logOperate);
        } catch (Exception e) {
            log.error("操作日志入库失败: {}", e.getMessage());
        }
    }

    private String getRequestParameters(HttpServletRequest request, ProceedingJoinPoint joinPoint) {
        Map<String, Object> parameterMap = new HashMap<>();

        request.getParameterMap().forEach((key, value) -> parameterMap.put(key, String.join(",", value)));

        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String[] paramNames = signature.getParameterNames();
        Object[] args = joinPoint.getArgs();
        for (int i = 0; i < args.length; i++) {
            if (args[i] != null && !(args[i] instanceof HttpServletRequest)) {
                parameterMap.put(paramNames[i] != null ? paramNames[i] : "param" + i, args[i]);
            }
        }

        if (request instanceof ContentCachingRequestWrapper) {
            byte[] content = ((ContentCachingRequestWrapper) request).getContentAsByteArray();
            if (content.length > 0) {
                parameterMap.put("jsonBody", new String(content, StandardCharsets.UTF_8));
            }
        }

        if (request instanceof MultipartHttpServletRequest) {
            ((MultipartHttpServletRequest) request).getFileMap().forEach((key, file) -> parameterMap.put(key, file.getOriginalFilename()));
        }

        return JsonUtils.toJson(parameterMap);
    }
}
