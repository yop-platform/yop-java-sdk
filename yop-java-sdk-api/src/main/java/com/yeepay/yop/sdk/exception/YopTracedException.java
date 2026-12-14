/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.exception;

/**
 * title: 可读取错误码与请求号的异常<br>
 * description: 商户可统一 catch RuntimeException 后判断是否实现本接口。错误码与请求号不拼进 getMessage()<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public interface YopTracedException {

    /**
     * @return 错误码，SDK 侧错误见 ExceptionConstants，网关业务错误为网关返回的 code
     */
    String getErrorCode();

    /**
     * @return 请求号，与请求头 x-yop-request-id 一致；请求未发出或熔断时为空字符串
     */
    String getRequestId();

    /**
     * 在异常链上查找第一个可读取错误码的异常
     *
     * @param ex 异常
     * @return 找不到时返回 null
     */
    static YopTracedException find(Throwable ex) {
        Throwable current = ex;
        for (int depth = 0; null != current && depth < 16; depth++) {
            if (current instanceof YopTracedException) {
                return (YopTracedException) current;
            }
            current = current.getCause();
        }
        return null;
    }
}
