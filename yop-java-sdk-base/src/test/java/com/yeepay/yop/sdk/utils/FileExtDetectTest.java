/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.utils;

import org.junit.Assert;
import org.junit.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * title: D1 去掉 tika-core 后流的扩展名识别<br>
 * description: 期望值来自替换前用 tika-core 1.22 实测的结果，逐项一致。
 * docx、xlsx、doc 在 tika-core 下本来就识别为没有扩展名的 x-tika-ooxml/x-tika-msoffice，保持原样<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class FileExtDetectTest {

    private static byte[] image(String format) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    private static byte[] zip(String... entries) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write("<x/>".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] gzip() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write("hello".getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }

    private static String ext(byte[] content) {
        return FileUtils.getFileExt(new ByteArrayInputStream(content));
    }

    @Test
    public void sameAsTika122() throws Exception {
        Assert.assertEquals(".png", ext(image("png")));
        Assert.assertEquals(".jpg", ext(image("jpg")));
        Assert.assertEquals(".gif", ext(image("gif")));
        Assert.assertEquals(".bmp", ext(image("bmp")));
        Assert.assertEquals(".pdf", ext("%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.UTF_8)));
        Assert.assertEquals(".zip", ext(zip("a.txt")));
        Assert.assertEquals(".zip", ext(zip("OFD.xml", "Doc_0/Document.xml")));
        Assert.assertEquals("", ext(zip("[Content_Types].xml", "word/document.xml")));
        Assert.assertEquals("", ext(new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1, 0, 0}));
        Assert.assertEquals(".gz", ext(gzip()));
        Assert.assertEquals(".txt", ext("hello world 1234".getBytes(StandardCharsets.UTF_8)));
        Assert.assertEquals(".txt", ext("中文文本内容，测试".getBytes(StandardCharsets.UTF_8)));
        Assert.assertEquals(".txt", ext("{\"a\":1}".getBytes(StandardCharsets.UTF_8)));
        Assert.assertEquals(".xml", ext("<?xml version=\"1.0\"?><root/>".getBytes(StandardCharsets.UTF_8)));
        Assert.assertEquals(".html", ext("<!DOCTYPE html><html><body>x</body></html>".getBytes(StandardCharsets.UTF_8)));
        Assert.assertEquals(".rar", ext(new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00, 0, 0, 0}));
        Assert.assertEquals(".7z", ext(new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C, 0, 4}));
        Assert.assertEquals(".tiff", ext(new byte[]{0x49, 0x49, 0x2A, 0x00, 8, 0, 0, 0}));
        Assert.assertEquals(".mp4", ext(new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0, 0, 0, 0}));
    }

    @Test
    public void unknownIsBin() {
        Assert.assertEquals(".bin", ext(new byte[]{1, 2, 3, 4, (byte) 0xff, 0, 7, 9}));
        Assert.assertEquals(".bin", ext(new byte[0]));
    }

    /**
     * 不支持 mark 的流也能识别，且只消费流的前部
     */
    @Test
    public void nonMarkableStream() throws Exception {
        final byte[] png = image("png");
        InputStream in = new InputStream() {
            private int pos;

            @Override
            public int read() {
                return pos < png.length ? png[pos++] & 0xff : -1;
            }
        };
        Assert.assertEquals(".png", FileUtils.getFileExt(in));
    }
}
