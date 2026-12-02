/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.exception;

import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_INVOKE_REQUEST_PARAM_FORMAT;

/**
 * title: 请求参数异常<br>
 * description: 参数类型或必填项不对，字段名从 getParamName() 读取，不拼进 getMessage()<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class YopParamException extends YopClientException {

    private static final long serialVersionUID = -1L;

    private final String paramName;

    public YopParamException(String paramName, String message) {
        super(message);
        this.paramName = paramName;
        setErrorCode(SDK_INVOKE_REQUEST_PARAM_FORMAT);
    }

    public YopParamException(String paramName, String message, Throwable cause) {
        super(message, cause);
        this.paramName = paramName;
        setErrorCode(SDK_INVOKE_REQUEST_PARAM_FORMAT);
    }

    public String getParamName() {
        return paramName;
    }
}
