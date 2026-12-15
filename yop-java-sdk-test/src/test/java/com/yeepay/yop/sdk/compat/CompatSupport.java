/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.auth.credentials.PKICredentialsItem;
import com.yeepay.yop.sdk.auth.credentials.YopPKICredentials;
import com.yeepay.yop.sdk.base.config.provider.YopFixedSdkConfigProvider;
import com.yeepay.yop.sdk.client.ClientConfiguration;
import com.yeepay.yop.sdk.config.YopSdkConfig;
import com.yeepay.yop.sdk.config.provider.file.YopCertStore;
import com.yeepay.yop.sdk.config.provider.file.YopReportConfig;
import com.yeepay.yop.sdk.security.CertTypeEnum;
import com.yeepay.yop.sdk.service.common.YopClient;
import com.yeepay.yop.sdk.service.common.YopClientBuilder;
import com.yeepay.yop.sdk.service.common.request.YopRequest;

import java.net.URI;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * title: 兼容回归公共方法<br>
 * description: 用本地网关和临时 RSA 密钥构造客户端与请求<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public final class CompatSupport {

    public static final String APP_KEY = "app_compat_local";

    public static final String API_URI = "/rest/v1.0/test/compat";

    private static final KeyPair KEY_PAIR;

    static {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KEY_PAIR = generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private CompatSupport() {
    }

    /**
     * 只指向本地网关，关闭上报和证书拉取，避免测试访问外网
     */
    public static class LocalSdkConfigProvider extends YopFixedSdkConfigProvider {

        private final String serverRoot;

        public LocalSdkConfigProvider(String serverRoot) {
            this.serverRoot = serverRoot;
        }

        @Override
        protected YopSdkConfig loadSdkConfig() {
            YopSdkConfig config = new YopSdkConfig();
            config.setServerRoot(serverRoot);
            config.setYosServerRoot(serverRoot);
            config.setPreferredServerRoots(Collections.singletonList(serverRoot));
            config.setPreferredYosServerRoots(Collections.singletonList(serverRoot));
            config.setSandboxServerRoot(serverRoot);
            YopReportConfig reportConfig = new YopReportConfig();
            reportConfig.setEnable(false);
            config.setYopReportConfig(reportConfig);
            YopCertStore certStore = new YopCertStore();
            certStore.setEnable(false);
            config.setYopCertStore(certStore);
            return config;
        }

        @Override
        public void removeConfig(String key) {
        }
    }

    public static YopClient client(String serverRoot) {
        return client(serverRoot, new ClientConfiguration());
    }

    public static YopClient client(String serverRoot, ClientConfiguration configuration) {
        return YopClientBuilder.builder()
                .withYopSdkConfigProvider(new LocalSdkConfigProvider(serverRoot))
                .withEndpoint(serverRoot)
                .withPreferredEndPoint(Collections.singletonList(URI.create(serverRoot)))
                .withYosEndpoint(serverRoot)
                .withPreferredYosEndPoint(Collections.singletonList(URI.create(serverRoot)))
                .withSandboxEndPoint(serverRoot)
                .withClientConfiguration(configuration)
                .build();
    }

    /**
     * 主备两个域名：主域名权重 1、备域名权重 0，主域名熔断后才切到备域名
     */
    public static YopClient client(String primary, String backup) {
        return client(primary, backup, new ClientConfiguration());
    }

    public static YopClient client(String primary, String backup, ClientConfiguration configuration) {
        URI primaryUri = URI.create(primary), backupUri = URI.create(backup);
        Map<URI, Integer> weights = new HashMap<>();
        weights.put(primaryUri, 1);
        weights.put(backupUri, 0);
        return YopClientBuilder.builder()
                .withYopSdkConfigProvider(new LocalSdkConfigProvider(primary))
                .withEndpoint(primary)
                .withPreferredEndPoint(Arrays.asList(primaryUri, backupUri))
                .withEndPointWeightMap(weights)
                .withYosEndpoint(primary)
                .withPreferredYosEndPoint(Collections.singletonList(primaryUri))
                .withSandboxEndPoint(primary)
                .withClientConfiguration(configuration)
                .build();
    }

    public static YopRequest request() {
        YopRequest request = new YopRequest(API_URI, "POST");
        request.addParameter("k", "v");
        request.getRequestConfig()
                .setAppKey(APP_KEY)
                .setCredentials(new YopPKICredentials(APP_KEY,
                        new PKICredentialsItem(KEY_PAIR.getPrivate(), CertTypeEnum.RSA2048)))
                .setSkipVerifySign(true)
                .setNeedEncrypt(false);
        return request;
    }
}
