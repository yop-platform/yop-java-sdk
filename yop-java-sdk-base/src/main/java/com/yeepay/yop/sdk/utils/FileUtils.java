package com.yeepay.yop.sdk.utils;

import com.yeepay.yop.sdk.constants.CharacterConstants;
import com.yeepay.yop.sdk.exception.YopClientException;
import com.yeepay.yop.sdk.internal.mime.MediaType;
import com.yeepay.yop.sdk.internal.mime.MimeType;
import com.yeepay.yop.sdk.internal.mime.MimeTypes;
import com.yeepay.yop.sdk.internal.mime.metadata.Metadata;
import com.yeepay.yop.sdk.model.yos.YosDownloadInputStream;
import com.yeepay.yop.sdk.model.yos.YosDownloadResponse;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.regex.Pattern;

import static com.yeepay.yop.sdk.YopConstants.FILE_PROTOCOL_PREFIX;

/**
 * title: <br>
 * description: 描述<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author dreambt
 * @version 1.0.0
 * @since 2018/6/28 下午1:22
 */
public final class FileUtils {

    private static final Logger LOGGER = LoggerFactory.getLogger(FileUtils.class);

    private static final String DEFAULT_FILE_EXT = ".bin";

    /**
     * 调用方指定的扩展名。可选一个前导点，主体是 1 到 10 位字母或数字，最多再带一段，如 .tar.gz。
     * 自动识别出的扩展名不走这条规则。
     */
    private static final Pattern FILE_EXT_PATTERN = Pattern.compile(
            "\\.[A-Za-z0-9]{1,10}(\\.[A-Za-z0-9]{1,10})?");

    public static String getFileName(InputStream file) {
        String fileName;
//        if (file instanceof FileInputStream) {
//             TODO
//            fileName = "";
//        } else {
        String fileExt = getFileExt(file);
        fileName = randomFileName(8, fileExt);
//        }
        return fileName;
    }

    public static String randomFileName(int len, String fileExt) {
        return System.currentTimeMillis() + "-yop-" + RandomStringUtils.randomAlphanumeric(len) + fileExt;
    }

    /**
     * 规范调用方指定的扩展名，并在读流和发上传请求之前拒绝不合法的值。
     * 空白或 null 视为未指定，返回 .bin。png 与 .pdf 都可以，统一补上前导点。
     * 字母数字之外的字符（路径分隔符、引号、空格、换行）以及单独的点都不能作为扩展名。
     *
     * @param fileExt 调用方传入的扩展名
     * @return 带前导点的扩展名
     */
    public static String normalizeFileExt(String fileExt) {
        if (StringUtils.isBlank(fileExt)) {
            return DEFAULT_FILE_EXT;
        }
        String ext = fileExt.trim();
        if (!ext.startsWith(".")) {
            ext = "." + ext;
        }
        if (!FILE_EXT_PATTERN.matcher(ext).matches()) {
            throw new YopClientException("invalid file extension: " + fileExt);
        }
        return ext;
    }

    public static String getFileExt(File file) {
        String fileExt = DEFAULT_FILE_EXT;
        InputStream stream = null;
        try {
            stream = new FileInputStream(file);
            fileExt = getFileExt(stream);
        } catch (Exception e) {
            LOGGER.error("error when getFileExt, ex:", e);
        } finally {
            StreamUtils.closeQuietly(stream);
        }

        return fileExt;
    }

    /**
     * 按文件头魔数识别扩展名，规则库为内置的 Tika mime 库(com/yeepay/yop/sdk/internal/mime/tika-mimetypes.xml)，
     * 识别结果与原先依赖 tika-core 时一致；识别不到时为 .bin。
     * 只读取流的前部用于识别，调用方负责 reset
     *
     * @param stream 文件流
     * @return 扩展名，如 .png
     */
    public static String getFileExt(InputStream stream) {
        String fileExt = DEFAULT_FILE_EXT;
        try {
            final InputStream markable = stream.markSupported() ? stream : new BufferedInputStream(stream);
            final MimeTypes mimeTypes = MimeTypes.getDefaultMimeTypes();
            final MediaType mediaType = mimeTypes.detect(markable, new Metadata());
            final MimeType mimeType = null != mediaType ? mimeTypes.getRegisteredMimeType(mediaType.toString()) : null;
            if (null != mimeType) {
                fileExt = mimeType.getExtension();
            }
        } catch (Exception e) {
            LOGGER.error("error when getFileExt, ex:", e);
        }
        return fileExt;
    }

    public static InputStream getResourceAsStream(String resource) {
        // 支持绝对路径
        if (StringUtils.startsWith(resource, FILE_PROTOCOL_PREFIX)) {
            resource = StringUtils.substring(resource, FILE_PROTOCOL_PREFIX.length());
        }
        File file = new File(resource);
        if (file.exists()) {
            try {
                return new FileInputStream(file);
            } catch (FileNotFoundException e) {
                // ignore
            }
        }

        // 尝试从classpath加载
        while (StringUtils.startsWith(resource, "/")) {
            resource = StringUtils.substring(resource, 1);
        }
        return getContextClassLoader().getResourceAsStream(resource);
    }

    public static ClassLoader getContextClassLoader() {
        return Thread.currentThread().getContextClassLoader();
    }

    /**
     * 保存文件到本地
     *
     * @param yosDownloadResponse 接口返回
     * @return File
     */
    public static File saveFile(YosDownloadResponse yosDownloadResponse) {
        YosDownloadInputStream yosDownloadInputStream = yosDownloadResponse.getResult();
        try {
            String filePrefix = "yos-", fileSuffix = ".tmp";
            try {
                String fileName = getFileNameFromHeader(yosDownloadResponse.getMetadata().getContentDisposition());
                if (StringUtils.isNotBlank(fileName)) {
                    final String[] split = fileName.split("\\.");
                    if (split.length == 2) {
                        if (StringUtils.length(split[0])  > 3) {
                            filePrefix = split[0];
                        }
                        if (StringUtils.isNotBlank(split[1])) {
                            fileSuffix = CharacterConstants.DOT + split[1];
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("parse Content-Disposition fail, value:" + yosDownloadResponse.getMetadata().getContentDisposition(), e);
            }
            File tmpFile = File.createTempFile(filePrefix, fileSuffix);
            long size = IOUtils.copy(yosDownloadInputStream, Files.newOutputStream(tmpFile.toPath()));
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("file downloaded to path:{}, size:{}.", tmpFile.getAbsolutePath(), size);
            }
            return tmpFile;
        } catch (Throwable ex) {
            LOGGER.error("fail to save file, response:" + yosDownloadResponse, ex);
            throw new YopClientException("fail to save file, response:" + yosDownloadResponse);
        } finally {
            StreamUtils.closeQuietly(yosDownloadInputStream);
        }
    }

    private static String getFileNameFromHeader(String contentDisposition) {
        final String[] parts = contentDisposition.split( "filename=");
        if (parts.length == 2) {
            return StringUtils.trim(parts[1]);
        }
        return null;
    }

}
