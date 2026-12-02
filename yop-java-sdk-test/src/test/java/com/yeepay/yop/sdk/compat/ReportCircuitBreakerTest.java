/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.YopConstants;
import com.yeepay.yop.sdk.service.common.YopClient;
import org.junit.Assert;
import org.junit.Test;

/**
 * title: B2-1 上报失败不进域名熔断<br>
 * description: 默认规则 count=1，Sentinel 在异常数超过 count 时熔断，即 5 分钟内 2 次异常熔断 15 分钟。主域名熔断后请求会切到备域名，
 * 用两个本地网关观察请求落在哪个域名上<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class ReportCircuitBreakerTest {

    private static final String SUCCESS = "{\"state\":\"SUCCESS\",\"result\":{\"a\":1}}";

    @Test
    public void reportFailureDoesNotBlockHost() throws Exception {
        try (LocalGateway primary = new LocalGateway(); LocalGateway backup = new LocalGateway()) {
            YopClient client = CompatSupport.client(primary.serverRoot(), backup.serverRoot());
            backup.respond(200, SUCCESS);

            primary.respond(502, "");
            for (int i = 0; i < 3; i++) {
                try {
                    client.request(CompatSupport.request().withApiUri(YopConstants.REPORT_API_URI));
                    Assert.fail("report should fail");
                } catch (RuntimeException expected) {
                    // 上报失败
                }
            }

            primary.respond(200, SUCCESS);
            int primaryHits = primary.hits(), backupHits = backup.hits();
            client.request(CompatSupport.request());
            Assert.assertEquals("业务请求应仍打到主域名", primaryHits + 1, primary.hits());
            Assert.assertEquals(backupHits, backup.hits());
        }
    }

    @Test
    public void businessFailureStillBlocksHost() throws Exception {
        try (LocalGateway primary = new LocalGateway(); LocalGateway backup = new LocalGateway()) {
            YopClient client = CompatSupport.client(primary.serverRoot(), backup.serverRoot());
            backup.respond(200, SUCCESS);

            primary.respond(502, "");
            for (int i = 0; i < 2; i++) {
                try {
                    client.request(CompatSupport.request());
                    Assert.fail("request should fail");
                } catch (RuntimeException expected) {
                    // 业务失败 2 次，按默认规则熔断主域名
                }
            }

            primary.respond(200, SUCCESS);
            int primaryHits = primary.hits(), backupHits = backup.hits();
            client.request(CompatSupport.request());
            Assert.assertEquals("主域名已熔断，不应再收到请求", primaryHits, primary.hits());
            Assert.assertEquals(backupHits + 1, backup.hits());
        }
    }
}
