/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.client;

import com.google.common.collect.Lists;
import com.yeepay.yop.sdk.client.metric.report.YopReport;
import com.yeepay.yop.sdk.client.metric.report.YopReportException;
import com.yeepay.yop.sdk.client.metric.report.host.YopHostStatusChangePayload;
import com.yeepay.yop.sdk.client.metric.report.host.YopHostStatusChangeReport;
import com.yeepay.yop.sdk.config.provider.file.YopHttpClientConfig;
import com.yeepay.yop.sdk.exception.YopHttpException;
import com.yeepay.yop.sdk.invoke.SimpleExceptionAnalyzer;
import com.yeepay.yop.sdk.invoke.model.AnalyzedException;
import com.yeepay.yop.sdk.utils.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.Assert;
import org.junit.Test;

import java.io.InputStream;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * title: C3-1 网络不可达加入重试名单<br>
 * description: SimpleExceptionAnalyzer 按「类型」或「类型:message」精确匹配，不同 JDK 的原文各写一条<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class RetryExceptionsTest {

    private final SimpleExceptionAnalyzer analyzer = new SimpleExceptionAnalyzer(Collections.emptySet(),
            ClientConfiguration.DEFAULT_RETRY_EXCEPTIONS);

    private AnalyzedException analyze(Throwable networkEx) {
        return analyzer.analyze(new YopHttpException("Unable to execute HTTP request", networkEx));
    }

    @Test
    public void networkUnreachableRetried() {
        Assert.assertTrue(analyze(new ConnectException("Network is unreachable (connect failed)")).isNeedRetry());
        Assert.assertTrue(analyze(new SocketException("Network is unreachable (connect failed)")).isNeedRetry());
        Assert.assertTrue(analyze(new ConnectException("Network is unreachable")).isNeedRetry());
        Assert.assertTrue(analyze(new SocketException("Network is unreachable")).isNeedRetry());
    }

    @Test
    public void otherRetryScopeUnchanged() {
        Assert.assertFalse(analyze(new SocketTimeoutException("Read timed out")).isNeedRetry());
        Assert.assertFalse(analyze(new SocketException("Connection reset")).isNeedRetry());
        Assert.assertTrue(analyze(new ConnectException("Connection refused (Connection refused)")).isNeedRetry());
        // JDK13+ 文案，okhttp 客户端依赖这两条切换域名
        Assert.assertTrue(analyze(new ConnectException("Connection refused")).isNeedRetry());
        Assert.assertTrue(analyze(new SocketTimeoutException("Connect timed out")).isNeedRetry());
    }

    @Test
    public void reportRequeuedOnNetworkUnreachable() {
        Deque<YopReport> queue = ClientReporter.currentReportQueue("", "retry_exceptions_test");
        queue.clear();
        ClientReporter.onReportSendFail("", "retry_exceptions_test",
                Lists.newArrayList(new YopHostStatusChangeReport(new YopHostStatusChangePayload("h", "OPEN", "CLOSED"))),
                new YopReportException("Remote Report Fail For Server Error, ex:",
                        new YopHttpException("Unable to execute HTTP request", new SocketException("Network is unreachable"))));
        Assert.assertEquals(1, queue.size());
    }

    /**
     * 默认配置文件与 ClientConfiguration 的默认名单须一致，两处都要改
     */
    @Test
    public void defaultJsonMatchesConstant() throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("config/yop_sdk_config_default.json")) {
            JsonNode node = JsonUtils.getObjectMapper().readTree(in).get("http_client");
            YopHttpClientConfig config = JsonUtils.getObjectMapper().treeToValue(node, YopHttpClientConfig.class);
            Set<String> fromJson = new HashSet<>(config.getRetryExceptions());
            Assert.assertEquals(ClientConfiguration.DEFAULT_RETRY_EXCEPTIONS, fromJson);
        }
    }
}
