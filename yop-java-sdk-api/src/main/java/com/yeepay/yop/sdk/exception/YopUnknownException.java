/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.exception;

import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_INVOKE_UNEXPECTED;

/**
 * title: Yop未知异常<br>
 * description: 该异常不会重试<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2023/3/27
 */
public class YopUnknownException extends RuntimeException implements YopTracedException {
    private static final long serialVersionUID = -1L;

    public YopUnknownException(String message) {
        super(message);
    }

    public YopUnknownException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * 路由层会把网络异常、502/404 等包成本异常，错误码、请求号、状态码取自异常链上的原始异常
     *
     * @return 错误码
     */
    @Override
    public String getErrorCode() {
        final YopTracedException origin = YopTracedException.find(getCause());
        return null != origin ? origin.getErrorCode() : SDK_INVOKE_UNEXPECTED;
    }

    @Override
    public String getRequestId() {
        final YopTracedException origin = YopTracedException.find(getCause());
        return null != origin ? origin.getRequestId() : "";
    }

    /**
     * @return 原始异常的 HTTP 状态码，没有应答时为 0
     */
    public int getStatusCode() {
        for (Throwable item = getCause(); null != item && item != item.getCause(); item = item.getCause()) {
            if (item instanceof YopHttpException) {
                return ((YopHttpException) item).getStatusCode();
            }
            if (item instanceof YopServiceException) {
                return ((YopServiceException) item).getStatusCode();
            }
        }
        return 0;
    }
}
