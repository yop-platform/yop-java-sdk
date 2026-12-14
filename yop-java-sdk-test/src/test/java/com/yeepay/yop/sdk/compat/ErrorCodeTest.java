/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.constants.ExceptionConstants;
import com.yeepay.yop.sdk.exception.YopClientException;
import com.yeepay.yop.sdk.exception.YopHostBlockException;
import com.yeepay.yop.sdk.exception.YopNetworkException;
import com.yeepay.yop.sdk.exception.YopParamException;
import com.yeepay.yop.sdk.exception.YopServiceException;
import com.yeepay.yop.sdk.exception.YopTracedException;
import com.yeepay.yop.sdk.exception.YopUnknownException;
import com.yeepay.yop.sdk.service.common.YopClient;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import com.yeepay.yop.sdk.service.common.response.YopResponse;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/**
 * title: E1、B4、B5 错误码、请求号与状态码<br>
 * description: 新字段只从新方法读取，异常类型和 errorMessage 与兼容基线一致<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class ErrorCodeTest {

    private LocalGateway gateway;

    private YopClient client;

    @Before
    public void setUp() throws Exception {
        gateway = new LocalGateway().echoRequestId();
        client = CompatSupport.client(gateway.serverRoot());
    }

    @After
    public void tearDown() {
        gateway.close();
    }

    private RuntimeException invoke(YopClient yopClient, YopRequest request) {
        try {
            yopClient.request(request);
        } catch (RuntimeException e) {
            return e;
        }
        throw new AssertionError("expected exception");
    }

    private RuntimeException invoke() {
        return invoke(client, CompatSupport.request());
    }

    @Test
    public void successHasHttpStatus() {
        gateway.respond(200, "{\"state\":\"SUCCESS\",\"result\":{\"a\":1}}");
        YopResponse response = client.request(CompatSupport.request());
        Assert.assertEquals(200, response.getMetadata().getHttpStatus());
    }

    @Test
    public void badRequestHasStatusAndRequestId() {
        gateway.respond(400, "{}");
        YopServiceException e = (YopServiceException) invoke();
        Assert.assertEquals(400, e.getStatusCode());
        Assert.assertEquals(gateway.lastRequestId(), e.getRequestId());
        Assert.assertTrue(e.getErrorMessage().startsWith("ReqParam Illegal, Bad Request, statusCode:400"));
    }

    @Test
    public void rateLimitWithStandardBody() {
        gateway.respond(429, "{\"code\":\"40029\",\"subCode\":\"sys.limit.rate-limit\",\"message\":\"访问受限\",\"subMessage\":\"频控限制\"}");
        YopServiceException e = (YopServiceException) invoke();
        Assert.assertEquals("ReqParam Illegal, Bad Request, statusCode:429, resource:" + gateway.serverRoot() + CompatSupport.API_URI,
                e.getErrorMessage());
        Assert.assertEquals(YopServiceException.ErrorType.Client, e.getErrorType());
        Assert.assertEquals(429, e.getStatusCode());
        Assert.assertEquals("40029", e.getErrorCode());
        Assert.assertEquals("sys.limit.rate-limit", e.getSubErrorCode());
        Assert.assertEquals("访问受限(频控限制)", e.getSubMessage());
        Assert.assertEquals(gateway.lastRequestId(), e.getRequestId());
    }

    @Test
    public void rateLimitWithIllegalBody() {
        gateway.respond(429, "<html>busy</html>");
        YopServiceException e = (YopServiceException) invoke();
        Assert.assertTrue(e.getErrorMessage().startsWith("ReqParam Illegal, Bad Request, statusCode:429"));
        Assert.assertEquals(429, e.getStatusCode());
        Assert.assertNull(e.getErrorCode());
        Assert.assertNull(e.getSubMessage());
    }

    @Test
    public void badGatewayCodeAndStatus() {
        gateway.respond(502, "");
        YopUnknownException e = (YopUnknownException) invoke();
        Assert.assertEquals("UnExpected Error, ", e.getMessage());
        Assert.assertEquals(ExceptionConstants.SDK_INVOKE_IO_UNEXPECTED_RESPONSE, e.getErrorCode());
        Assert.assertEquals(502, e.getStatusCode());
        Assert.assertEquals(gateway.lastRequestId(), e.getRequestId());
    }

    @Test
    public void notFoundCodeAndStatus() {
        gateway.respond(404, "");
        YopUnknownException e = (YopUnknownException) invoke();
        Assert.assertEquals(404, e.getStatusCode());
        Assert.assertEquals(ExceptionConstants.SDK_INVOKE_IO_UNEXPECTED_RESPONSE, e.getErrorCode());
    }

    @Test
    public void readTimeoutNotRetried() {
        gateway.respond(200, "{\"state\":\"SUCCESS\",\"result\":{}}").delay(1500);
        YopRequest request = CompatSupport.request();
        request.getRequestConfig().setReadTimeout(300);
        YopUnknownException e = (YopUnknownException) invoke(client, request);
        Assert.assertEquals("sdk.invoke.io.read-timeout", e.getErrorCode());
        YopNetworkException network = (YopNetworkException) e.getCause();
        Assert.assertFalse(network.isRetryable());
        Assert.assertEquals(gateway.lastRequestId(), e.getRequestId());
        Assert.assertEquals("读超时不因为新错误码被多试一次", 1, gateway.hits());
    }

    @Test
    public void connectionRefused() {
        YopUnknownException e = (YopUnknownException) invoke(CompatSupport.client("http://127.0.0.1:1/yop-center"),
                CompatSupport.request());
        Assert.assertEquals("sdk.invoke.io.connection-refused", e.getErrorCode());
        Assert.assertTrue(((YopNetworkException) e.getCause()).isRetryable());
        Assert.assertFalse(e.getRequestId().isEmpty());
        Assert.assertTrue(e.getCause().getMessage().startsWith("Unable to execute HTTP request, requestId:"));
    }

    @Test
    public void unknownHost() {
        YopUnknownException e = (YopUnknownException) invoke(CompatSupport.client("http://no-such-host.invalid/yop-center"),
                CompatSupport.request());
        Assert.assertEquals("sdk.invoke.io.unknown-host", e.getErrorCode());
    }

    @Test
    public void paramError() {
        try {
            CompatSupport.request().addParameter("amount", (Object) null);
            Assert.fail();
        } catch (YopParamException e) {
            Assert.assertEquals("ReqParam Illegal, ParamValue IsNull, name:amount", e.getMessage());
            Assert.assertEquals("amount", e.getParamName());
            Assert.assertEquals(ExceptionConstants.SDK_INVOKE_REQUEST_PARAM_FORMAT, e.getErrorCode());
        }
    }

    @Test
    public void clientErrorClassification() {
        Assert.assertEquals(ExceptionConstants.SDK_CONFIG_PARAM_FORMAT,
                new YopClientException("ConfigProblem, IsvPrivateKey Format Error").getErrorCode());
        Assert.assertEquals(ExceptionConstants.SDK_CONFIG_RUNTIME_DEPENDENCY,
                new YopClientException("SystemError, YopSm4Encryptor InitFail, ex:",
                        new NoClassDefFoundError("org/bouncycastle/jce/provider/BouncyCastleProvider")).getErrorCode());
        Assert.assertEquals(ExceptionConstants.SDK_INVOKE_REQUEST_PARAM_FORMAT,
                new YopClientException("ReqParam Illegal, ApiUri, value:x").getErrorCode());
        Assert.assertEquals(ExceptionConstants.SDK_INVOKE_UNEXPECTED,
                new YopClientException("illegal signature").getErrorCode());
        Assert.assertEquals("", new YopClientException("x").getRequestId());
    }

    @Test
    public void hostBlocked() {
        YopHostBlockException e = new YopHostBlockException("ServerRoot Blocked, ex:");
        Assert.assertEquals(ExceptionConstants.SDK_INVOKE_HOST_BLOCKED, e.getErrorCode());
        Assert.assertEquals("", e.getRequestId());
        Assert.assertSame(e, YopTracedException.find(new YopUnknownException("UnExpected Error, ", e).getCause()));
        Assert.assertEquals(ExceptionConstants.SDK_INVOKE_HOST_BLOCKED,
                new YopUnknownException("UnExpected Error, ", e).getErrorCode());
    }

    @Test
    public void unknownWithoutCause() {
        YopUnknownException e = new YopUnknownException("UnExpected Error, ", new IllegalStateException("x"));
        Assert.assertEquals(ExceptionConstants.SDK_INVOKE_UNEXPECTED, e.getErrorCode());
        Assert.assertEquals("", e.getRequestId());
        Assert.assertEquals(0, e.getStatusCode());
    }
}
