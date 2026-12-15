/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.service.common.YopClient;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import org.junit.Assert;
import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * title: A2、A3、A4、D1-1 上传文件名<br>
 * description: File 用原文件名；未传扩展名的流按文件头识别；已传扩展名的流不再识别<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class UploadFileNameTest {

    private static final Pattern FILE_NAME = Pattern.compile("filename=\"([^\"]*)\"");

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private String upload(YopRequest request) throws Exception {
        try (LocalGateway gateway = new LocalGateway()) {
            gateway.respond(200, "{\"state\":\"SUCCESS\",\"result\":{}}");
            YopClient client = CompatSupport.client(gateway.serverRoot());
            client.request(request);
            Matcher matcher = FILE_NAME.matcher(gateway.lastBody());
            Assert.assertTrue(gateway.lastBody(), matcher.find());
            return matcher.group(1);
        }
    }

    @Test
    public void fileKeepsOriginalName() throws Exception {
        File file = File.createTempFile("merchant-original-", ".pdf");
        file.deleteOnExit();
        Files.write(file.toPath(), "%PDF-1.4\n%%EOF".getBytes());
        YopRequest request = CompatSupport.request();
        request.addMutiPartFile("file", file);
        Assert.assertEquals(file.getName(), upload(request));
    }

    @Test
    public void streamDetectsPng() throws Exception {
        YopRequest request = CompatSupport.request();
        request.addMultiPartFile("file", new ByteArrayInputStream(png()));
        Assert.assertTrue(upload(request).endsWith(".png"));
    }

    @Test
    public void streamUnknownIsBin() throws Exception {
        YopRequest request = CompatSupport.request();
        request.addMultiPartFile("file", new ByteArrayInputStream(new byte[]{1, 2, 3, 4, (byte) 0xff, 0, 7, 9}));
        Assert.assertTrue(upload(request).endsWith(".bin"));
    }

    @Test
    public void streamWithExtName() throws Exception {
        YopRequest request = CompatSupport.request();
        // 内容是 png，但调用方指定了 .pdf，以调用方为准
        request.addMultiPartFile("file", new ByteArrayInputStream(png()), ".pdf");
        Assert.assertTrue(upload(request).endsWith(".pdf"));
    }
}
