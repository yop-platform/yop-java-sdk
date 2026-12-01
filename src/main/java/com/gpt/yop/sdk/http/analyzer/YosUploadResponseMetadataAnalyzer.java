package com.gpt.yop.sdk.http.analyzer;

import com.gpt.yop.sdk.http.Headers;
import com.gpt.yop.sdk.http.HttpResponseAnalyzer;
import com.gpt.yop.sdk.http.HttpResponseHandleContext;
import com.gpt.yop.sdk.model.BaseResponse;
import com.gpt.yop.sdk.model.yos.BaseYosUploadResponse;
import com.gpt.yop.sdk.model.yos.YosUploadResponseMetadata;

/**
 * title: <br>
 * description: <br>
 * Copyright: Copyright (c) 2018<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author menghao.chen
 * @version 1.0.0
 * @since 2018/12/26 20:57
 */
public class YosUploadResponseMetadataAnalyzer implements HttpResponseAnalyzer {

    private static final YosUploadResponseMetadataAnalyzer INSTANCE = new YosUploadResponseMetadataAnalyzer();

    public static YosUploadResponseMetadataAnalyzer getInstance() {
        return INSTANCE;
    }

    public YosUploadResponseMetadataAnalyzer() {
    }

    @Override
    public <T extends BaseResponse> boolean analysis(HttpResponseHandleContext context, T response) throws Exception {
        if (response instanceof BaseYosUploadResponse) {
            YosUploadResponseMetadata uploadResponseMetadata = ((BaseYosUploadResponse) response).getMetadata();
            uploadResponseMetadata.setCrc64ECMA(context.getResponse().getHeader(Headers.YOP_HASH_CRC64ECMA));
        }
        return false;
    }
}
