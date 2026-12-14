/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.service.common.YopClient;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import org.junit.Assert;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * title: L1-1 失败日志可排障且不泄露报文<br>
 * description: 只看 INFO 及以上级别：要有请求号、接口、域名、状态码、耗时；不能有业务参数、应答报文和 Authorization<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class LogSafetyTest {

    private static final String SECRET_PARAM = "secret-card-no-6222020000000000";

    private static final String SECRET_BODY = "secret-response-body-value";

    /**
     * slf4j-simple 1.7.21 初始化时缓存了输出流，System.setErr 无效，这里临时替换它的 TARGET_STREAM
     */
    private List<String> captureInfoAndAbove(Runnable action) throws Exception {
        LoggerFactory.getLogger(LogSafetyTest.class).debug("init logger");
        Field target = Class.forName("org.slf4j.impl.SimpleLogger").getDeclaredField("TARGET_STREAM");
        target.setAccessible(true);
        PrintStream origin = (PrintStream) target.get(null);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        target.set(null, new PrintStream(buffer, true));
        try {
            action.run();
        } finally {
            target.set(null, origin);
        }
        List<String> lines = new ArrayList<>();
        for (String line : new String(buffer.toByteArray(), StandardCharsets.UTF_8).split("\n")) {
            if (line.contains(" INFO ") || line.contains(" WARN ") || line.contains(" ERROR ")) {
                lines.add(line);
            }
        }
        return lines;
    }

    @Test
    public void failureLogHasFieldsWithoutContent() throws Exception {
        try (LocalGateway gateway = new LocalGateway().echoRequestId()) {
            YopClient client = CompatSupport.client(gateway.serverRoot());
            gateway.respond(500, "{\"oops\":\"" + SECRET_BODY + "\"");
            List<String> lines = captureInfoAndAbove(() -> {
                YopRequest request = CompatSupport.request();
                request.addParameter("cardNo", SECRET_PARAM);
                try {
                    client.request(request);
                    Assert.fail();
                } catch (RuntimeException expected) {
                    // 500 且错误体不合法
                }
            });
            String all = String.join("\n", lines);
            String failLine = lines.stream().filter(l -> l.contains("Request Fail")).findFirst().orElse("");
            Assert.assertTrue(all, failLine.contains("requestId:" + gateway.lastRequestId()));
            Assert.assertTrue(failLine.contains("apiUri:" + CompatSupport.API_URI));
            Assert.assertTrue(failLine.contains("serverRoot:" + gateway.serverRoot()));
            Assert.assertTrue(failLine.contains("httpStatus:500"));
            Assert.assertTrue(failLine.contains("elapsedMillis:"));
            Assert.assertTrue(all, all.contains("YopErrorResponse ParseFail, statusCode:500, contentLength:"));
            Assert.assertFalse(all, all.contains(SECRET_PARAM));
            Assert.assertFalse(all, all.contains(SECRET_BODY));
            Assert.assertFalse(all, all.contains("YOP-RSA2048-SHA256"));
        }
    }

    @Test
    public void requestToStringMasksAuthorization() {
        com.yeepay.yop.sdk.internal.DefaultRequest<YopRequest> request = new com.yeepay.yop.sdk.internal.DefaultRequest<>(
                CompatSupport.request(), "test");
        request.addHeader("Authorization", "YOP-RSA2048-SHA256 yop-auth-v3/app/x/1800/headers/signature");
        Assert.assertFalse(request.toString().contains("YOP-RSA2048-SHA256"));
        Assert.assertTrue(request.toString().contains("Authorization: ******"));
    }
}
