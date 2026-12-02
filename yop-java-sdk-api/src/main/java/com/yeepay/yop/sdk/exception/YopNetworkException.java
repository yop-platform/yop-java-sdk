/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.exception;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;

import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_INVOKE_IO_PREFIX;

/**
 * title: 网络异常<br>
 * description: 请求未拿到网关应答。getMessage() 与升级前的 YopHttpException 相同，类型与是否可重试从新方法读取。
 * 是否切换域名仍由 retry_exceptions 决定，isRetryable() 只用于说明：连接阶段失败(请求未发出)才可安全重试<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class YopNetworkException extends YopHttpException {

    private static final long serialVersionUID = -1L;

    private final NetworkErrorType errorType;

    public YopNetworkException(String message, Throwable cause) {
        super(message, cause);
        this.errorType = NetworkErrorType.parse(cause);
    }

    @Override
    public String getErrorCode() {
        return SDK_INVOKE_IO_PREFIX + "." + errorType.getCode();
    }

    public NetworkErrorType getErrorType() {
        return errorType;
    }

    /**
     * @return 请求是否确定没有发到网关。读超时、连接重置时网关可能已处理，交易类接口不要直接重试
     */
    public boolean isRetryable() {
        return errorType.isRetryable();
    }

    public enum NetworkErrorType {

        UNKNOWN_HOST("unknown-host", true),
        CONNECTION_TIMEOUT("connection-timeout", true),
        CONNECTION_REFUSED("connection-refused", true),
        NO_ROUTE_TO_HOST("no-route-to-host", true),
        NETWORK_UNREACHABLE("network-unreachable", true),
        READ_TIMEOUT("read-timeout", false),
        CONNECTION_RESET("connection-reset", false),
        UNKNOWN("unknown", false);

        private final String code;

        private final boolean retryable;

        NetworkErrorType(String code, boolean retryable) {
            this.code = code;
            this.retryable = retryable;
        }

        public String getCode() {
            return code;
        }

        public boolean isRetryable() {
            return retryable;
        }

        /**
         * 沿异常链按类型和文案识别。apache 的 ConnectTimeoutException、HttpHostConnectException 是 java.net 异常的子类，
         * 连接池等待超时(Timeout waiting for connection)不是连接网关失败，归为 UNKNOWN
         *
         * @param ex 异常
         * @return 类型
         */
        public static NetworkErrorType parse(Throwable ex) {
            for (Throwable item = ex; null != item; item = item.getCause()) {
                final NetworkErrorType type = parseOne(item);
                if (UNKNOWN != type) {
                    return type;
                }
                if (item == item.getCause()) {
                    break;
                }
            }
            return UNKNOWN;
        }

        private static NetworkErrorType parseOne(Throwable item) {
            final String message = null == item.getMessage() ? "" : item.getMessage().toLowerCase(Locale.ROOT);
            if (item instanceof UnknownHostException) {
                return UNKNOWN_HOST;
            }
            if (item instanceof NoRouteToHostException || message.contains("no route to host")) {
                return NO_ROUTE_TO_HOST;
            }
            if (message.contains("network is unreachable")) {
                return NETWORK_UNREACHABLE;
            }
            if (message.contains("connection refused")) {
                return CONNECTION_REFUSED;
            }
            if (message.contains("read timed out")) {
                return READ_TIMEOUT;
            }
            if (message.contains("connect timed out") || message.contains("connection timed out")
                    || message.contains("连接超时")) {
                return CONNECTION_TIMEOUT;
            }
            if (message.contains("connection reset")) {
                return CONNECTION_RESET;
            }
            if (item instanceof ConnectException) {
                return CONNECTION_REFUSED;
            }
            // okhttp 读超时为 SocketTimeoutException("timeout")，连接超时为 "connect timed out"/"Connect timed out"
            if (item instanceof SocketTimeoutException) {
                return READ_TIMEOUT;
            }
            if (item instanceof SocketException) {
                return UNKNOWN;
            }
            return UNKNOWN;
        }
    }
}
