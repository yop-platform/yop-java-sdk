/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.google.common.collect.ImmutableMap;
import com.yeepay.yop.sdk.config.provider.db.YopDbCredentialsProvider;
import com.yeepay.yop.sdk.gm.utils.Sm2Utils;
import com.yeepay.yop.sdk.security.CertTypeEnum;
import com.yeepay.yop.sdk.service.common.YopClient;
import com.yeepay.yop.sdk.service.common.YopClientBuilder;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import com.yeepay.yop.sdk.utils.Encodes;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.security.KeyPairGenerator;
import java.util.Collections;
import java.util.Map;

/**
 * title: P1 数据库自定义密钥示例可用<br>
 * description: 用示例 provider 加载 RSA、SM2 私钥，请求本地网关，校验 Authorization 用的算法；顺带覆盖流上传<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class DbCredentialsExampleTest {

    private static final String SUCCESS = "{\"state\":\"SUCCESS\",\"result\":{\"a\":1}}";

    private YopClient client(LocalGateway gateway, YopDbCredentialsProvider provider) {
        URI root = URI.create(gateway.serverRoot());
        return YopClientBuilder.builder()
                .withYopSdkConfigProvider(new CompatSupport.LocalSdkConfigProvider(gateway.serverRoot()))
                .withCredentialsProvider(provider)
                .withEndpoint(gateway.serverRoot()).withYosEndpoint(gateway.serverRoot())
                .withPreferredEndPoint(Collections.singletonList(root))
                .withPreferredYosEndPoint(Collections.singletonList(root))
                .build();
    }

    private YopRequest request(String appKey) {
        YopRequest request = new YopRequest(CompatSupport.API_URI, "POST");
        request.addParameter("k", "v");
        request.getRequestConfig().setAppKey(appKey).setSkipVerifySign(true).setNeedEncrypt(false);
        return request;
    }

    @Test
    public void rsaAndSm2FromDb() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String rsaKey = Encodes.encodeBase64(generator.generateKeyPair().getPrivate().getEncoded());
        String sm2Key = Sm2Utils.key2String(Sm2Utils.generateKeyPair().getPrivate());
        Map<String, Map<CertTypeEnum, String>> db = ImmutableMap.of(
                "app_rsa", ImmutableMap.of(CertTypeEnum.RSA2048, rsaKey),
                "app_sm2", ImmutableMap.of(CertTypeEnum.SM2, sm2Key));
        YopDbCredentialsProvider provider = new YopDbCredentialsProvider(db, "app_rsa");
        Assert.assertEquals(Collections.singletonList(CertTypeEnum.SM2), provider.getSupportCertTypes("app_sm2"));

        try (LocalGateway gateway = new LocalGateway()) {
            gateway.respond(200, SUCCESS);
            YopClient client = client(gateway, provider);
            Assert.assertEquals("{\"a\":1}", client.request(request("app_rsa")).getStringResult());
            Assert.assertEquals("{\"a\":1}", client.request(request("app_sm2")).getStringResult());
            Assert.assertEquals("未指定 appKey 时用默认 appKey", "{\"a\":1}", client.request(request(null)).getStringResult());

            YopRequest upload = request("app_rsa");
            upload.addMultiPartFile("file", new ByteArrayInputStream("%PDF-1.4\n%%EOF".getBytes()), ".pdf");
            Assert.assertEquals("{\"a\":1}", client.request(upload).getStringResult());
            Assert.assertEquals(4, gateway.hits());
        }
    }
}
