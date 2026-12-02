/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.YopConstants;
import com.yeepay.yop.sdk.client.ClientConfiguration;
import com.yeepay.yop.sdk.service.common.YopClient;
import org.junit.Assert;
import org.junit.Test;

import java.net.ServerSocket;

/**
 * title: 主域名连接失败时切到备域名<br>
 * description: apache 与 okhttp 两种客户端在当前 JDK 下都要能切换。okhttp 直接抛 java.net 异常，
 * JDK13+ 的文案(Connection refused)与 JDK8(Connection refused (Connection refused))不同，需要分别写进重试名单<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class FailoverTest {

    private static final String SUCCESS = "{\"state\":\"SUCCESS\",\"result\":{\"a\":1}}";

    private static String deadServerRoot() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return "http://127.0.0.1:" + socket.getLocalPort() + "/yop-center";
        }
    }

    private void assertFailover(String clientImpl) throws Exception {
        try (LocalGateway backup = new LocalGateway()) {
            backup.respond(200, SUCCESS);
            ClientConfiguration configuration = new ClientConfiguration();
            configuration.setClientImpl(clientImpl);
            YopClient client = CompatSupport.client(deadServerRoot(), backup.serverRoot(), configuration);
            Assert.assertEquals("{\"a\":1}", client.request(CompatSupport.request()).getStringResult());
            Assert.assertEquals(1, backup.hits());
        }
    }

    @Test
    public void apacheConnectionRefusedFailover() throws Exception {
        assertFailover(YopConstants.YOP_HTTP_CLIENT_IMPL_APACHE);
    }

    @Test
    public void okhttpConnectionRefusedFailover() throws Exception {
        assertFailover(YopConstants.YOP_HTTP_CLIENT_IMPL_OK);
    }
}
