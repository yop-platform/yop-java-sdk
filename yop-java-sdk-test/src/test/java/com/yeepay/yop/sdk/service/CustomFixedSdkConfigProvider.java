/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.service;

import com.yeepay.yop.sdk.YopConstants;
import com.yeepay.yop.sdk.base.config.provider.YopFixedSdkConfigProvider;
import com.yeepay.yop.sdk.config.YopSdkConfig;
import com.yeepay.yop.sdk.config.provider.file.YopHttpClientConfig;
import com.yeepay.yop.sdk.config.provider.file.YopReportConfig;

import java.util.Arrays;

/**
 * title: 自定义SDK配置<br>
 * description: 描述<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2023/5/10
 */
public class CustomFixedSdkConfigProvider extends YopFixedSdkConfigProvider {

    @Override
    protected YopSdkConfig loadSdkConfig() {
        YopSdkConfig yopSdkConfig = new YopSdkConfig();
        // 可以根据当前环境(测试/灰度/生产等等)，自定义其他请求根路径
        yopSdkConfig.setServerRoot(YopConstants.DEFAULT_SERVER_ROOT);
        // 普通接口请求地址，配置多个时遇到故障自动切换
        yopSdkConfig.setPreferredServerRoots(Arrays.asList("https://openapi-a.yeepay.com/yop-center",
                "https://openapi-h.yeepay.com/yop-center"));
        // 文件上传、下载类接口请求地址
        yopSdkConfig.setYosServerRoot(YopConstants.DEFAULT_YOS_SERVER_ROOT);
        yopSdkConfig.setSandboxServerRoot(YopConstants.DEFAULT_SANDBOX_SERVER_ROOT);

        // 通过代理访问时配置，不需要可不设置
        // YopProxyConfig proxyConfig = new YopProxyConfig();
        // proxyConfig.setHost("proxy.example.com");
        // proxyConfig.setPort(8080);
        // yopSdkConfig.setProxy(proxyConfig);

        // 连接超时、读超时、上报失败重试次数等，按 YopHttpClientConfig、YopReportConfig 的字段设置
        YopHttpClientConfig httpClientConfig = new YopHttpClientConfig();
        httpClientConfig.setConnectTimeout(3000);
        httpClientConfig.setReadTimeout(30000);
        yopSdkConfig.setYopHttpClientConfig(httpClientConfig);
        YopReportConfig reportConfig = new YopReportConfig();
        reportConfig.setReportMaxRetryCount(2);
        yopSdkConfig.setYopReportConfig(reportConfig);
        return yopSdkConfig;
    }

    @Override
    public void removeConfig(String key) {
        // 可以不实现
    }
}
