/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.constants;

/**
 * title: SDK 侧错误码<br>
 * description: 通过各异常的 getErrorCode() 读取，不拼进 getMessage()<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public interface ExceptionConstants {

    /**
     * 缺 BouncyCastle 等运行时依赖，加密器、签名器初始化失败。
     * 解决：按接入文档检查 pom 依赖与类加载环境
     */
    String SDK_CONFIG_RUNTIME_DEPENDENCY = "sdk.config.runtime.dependency";

    /**
     * 配置文件、密钥、证书格式或内容不对。
     * 解决：检查 yop_sdk_config_*.json 与密钥配置
     */
    String SDK_CONFIG_PARAM_FORMAT = "sdk.config.param.format";

    /**
     * 请求参数类型或必填项不对，字段名见 YopParamException#getParamName()。
     * 解决：对照接口文档检查请求参数
     */
    String SDK_INVOKE_REQUEST_PARAM_FORMAT = "sdk.invoke.check.request-param.format";

    /**
     * 网络异常前缀，完整码为 sdk.invoke.io.{类型}，类型见 YopNetworkException.NetworkErrorType。
     * 交易类接口请通过查单或等待回调确认最终状态，避免重复交易
     */
    String SDK_INVOKE_IO_PREFIX = "sdk.invoke.io";

    /**
     * 网关返回非预期应答(502、404、非 json 等)
     */
    String SDK_INVOKE_IO_UNEXPECTED_RESPONSE = SDK_INVOKE_IO_PREFIX + ".unexpected-response";

    /**
     * 域名熔断。SDK 会自动切换域名，所有域名都不可用时才会出现
     */
    String SDK_INVOKE_HOST_BLOCKED = "sdk.invoke.host.blocked";

    /**
     * 未分类异常，原因见 getCause()
     */
    String SDK_INVOKE_UNEXPECTED = "sdk.invoke.unexpected";
}
