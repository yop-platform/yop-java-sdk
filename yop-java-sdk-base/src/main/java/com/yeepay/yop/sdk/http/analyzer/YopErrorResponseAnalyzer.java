package com.yeepay.yop.sdk.http.analyzer;

import com.yeepay.yop.sdk.exception.YopHttpException;
import com.yeepay.yop.sdk.exception.YopServiceException;
import com.yeepay.yop.sdk.http.HttpResponseAnalyzer;
import com.yeepay.yop.sdk.http.HttpResponseHandleContext;
import com.yeepay.yop.sdk.http.HttpStatus;
import com.yeepay.yop.sdk.http.YopHttpResponse;
import com.yeepay.yop.sdk.model.BaseResponse;
import com.yeepay.yop.sdk.model.YopErrorResponse;
import com.yeepay.yop.sdk.utils.JsonUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * title:YopErrorResponseAnalyzer <br>
 * description: HTTP error response handler for YOP responses.<br>
 * Copyright: Copyright (c) 2017<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author menghao.chen
 * @version 1.0.0
 * @since 17/11/29 17:53
 */
public class YopErrorResponseAnalyzer implements HttpResponseAnalyzer {

    private static final YopErrorResponseAnalyzer INSTANCE = new YopErrorResponseAnalyzer();

    public static YopErrorResponseAnalyzer getInstance() {
        return INSTANCE;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(YopErrorResponseAnalyzer.class);

    private static final int SC_TOO_MANY_REQUESTS = 429;

    private YopErrorResponseAnalyzer() {
    }

    @Override
    public <T extends BaseResponse> boolean analysis(HttpResponseHandleContext context, T response) throws Exception {
        YopHttpResponse httpResponse = context.getResponse();
        int statusCode = httpResponse.getStatusCode();
        // 2xx
        if (statusCode / 100 == HttpStatus.SC_OK / 100 && statusCode != HttpStatus.SC_NO_CONTENT) {
            // not an error
            return false;
        }
        String resource = context.getOriginRequest().getEndpoint() + context.getOriginRequest().getResourcePath();
        final String headerRequestId = response.getMetadata().getYopRequestId();
        // 5xx
        if (statusCode >= HttpStatus.SC_INTERNAL_SERVER_ERROR && statusCode != HttpStatus.SC_BAD_GATEWAY) {
            YopServiceException yse = null;
            final YopErrorResponse yopErrorResponse = parseErrorResponse(httpResponse.readContent(), statusCode);
            if (yopErrorResponse != null && yopErrorResponse.getMessage() != null) {
                yse = new YopServiceException(yopErrorResponse.getMessage());
                yse.setErrorCode(yopErrorResponse.getCode());
                yse.setSubErrorCode(yopErrorResponse.getSubCode());
                yse.setSubMessage(yopErrorResponse.getSubMessage());
                yse.setRequestId(yopErrorResponse.getRequestId());
                yse.setDocUrl(yopErrorResponse.getDocUrl());
            }
            if (yse == null) {
                yse = new YopServiceException(httpResponse.getStatusText());
                yse.setRequestId(headerRequestId);
            }
            yse.setStatusCode(httpResponse.getStatusCode());
            yse.setErrorType(YopServiceException.ErrorType.Service);
            throw yse;
        } else if (statusCode == HttpStatus.SC_BAD_GATEWAY || statusCode == HttpStatus.SC_NOT_FOUND) {
            final YopHttpException httpException = new YopHttpException("ResponseError, Unexpected Response, statusCode:"
                    + statusCode + ", resource:" + resource, statusCode);
            httpException.setRequestId(headerRequestId);
            throw httpException;
        } else {// 4xx
            // 文案保持不变，状态码、请求号及 429 的网关错误体只放进字段
            final YopServiceException invokeEx = new YopServiceException("ReqParam Illegal, Bad Request, statusCode:" + statusCode + ", resource:" + resource);
            invokeEx.setErrorType(YopServiceException.ErrorType.Client);
            invokeEx.setStatusCode(statusCode);
            invokeEx.setRequestId(headerRequestId);
            if (statusCode == SC_TOO_MANY_REQUESTS) {
                fillRateLimitError(invokeEx, parseErrorResponse(httpResponse.readContent(), statusCode));
            }
            throw invokeEx;
        }
    }

    /**
     * 429 标准错误体：code、subCode、requestId 写入对应字段，网关 message 放进 subMessage，网关 subMessage 附在括号里
     */
    private void fillRateLimitError(YopServiceException invokeEx, YopErrorResponse errorResponse) {
        if (null == errorResponse || StringUtils.isBlank(errorResponse.getCode())) {
            return;
        }
        invokeEx.setErrorCode(errorResponse.getCode());
        invokeEx.setSubErrorCode(errorResponse.getSubCode());
        String subMessage = errorResponse.getMessage();
        if (StringUtils.isNotBlank(errorResponse.getSubMessage())) {
            subMessage = StringUtils.isBlank(subMessage) ? errorResponse.getSubMessage()
                    : subMessage + "(" + errorResponse.getSubMessage() + ")";
        }
        invokeEx.setSubMessage(subMessage);
        if (StringUtils.isNotBlank(errorResponse.getRequestId())) {
            invokeEx.setRequestId(errorResponse.getRequestId());
        }
        invokeEx.setDocUrl(errorResponse.getDocUrl());
    }

    /**
     * 解析网关错误体，失败返回 null；日志只记录状态码和报文长度，不记录报文内容
     */
    private YopErrorResponse parseErrorResponse(String content, int statusCode) {
        if (null == content) {
            return null;
        }
        try {
            return JsonUtils.loadFrom(content, YopErrorResponse.class);
        } catch (Exception ex) {
            LOGGER.warn("Response Illegal, YopErrorResponse ParseFail, statusCode:{}, contentLength:{}, exType:{}",
                    statusCode, content.length(), ex.getClass().getName());
            return null;
        }
    }
}
