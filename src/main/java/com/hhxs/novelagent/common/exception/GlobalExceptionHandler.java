package com.hhxs.novelagent.common.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.hhxs.novelagent.common.constants.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器
 * 处理 Sa-Token 异常，包括被踢下线等情况
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 未登录异常
     * 包括：未登录、Token 过期、被踢下线等情况
     *
     * @param e 未登录异常
     * @return 错误响应
     */
    @ExceptionHandler(NotLoginException.class)
    public Result<Void> handleNotLoginException(NotLoginException e) {
        // 判断异常类型，返回更精确的错误信息
        String message;
        switch (e.getType()) {
            case NotLoginException.NOT_TOKEN:
                message = "未提供Token";
                break;
            case NotLoginException.INVALID_TOKEN:
                message = "Token无效";
                break;
            case NotLoginException.TOKEN_TIMEOUT:
                message = "Token已过期";
                break;
            case NotLoginException.BE_REPLACED:
                // 同端互斥登录：用户被其他设备踢下线
                message = "您的账号已在其他设备登录，被迫下线";
                log.warn("用户被踢下线: message={}", e.getMessage());
                break;
            case NotLoginException.KICK_OUT:
                // 管理员强制踢下线
                message = "已被管理员强制下线";
                log.warn("用户被管理员踢下线: message={}", e.getMessage());
                break;
            default:
                message = "请先登录";
                break;
        }
        return Result.error(401, message);
    }

    /**
     * 无权限异常
     *
     * @param e 无权限异常
     * @return 错误响应
     */
    @ExceptionHandler(NotPermissionException.class)
    public Result<Void> handleNotPermissionException(NotPermissionException e) {
        return Result.error(403, "无权限访问");
    }

    /**
     * 参数校验异常
     *
     * @param e 参数校验异常
     * @return 错误响应
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getAllErrors().get(0).getDefaultMessage();
        return Result.error(400, message);
    }

    @ExceptionHandler(DocumentException.class)
    public Result<Void> handleDocumentException(DocumentException e) {
        return Result.error(409,new StringBuilder(e.getMessage()).append(",请稍后再试").toString());
    }

    /**
     * RAG 对话相关业务异常
     *
     * @param e RAG 对话异常
     * @return 错误响应（状态码由异常子类的 getHttpStatus() 决定）
     */
    @ExceptionHandler(RAGChatException.class)
    public Result<Void> handleRAGChatException(RAGChatException e) {
        log.warn("RAG对话异常: type={}, message={}", e.getClass().getSimpleName(), e.getMessage());
        return Result.error(e.getHttpStatus(), e.getMessage());
    }

    /**
     * 其他异常
     *
     * @param e 异常
     * @return 错误响应
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return Result.error("系统异常，请稍后重试");
    }
}
