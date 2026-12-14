/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.config.provider.db;

import com.yeepay.yop.sdk.auth.credentials.YopCredentials;
import com.yeepay.yop.sdk.base.auth.credentials.provider.YopBaseCredentialsProvider;
import com.yeepay.yop.sdk.base.config.YopAppConfig;
import com.yeepay.yop.sdk.config.enums.CertStoreType;
import com.yeepay.yop.sdk.config.provider.file.YopCertConfig;
import com.yeepay.yop.sdk.security.CertTypeEnum;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * title: 示例：从数据库加载商户密钥<br>
 * description: 继承 YopBaseCredentialsProvider，按 appKey 查库构造调用身份。使用方式二选一：
 * <pre>
 * // 1. 全局注册，系统启动时调用一次（如 spring 的 @PostConstruct 里）
 * YopCredentialsProviderRegistry.registerProvider(new YopDbCredentialsProvider(...));
 * // 2. 只给某个客户端使用
 * YopClientBuilder.builder().withCredentialsProvider(new YopDbCredentialsProvider(...)).build();
 * </pre>
 * 表结构示意：id | app_key | cert_type(RSA2048/SM2) | cert_value(PKCS8 Base64 私钥)。私钥建议加密存储，查出后再解密<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class YopDbCredentialsProvider extends YopBaseCredentialsProvider {

    /**
     * 模拟数据库：appKey -> (certType -> 私钥)，实际使用时替换为 DAO 查询
     */
    private final Map<String, Map<CertTypeEnum, String>> mockDbStore;

    private final String defaultAppKey;

    public YopDbCredentialsProvider(Map<String, Map<CertTypeEnum, String>> mockDbStore, String defaultAppKey) {
        this.mockDbStore = new HashMap<>(mockDbStore);
        this.defaultAppKey = defaultAppKey;
    }

    /**
     * 请求未指定 appKey 时使用的默认 appKey
     */
    @Override
    public String getDefaultAppKey() {
        return defaultAppKey;
    }

    @Override
    public YopCredentials<?> getCredentials(String appKey, String credentialType) {
        appKey = useDefaultIfBlank(appKey);
        YopAppConfig yopAppConfig = new YopAppConfig();
        yopAppConfig.setAppKey(appKey);
        List<YopCertConfig> isvPrivateKeys = new LinkedList<>();
        for (Map.Entry<CertTypeEnum, String> cert : findCerts(appKey).entrySet()) {
            YopCertConfig yopCertConfig = new YopCertConfig();
            yopCertConfig.setStoreType(CertStoreType.STRING);
            yopCertConfig.setCertType(cert.getKey());
            yopCertConfig.setValue(cert.getValue());
            isvPrivateKeys.add(yopCertConfig);
        }
        yopAppConfig.setIsvPrivateKey(isvPrivateKeys);
        return buildCredentials(yopAppConfig, credentialType);
    }

    /**
     * 返回该 appKey 配了哪些密钥类型，SDK 据此选择签名算法
     */
    @Override
    public List<CertTypeEnum> getSupportCertTypes(String appKey) {
        return new ArrayList<>(findCerts(useDefaultIfBlank(appKey)).keySet());
    }

    private Map<CertTypeEnum, String> findCerts(String appKey) {
        Map<CertTypeEnum, String> certs = mockDbStore.get(appKey);
        return null == certs ? Collections.emptyMap() : certs;
    }
}
