/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.exception.YopHttpException;
import com.yeepay.yop.sdk.exception.YopServiceException;
import com.yeepay.yop.sdk.exception.YopUnknownException;
import com.yeepay.yop.sdk.service.common.YopClient;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import com.yeepay.yop.sdk.service.common.response.YopResponse;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * title: 兼容基线<br>
 * description: 冻结升级前各场景下商户拿到的异常类型和 getMessage() 文案。
 * 升级后用同一份用例回归，失败说明改动碰了兼容清单。<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class CompatBaselineTest {

    private static final String RATE_LIMIT_BODY = "{\"code\":\"40029\",\"subCode\":\"sys.limit.rate-limit\","
            + "\"message\":\"访问受限\",\"subMessage\":\"频控限制\"}";

    private static LocalGateway gateway;

    private static YopClient client;

    @BeforeClass
    public static void setUp() throws Exception {
        gateway = new LocalGateway();
        client = CompatSupport.client(gateway.serverRoot());
    }

    @AfterClass
    public static void tearDown() {
        gateway.close();
    }

    private String resource() {
        return gateway.serverRoot() + CompatSupport.API_URI;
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
    public void success() {
        gateway.respond(200, "{\"state\":\"SUCCESS\",\"result\":{\"a\":1}}");
        YopResponse response = client.request(CompatSupport.request());
        Assert.assertEquals("{\"a\":1}", response.getStringResult());
    }

    @Test
    public void badRequest() {
        gateway.respond(400, "{\"code\":\"40044\",\"message\":\"bad\"}");
        RuntimeException e = invoke();
        Assert.assertEquals(YopServiceException.class, e.getClass());
        Assert.assertEquals("ReqParam Illegal, Bad Request, statusCode:400, resource:" + resource(),
                ((YopServiceException) e).getErrorMessage());
        Assert.assertEquals(YopServiceException.ErrorType.Client, ((YopServiceException) e).getErrorType());
    }

    @Test
    public void rateLimitWithStandardBody() {
        gateway.respond(429, RATE_LIMIT_BODY);
        RuntimeException e = invoke();
        Assert.assertEquals(YopServiceException.class, e.getClass());
        Assert.assertEquals("ReqParam Illegal, Bad Request, statusCode:429, resource:" + resource(),
                ((YopServiceException) e).getErrorMessage());
        Assert.assertEquals(YopServiceException.ErrorType.Client, ((YopServiceException) e).getErrorType());
    }

    @Test
    public void rateLimitWithIllegalBody() {
        gateway.respond(429, "<html>busy</html>");
        RuntimeException e = invoke();
        Assert.assertEquals(YopServiceException.class, e.getClass());
        Assert.assertEquals("ReqParam Illegal, Bad Request, statusCode:429, resource:" + resource(),
                ((YopServiceException) e).getErrorMessage());
    }

    @Test
    public void serverErrorWithStandardBody() {
        gateway.respond(500, "{\"requestId\":\"r1\",\"code\":\"40047\",\"message\":\"鉴权认证失败\","
                + "\"subCode\":\"isv.x\",\"subMessage\":\"验签失败\"}");
        RuntimeException e = invoke();
        Assert.assertEquals(YopServiceException.class, e.getClass());
        Assert.assertEquals("鉴权认证失败 (Status Code: 500; Error Code: 40047; Sub Code: isv.x; "
                + "Sub Message: 验签失败; Request ID: r1; docUrl: null)", e.getMessage());
    }

    @Test
    public void serverErrorWithIllegalBody() {
        gateway.respond(500, "not json");
        RuntimeException e = invoke();
        Assert.assertEquals(YopServiceException.class, e.getClass());
        Assert.assertEquals("Internal Server Error (Status Code: 500; Error Code: null; Sub Code: null; "
                + "Sub Message: null; Request ID: local-request-id; docUrl: null)", e.getMessage());
    }

    @Test
    public void badGateway() {
        gateway.respond(502, "");
        assertUnknownWrapsHttp(invoke(), "ResponseError, Unexpected Response, statusCode:502, resource:" + resource());
    }

    @Test
    public void notFound() {
        gateway.respond(404, "");
        assertUnknownWrapsHttp(invoke(), "ResponseError, Unexpected Response, statusCode:404, resource:" + resource());
    }

    @Test
    public void readTimeout() {
        gateway.respond(200, "{\"state\":\"SUCCESS\",\"result\":{}}").delay(1500);
        try {
            YopRequest request = CompatSupport.request();
            request.getRequestConfig().setReadTimeout(300);
            RuntimeException e = invoke(client, request);
            assertUnknownWrapsHttp(e, "Unable to execute HTTP request, requestId:");
        } finally {
            gateway.delay(0);
        }
    }

    @Test
    public void connectionRefused() {
        RuntimeException e = invoke(CompatSupport.client("http://127.0.0.1:1/yop-center"), CompatSupport.request());
        assertUnknownWrapsHttp(e, "Unable to execute HTTP request, requestId:");
    }

    @Test
    public void unknownHost() {
        RuntimeException e = invoke(CompatSupport.client("http://no-such-host.invalid/yop-center"), CompatSupport.request());
        assertUnknownWrapsHttp(e, "Unable to execute HTTP request, requestId:");
    }

    /**
     * 502、404 和网络异常，商户拿到的是 YopUnknownException，cause 才是 YopHttpException
     */
    private void assertUnknownWrapsHttp(RuntimeException e, String causeMessagePrefix) {
        Assert.assertEquals(YopUnknownException.class, e.getClass());
        Assert.assertEquals("UnExpected Error, ", e.getMessage());
        Assert.assertTrue(e.getCause() instanceof YopHttpException);
        Assert.assertTrue(e.getCause().getMessage(), e.getCause().getMessage().startsWith(causeMessagePrefix));
    }
}
