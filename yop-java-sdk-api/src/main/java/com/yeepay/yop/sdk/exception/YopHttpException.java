/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.exception;

import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_INVOKE_IO_UNEXPECTED_RESPONSE;

/**
 * title: Yop-http调用异常<br>
 * description: 描述<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2023/3/27
 */
public class YopHttpException extends RuntimeException implements YopTracedException {
    private static final long serialVersionUID = -1L;

    public YopHttpException(String message) {
        super(message);
    }

    public YopHttpException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * 网关应答的 HTTP 状态码，连接阶段失败等没有应答时为 0
     */
    private int statusCode;

    private String requestId;

    public YopHttpException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    @Override
    public String getErrorCode() {
        return SDK_INVOKE_IO_UNEXPECTED_RESPONSE;
    }

    @Override
    public String getRequestId() {
        return null == requestId ? "" : requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public void setStatusCode(int statusCode) {
        this.statusCode = statusCode;
    }
}
