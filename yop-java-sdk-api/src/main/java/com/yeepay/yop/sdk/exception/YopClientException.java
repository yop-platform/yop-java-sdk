package com.yeepay.yop.sdk.exception;

import java.security.NoSuchProviderException;

import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_CONFIG_PARAM_FORMAT;
import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_CONFIG_RUNTIME_DEPENDENCY;
import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_INVOKE_REQUEST_PARAM_FORMAT;
import static com.yeepay.yop.sdk.constants.ExceptionConstants.SDK_INVOKE_UNEXPECTED;

/**
 * Base exception class for any errors that occur on the client side when attempting to access a YOP service API.
 * <p>
 * <p>
 * For example, there is no network connection available or the network request is timeout, or the server returns an
 * invalid response that the client is unable to parse, etc
 * <p>
 * <p>
 * Error responses from services will be handled as YopServiceExceptions.
 *
 * @see YopServiceException
 */
public class YopClientException extends RuntimeException implements YopTracedException {
    private static final long serialVersionUID = -9085416005820812953L;

    /**
     * Constructs a new YopClientException with the specified detail message.
     *
     * @param message the detail error message.
     */
    public YopClientException(String message) {
        super(message);
    }

    /**
     * Constructs a new YopClientException with the specified detail message and the underlying cause.
     *
     * @param message the detail error message.
     * @param cause   the underlying cause of this exception.
     */
    public YopClientException(String message, Throwable cause) {
        super(message, cause);
    }

    private static final String[] PARAM_PREFIXES = {"ReqParam Illegal", "ParamProblem", "request is required"};

    private static final String[] CONFIG_PREFIXES = {"ConfigProblem", "Config Error", "SetUpProblem",
            "RequestConfig Error", "EnvProblem", "can not find private key", "can not computeSecurityReq",
            "can not load platform cert", "No credentials specified", "unsupported certType", "UnSupported cert type"};

    private String errorCode;

    private String requestId;

    /**
     * 错误码，未显式指定时按异常文案前缀和异常链归类：参数、配置、运行时依赖、未分类
     *
     * @return 错误码，见 ExceptionConstants
     */
    @Override
    public String getErrorCode() {
        if (null != errorCode) {
            return errorCode;
        }
        return classify(super.getMessage(), getCause());
    }

    public void setErrorCode(String errorCode) {
        this.errorCode = errorCode;
    }

    @Override
    public String getRequestId() {
        return null == requestId ? "" : requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    static String classify(String message, Throwable cause) {
        for (Throwable item = cause; null != item; item = item.getCause()) {
            if (item instanceof LinkageError || item instanceof ClassNotFoundException
                    || item instanceof NoSuchProviderException) {
                return SDK_CONFIG_RUNTIME_DEPENDENCY;
            }
            if (item == item.getCause()) {
                break;
            }
        }
        if (null != message) {
            for (String prefix : PARAM_PREFIXES) {
                if (message.startsWith(prefix)) {
                    return SDK_INVOKE_REQUEST_PARAM_FORMAT;
                }
            }
            for (String prefix : CONFIG_PREFIXES) {
                if (message.startsWith(prefix)) {
                    return SDK_CONFIG_PARAM_FORMAT;
                }
            }
        }
        return SDK_INVOKE_UNEXPECTED;
    }

}
