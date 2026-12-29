package com.practice.springbootserver.common;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<R<Void>> handleBusiness(BusinessException e, HttpServletRequest request) {
        HttpStatus status = HttpStatus.resolve(e.getCode());
        if (status == null || !status.isError()) {
            
            status = HttpStatus.BAD_REQUEST;
        }
        if (status.is5xxServerError()) {
            log.error("业务异常 {} {} -> code={}, message={}", request.getMethod(), request.getRequestURI(), e.getCode(), e.getMessage(), e);
        } else {
            log.warn("业务异常 {} {} -> code={}, message={}", request.getMethod(), request.getRequestURI(), e.getCode(), e.getMessage());
        }
        return ResponseEntity.status(status).body(R.error(e.getCode(), e.getMessage()));
    }

    /**
     * Sa-Token 未登录/登录失效异常，统一返回 HTTP 401 + code 401，前端据此清理登录态并跳转登录页
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<R<Void>> handleNotLogin(NotLoginException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(R.error(401, resolveNotLoginMessage(e.getType())));
    }

    private String resolveNotLoginMessage(String type) {
        if (NotLoginException.NOT_TOKEN.equals(type)) {
            return "请先登录";
        }
        if (NotLoginException.TOKEN_TIMEOUT.equals(type)) {
            return "登录已过期，请重新登录";
        }
        if (NotLoginException.BE_REPLACED.equals(type)) {
            return "账号已在其他设备登录";
        }
        if (NotLoginException.KICK_OUT.equals(type)) {
            return "账号已被强制下线，请重新登录";
        }
        if (NotLoginException.TOKEN_FREEZE.equals(type)) {
            return "账号已被冻结，请联系管理员";
        }
        if (NotLoginException.NO_PREFIX.equals(type)) {
            return "登录凭证格式错误，请重新登录";
        }
        if (NotLoginException.INVALID_TOKEN.equals(type)) {
            return "登录凭证无效，请重新登录";
        }
        return "未登录或登录已过期，请重新登录";
    }

    @ExceptionHandler({NotPermissionException.class, NotRoleException.class})
    public ResponseEntity<R<Void>> handleNoPermission(Exception e, HttpServletRequest request) {
        log.warn("无操作权限 {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(R.error(403, "没有操作权限"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<R<Void>> handleUnreadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        log.warn("请求参数格式错误 {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, "请求参数格式错误"));
    }

    /** 上传文件超过 spring.servlet.multipart.max-file-size / max-request-size */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<R<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e, HttpServletRequest request) {
        log.warn("上传文件过大 {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, "上传文件过大，请压缩后重试"));
    }

    /** multipart 请求缺少 file 字段 */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<R<Void>> handleMissingPart(MissingServletRequestPartException e, HttpServletRequest request) {
        log.warn("缺少上传文件字段 {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, "请选择要上传的文件"));
    }

    /** 其他 multipart 解析异常（如非 multipart 请求） */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<R<Void>> handleMultipart(MultipartException e, HttpServletRequest request) {
        log.warn("文件上传请求格式错误 {} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(R.error(400, "文件上传请求格式错误"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleException(Exception e) {
        log.error("接口处理异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(R.error(500, "服务器内部错误，请稍后重试"));
    }
}
