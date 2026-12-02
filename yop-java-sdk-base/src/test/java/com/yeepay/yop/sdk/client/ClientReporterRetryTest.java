/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.Lists;
import com.yeepay.yop.sdk.client.metric.report.YopReport;
import com.yeepay.yop.sdk.client.metric.report.YopReportException;
import com.yeepay.yop.sdk.client.metric.report.host.YopHostStatusChangePayload;
import com.yeepay.yop.sdk.client.metric.report.host.YopHostStatusChangeReport;
import com.yeepay.yop.sdk.exception.YopHttpException;
import com.yeepay.yop.sdk.exception.YopServiceException;
import com.yeepay.yop.sdk.utils.JsonUtils;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Deque;
import java.util.List;

/**
 * title: B3 上报有限回队<br>
 * description: 只有连接阶段异常回队，默认首次失败后再发 2 次，一共 3 次<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class ClientReporterRetryTest {

    private static final String PROVIDER = "", ENV = "reporter_retry_test";

    private Deque<YopReport> queue;

    @Before
    public void setUp() {
        queue = ClientReporter.currentReportQueue(PROVIDER, ENV);
        queue.clear();
    }

    private List<YopReport> reports() {
        return Lists.newArrayList(new YopHostStatusChangeReport(new YopHostStatusChangePayload("h", "OPEN", "CLOSED")));
    }

    private Throwable wrap(Throwable networkEx) {
        // 与 YopRemoteReporter 抛出的层次一致：YopReportException -> YopHttpException -> 网络异常
        return new YopReportException("Remote Report Fail For Server Error, ex:",
                new YopHttpException("Unable to execute HTTP request", networkEx));
    }

    @Test
    public void connectExceptionRequeuedThenDroppedAfterThreeAttempts() {
        List<YopReport> reports = reports();
        Throwable ex = wrap(new UnknownHostException("no-such-host"));

        ClientReporter.onReportSendFail(PROVIDER, ENV, reports, ex);
        Assert.assertEquals(1, queue.size());
        ClientReporter.onReportSendFail(PROVIDER, ENV, Lists.newArrayList(queue.poll()), ex);
        Assert.assertEquals(1, queue.size());
        ClientReporter.onReportSendFail(PROVIDER, ENV, Lists.newArrayList(queue.poll()), ex);
        Assert.assertEquals("第 3 次失败后丢弃", 0, queue.size());
    }

    @Test
    public void connectTimeoutRequeued() {
        ClientReporter.onReportSendFail(PROVIDER, ENV, reports(), wrap(new SocketTimeoutException("connect timed out")));
        Assert.assertEquals(1, queue.size());
        ClientReporter.onReportSendFail(PROVIDER, ENV, reports(), wrap(new ConnectException("Connection refused (Connection refused)")));
        Assert.assertEquals(2, queue.size());
    }

    @Test
    public void readTimeoutAndServiceErrorNotRequeued() {
        ClientReporter.onReportSendFail(PROVIDER, ENV, reports(), wrap(new SocketTimeoutException("Read timed out")));
        Assert.assertEquals(0, queue.size());
        ClientReporter.onReportSendFail(PROVIDER, ENV, reports(),
                new YopReportException("Remote Report Fail For Server Error, ex:", new YopServiceException("鉴权认证失败")));
        Assert.assertEquals(0, queue.size());
    }

    @Test
    public void sendFailCountNotSerialized() throws Exception {
        YopHostStatusChangeReport report = new YopHostStatusChangeReport(new YopHostStatusChangePayload("h", "OPEN", "CLOSED"));
        report.increaseSendFailCount();
        JsonNode node = JsonUtils.getObjectMapper().readTree(JsonUtils.toJsonString(report));
        Assert.assertFalse(node.has("sendFailCount"));
    }
}
