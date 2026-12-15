/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.utils;

import com.yeepay.yop.sdk.exception.YopClientException;
import com.yeepay.yop.sdk.model.FileParam;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * title: 流上传扩展名校验<br>
 * description: 不合法的扩展名在 addMultiPartFile 时拒绝，不读流，也不发上传请求<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/10
 */
public class FileExtCheckTest {

    private static InputStream unreadStream() {
        return new InputStream() {
            @Override
            public int read() {
                throw new AssertionError("stream should not be read");
            }

            @Override
            public int read(byte[] buffer, int offset, int length) {
                throw new AssertionError("stream should not be read");
            }
        };
    }

    private static void assertRejected(String fileExt) {
        YopRequest request = new YopRequest("/rest/v1.0/test/upload", "POST");
        try {
            request.addMultiPartFile("file", unreadStream(), fileExt);
            Assert.fail(fileExt);
        } catch (YopClientException ex) {
            Assert.assertEquals("invalid file extension: " + fileExt, ex.getMessage());
        }
        Assert.assertTrue(request.getMultipartFiles().isEmpty());
    }

    private static String storedExt(String fileExt) {
        YopRequest request = new YopRequest("/rest/v1.0/test/upload", "POST");
        request.addMultiPartFile("file", new ByteArrayInputStream(new byte[]{1}), fileExt);
        return ((FileParam) request.getMultipartFiles().get("file").iterator().next()).getFileExtName();
    }

    @Test
    public void rejectsExtensionThatIsNotASuffix() {
        assertRejected("a/b");
        assertRejected("/");
        assertRejected("a\\b");
        assertRejected(".");
        assertRejected("..");
        assertRejected("a b");
        assertRejected("a\"b");
        assertRejected("a\nb");
        assertRejected("a.b.c");
    }

    @Test
    public void normalizesAcceptedExtension() {
        Assert.assertEquals(".pdf", storedExt(".pdf"));
        Assert.assertEquals(".png", storedExt("png"));
        Assert.assertEquals(".png", storedExt(" png "));
        Assert.assertEquals(".tar.gz", storedExt("tar.gz"));
        Assert.assertEquals(".bin", storedExt(" "));
        Assert.assertEquals(".bin", storedExt(null));
    }
}
