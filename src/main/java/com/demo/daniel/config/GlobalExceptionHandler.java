package com.demo.daniel.config;

import com.demo.daniel.exception.BaseException;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 处理业务异常,BusinessException / AuthException 都按自带 code 返回
    @ExceptionHandler(BaseException.class)
    public ApiResponse<Void> handleBusinessException(BaseException e) {
        log.warn("业务异常: {}", e.getMessage());
        return ApiResponse.error(e.getCode(), e.getMessage());
    }

    // 处理权限不足,捕获 AccessDeniedException 而非其子类,兼容各版本的鉴权异常
    @ExceptionHandler(AccessDeniedException.class)
    public ApiResponse<Void> handleAccessDenied(AccessDeniedException e) {
        log.warn("权限不足: {}", e.getMessage());
        return ApiResponse.error(ErrorCode.FORBIDDEN.getCode(), "权限不足");
    }

    // 请求体缺失、JSON 不合法、字段类型对不上,原异常会把内部类名暴露出去,这里统一收敛
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ApiResponse<Void> handleNotReadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败: {}", e.getMessage());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "请求体缺失或格式错误,请检查 JSON 是否合法");
    }

    // 必填的请求参数没传
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ApiResponse<Void> handleMissingParam(MissingServletRequestParameterException e) {
        log.warn("缺少请求参数: {}", e.getParameterName());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "缺少必填参数: " + e.getParameterName());
    }

    // 参数值转不成声明的类型,例如 id 传了字母
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ApiResponse<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("参数类型不匹配: {}", e.getName());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "参数 " + e.getName() + " 类型不正确");
    }

    // Content-Type 与接口声明不一致,比如给 multipart 接口发了 JSON
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ApiResponse<Void> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException e) {
        log.warn("请求类型不支持: {}", e.getContentType());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "不支持的请求类型: " + e.getContentType());
    }

    // 请求方法与接口声明不一致
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ApiResponse<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方法不支持: {}", e.getMethod());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "请求方法 " + e.getMethod() + " 不被该接口支持");
    }

    // 上传文件超过 spring.servlet.multipart 限制
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ApiResponse<Void> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        log.warn("文件大小超出限制: {}", e.getMessage());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "文件大小超出限制,请压缩后重新上传");
    }

    // multipart 接口少传了文件字段,比如用 JSON 请求了上传接口
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ApiResponse<Void> handleMissingPart(MissingServletRequestPartException e) {
        log.warn("缺少请求部分: {}", e.getRequestPartName());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "缺少上传项: " + e.getRequestPartName());
    }

    // 必填的请求头没传
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ApiResponse<Void> handleMissingHeader(MissingRequestHeaderException e) {
        log.warn("缺少请求头: {}", e.getHeaderName());
        return ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), "缺少必填请求头: " + e.getHeaderName());
    }

    // 处理其他异常
    @ExceptionHandler(Exception.class)
    public ApiResponse<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return ApiResponse.error(ErrorCode.INTERNAL_SERVER_ERROR);
    }
}
