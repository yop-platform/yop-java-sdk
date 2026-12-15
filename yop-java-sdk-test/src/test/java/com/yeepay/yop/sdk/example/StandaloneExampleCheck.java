/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yeepay.yop.sdk.YopConstants;
import com.yeepay.yop.sdk.auth.SignOptions;
import com.yeepay.yop.sdk.auth.credentials.PKICredentialsItem;
import com.yeepay.yop.sdk.auth.credentials.YopPKICredentials;
import com.yeepay.yop.sdk.auth.credentials.YopSymmetricCredentials;
import com.yeepay.yop.sdk.auth.req.AuthorizationReqSupport;
import com.yeepay.yop.sdk.base.auth.signer.YopPKISigner;
import com.yeepay.yop.sdk.base.security.encrypt.YopEncryptorFactory;
import com.yeepay.yop.sdk.gm.utils.Sm2Utils;
import com.yeepay.yop.sdk.http.Headers;
import com.yeepay.yop.sdk.inter.utils.RSA;
import com.yeepay.yop.sdk.internal.Request;
import com.yeepay.yop.sdk.internal.RequestEncryptor;
import com.yeepay.yop.sdk.security.CertTypeEnum;
import com.yeepay.yop.sdk.security.DigestAlgEnum;
import com.yeepay.yop.sdk.security.encrypt.EncryptOptions;
import com.yeepay.yop.sdk.security.encrypt.YopEncryptor;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import com.yeepay.yop.sdk.service.common.request.YopRequestMarshaller;
import com.yeepay.yop.sdk.utils.Encodes;
import com.yeepay.yop.sdk.utils.HttpUtils;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpVersion;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.entity.ByteArrayEntity;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicHttpResponse;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPrivateKey;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPublicKey;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * title: 单类示例与 SDK 协议对照校验<br>
 * description: 用 SDK 的签名器、加密器对同一笔请求/响应/回调计算结果，与四个单类示例比较。
 * 密钥均在本地临时生成，不含真实商户密钥。直接运行 main，全部通过时退出码为 0。<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/3
 */
public class StandaloneExampleCheck {

    private static final String APP_KEY = "app_p2check";
    private static final String RSA_AES_ALG = "AES/ECB/PKCS5Padding";
    private static final String SM4_ALG = "SM4/CBC/PKCS5Padding";
    private static final String SM2_SERIAL_NO = "4059376239";
    private static final String SM4_AAD = "eW9w";
    private static final String SPECIAL_VALUE = "中文 a+b&c=d/~*";

    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        rsaRequestChecks();
        sm2RequestChecks();
        multipartEncodeOnceCheck();
        rsaResponseChecks();
        sm2ResponseChecks();
        rsaCallbackCheck();
        sm2CallbackCheck();
        System.out.println(failures == 0 ? "ALL PASSED" : ("FAILURES: " + failures));
        if (failures > 0) {
            System.exit(1);
        }
    }

    // ------------------------------------------------------------------ 请求：RSA

    private static void rsaRequestChecks() throws Exception {
        KeyPair isv = rsaKeyPair(), platform = rsaKeyPair();
        String isvPri = b64(isv.getPrivate().getEncoded()), platformPub = b64(platform.getPublic().getEncoded());
        String aesKey = b64(randomBytes(16));

        for (Case c : cases()) {
            for (boolean encrypt : new boolean[]{false, true}) {
                String name = "RSA请求 " + c.name + (encrypt ? " 加密" : " 明文");
                String requestId = UUID.randomUUID().toString();
                YopRsaEncryptExample.SignedRequest ex = null;
                Request<YopRequest> sdk = null;
                for (int retry = 0; retry < 3; retry++) {
                    Date now = new Date();
                    ex = YopRsaEncryptExample.signRequest(
                            YopRsaEncryptExample.YopRequestMethod.valueOf(c.method), c.uri,
                            YopRsaEncryptExample.YopRequestContentType.valueOf(c.contentType),
                            c.query(), c.body(), encrypt ? c.encryptParams : null, encrypt ? aesKey : null,
                            APP_KEY, platformPub, isvPri, requestId, now);
                    EncryptOptions options = null;
                    if (encrypt) {
                        options = new EncryptOptions(new YopSymmetricCredentials(APP_KEY, aesKey),
                                YopConstants.RSA, RSA_AES_ALG, null, null);
                        options.setEncryptedCredentials(encryptItems(ex.headers.get("x-yop-encrypt"))[3]);
                        options.enhance(YopConstants.YOP_ENCRYPT_OPTIONS_YOP_PLATFORM_CERT_SERIAL_NO, "");
                    }
                    sdk = sdkSign(c, encrypt, requestId, options,
                            new YopPKICredentials(APP_KEY, new PKICredentialsItem(isv.getPrivate(), CertTypeEnum.RSA2048)),
                            "YOP-RSA2048-SHA256");
                    if (authTime(sdk).equals(utc(now))) {
                        break;
                    }
                }
                // RSA PKCS#1 签名是确定性的，整串比较
                check(name + " Authorization", sdk.getHeaders().get(Headers.AUTHORIZATION), ex.headers.get("Authorization"));
                check(name + " x-yop-content-sha256", sdk.getHeaders().get(Headers.YOP_CONTENT_SHA256),
                        ex.headers.get("x-yop-content-sha256"));
                check(name + " x-yop-encrypt", sdk.getHeaders().get(Headers.YOP_ENCRYPT), ex.headers.get("x-yop-encrypt"));
                checkPayload(name, c, sdk, ex.queryParams, ex.bodyParams);
                if (encrypt) {
                    // 加密密钥可被平台私钥解开，且等于会话密钥
                    String encryptedKey = encryptItems(ex.headers.get("x-yop-encrypt"))[3];
                    check(name + " 会话密钥可被平台私钥解密", b64(RSA.decrypt(Encodes.decodeBase64(encryptedKey), platform.getPrivate())), aesKey);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 请求：SM2

    private static void sm2RequestChecks() throws Exception {
        KeyPair isv = Sm2Utils.generateKeyPair(), platform = Sm2Utils.generateKeyPair();
        String isvPri = b64(isv.getPrivate().getEncoded()), platformPub = b64(platform.getPublic().getEncoded());
        String sm4Key = b64(randomBytes(16)), iv = b64(randomBytes(16));

        for (Case c : cases()) {
            for (boolean encrypt : new boolean[]{false, true}) {
                String name = "SM2请求 " + c.name + (encrypt ? " 加密" : " 明文");
                String requestId = UUID.randomUUID().toString();
                YopSM2EncryptExample.SignedRequest ex = null;
                Request<YopRequest> sdk = null;
                for (int retry = 0; retry < 3; retry++) {
                    Date now = new Date();
                    ex = YopSM2EncryptExample.signRequest(
                            YopSM2EncryptExample.YopRequestMethod.valueOf(c.method), c.uri,
                            YopSM2EncryptExample.YopRequestContentType.valueOf(c.contentType),
                            c.query(), c.body(), encrypt ? c.encryptParams : null,
                            encrypt ? sm4Key : null, encrypt ? iv : null,
                            APP_KEY, SM2_SERIAL_NO, platformPub, isvPri, requestId, now);
                    EncryptOptions options = null;
                    if (encrypt) {
                        String[] items = encryptItems(ex.headers.get("x-yop-encrypt"));
                        options = new EncryptOptions(new YopSymmetricCredentials(APP_KEY, sm4Key),
                                YopConstants.SM2, SM4_ALG, items[4].split(";")[0], SM4_AAD);
                        options.setEncryptedCredentials(items[3]);
                        options.enhance(YopConstants.YOP_ENCRYPT_OPTIONS_YOP_PLATFORM_CERT_SERIAL_NO, SM2_SERIAL_NO);
                    }
                    sdk = sdkSign(c, encrypt, requestId, options,
                            new YopPKICredentials(APP_KEY, new PKICredentialsItem(isv.getPrivate(), CertTypeEnum.SM2)),
                            "YOP-SM2-SM3");
                    if (authTime(sdk).equals(utc(now))) {
                        break;
                    }
                }
                String sdkAuth = sdk.getHeaders().get(Headers.AUTHORIZATION), exAuth = ex.headers.get("Authorization");
                // SM2 签名带随机数：签名前的部分逐字比较，签名用商户公钥互相验签
                check(name + " Authorization(除签名)", sdkAuth.substring(0, sdkAuth.lastIndexOf('/')),
                        exAuth.substring(0, exAuth.lastIndexOf('/')));
                String sdkSign = sdkAuth.substring(sdkAuth.lastIndexOf('/') + 1);
                String exSign = exAuth.substring(exAuth.lastIndexOf('/') + 1);
                check(name + " 签名后缀", exSign.substring(exSign.indexOf('$')), "$SM3");
                BCECPublicKey isvPub = (BCECPublicKey) isv.getPublic();
                check(name + " SDK签名可用示例规范串验签", Sm2Utils.verifySign(ex.canonicalRequest,
                        sdkSign.substring(0, sdkSign.indexOf('$')), isvPub), true);
                check(name + " 示例签名可用SDK验签", Sm2Utils.verifySign(ex.canonicalRequest,
                        exSign.substring(0, exSign.indexOf('$')), isvPub), true);
                check(name + " x-yop-content-sm3", sdk.getHeaders().get(Headers.YOP_CONTENT_SM3),
                        ex.headers.get("x-yop-content-sm3"));
                check(name + " x-yop-encrypt", sdk.getHeaders().get(Headers.YOP_ENCRYPT), ex.headers.get("x-yop-encrypt"));
                checkPayload(name, c, sdk, ex.queryParams, ex.bodyParams);
                if (encrypt) {
                    String encryptedKey = encryptItems(ex.headers.get("x-yop-encrypt"))[3];
                    check(name + " 会话密钥可被平台私钥解密(C1C3C2)", b64(Sm2Utils.decrypt((BCECPrivateKey) platform.getPrivate(),
                            Encodes.decodeBase64(encryptedKey))), sm4Key);
                }
            }
        }
    }

    /**
     * 用 SDK 的 RequestEncryptor + YopPKISigner 处理同一笔请求
     */
    private static Request<YopRequest> sdkSign(Case c, boolean encrypt, String requestId, EncryptOptions options,
                                               YopPKICredentials credentials, String securityReq) throws Exception {
        YopRequest yopRequest = new YopRequest(c.uri, c.method);
        Map<String, Object> params = c.params;
        if ("JSON".equals(c.contentType)) {
            String json = (String) YopRsaEncryptExampleJson.toJson(c.body());
            if (encrypt) {
                yopRequest.setEncryptContent(json);
            } else {
                yopRequest.setContent(json);
            }
        } else {
            for (Map.Entry<String, Object> entry : params.entrySet()) {
                if (entry.getValue() instanceof byte[]) {
                    yopRequest.addMultiPartFile(entry.getKey(), new ByteArrayInputStream((byte[]) entry.getValue()), "a.txt");
                } else if (encrypt && c.encryptParams.contains(entry.getKey())) {
                    yopRequest.addEncryptParameter(entry.getKey(), entry.getValue().toString());
                } else {
                    yopRequest.addParameter(entry.getKey(), entry.getValue().toString());
                }
            }
        }
        yopRequest.getRequestConfig().setNeedEncrypt(encrypt);
        Request<YopRequest> request = YopRequestMarshaller.getInstance().marshall(yopRequest);
        request.addHeader(Headers.YOP_APPKEY, APP_KEY);
        request.addHeader(Headers.YOP_REQUEST_ID, requestId);
        if (encrypt) {
            YopEncryptor encryptor = YopEncryptorFactory.getEncryptor(options.getAlg());
            if (!RequestEncryptor.encrypt("yeepay", "prod", request, APP_KEY, encryptor,
                    CompletableFuture.completedFuture(options))) {
                throw new IllegalStateException("sdk not encrypted");
            }
        }
        SignOptions signOptions = AuthorizationReqSupport.getAuthorizationReq(securityReq).getSignOptions();
        new YopPKISigner().sign(request, credentials, signOptions);
        return request;
    }

    /**
     * 比较发送出去的参数(已加密)：query/form 参数逐个比较，json 比较请求体
     */
    @SuppressWarnings("unchecked")
    private static void checkPayload(String name, Case c, Request<YopRequest> sdk,
                                     Map<String, Object> exQuery, Object exBody) throws Exception {
        if ("JSON".equals(c.contentType)) {
            String sdkBody = new String(toBytes(sdk.getContent()), "UTF-8");
            check(name + " 请求体", sdkBody, exBody);
            return;
        }
        Map<String, Object> exParams = "GET".equals(c.method) ? exQuery : (Map<String, Object>) exBody;
        for (Map.Entry<String, List<String>> entry : sdk.getParameters().entrySet()) {
            check(name + " 参数 " + entry.getKey(), entry.getValue().get(0), String.valueOf(exParams.get(entry.getKey())));
        }
    }

    // ------------------------------------------------------------------ multipart 只编码一次

    private static void multipartEncodeOnceCheck() throws Exception {
        KeyPair isv = rsaKeyPair(), platform = rsaKeyPair();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientId", SPECIAL_VALUE);
        body.put("merQual", new YopRsaEncryptExample.FileParam(new ByteArrayInputStream("file".getBytes("UTF-8")), "a.txt"));
        YopRsaEncryptExample.SignedRequest rsa = YopRsaEncryptExample.signRequest(YopRsaEncryptExample.YopRequestMethod.POST,
                "/yos/v1.0/test/upload", YopRsaEncryptExample.YopRequestContentType.MULTIPART_FORM, null, body, null, null,
                APP_KEY, b64(platform.getPublic().getEncoded()), b64(isv.getPrivate().getEncoded()), "rid", new Date());
        String rsaPart = multipartText(YopRsaEncryptExample.buildHttpRequest("https://localhost/yos/v1.0/test/upload", rsa));

        KeyPair sIsv = Sm2Utils.generateKeyPair(), sPlatform = Sm2Utils.generateKeyPair();
        body.put("merQual", new YopSM2EncryptExample.FileParam(new ByteArrayInputStream("file".getBytes("UTF-8")), "a.txt"));
        YopSM2EncryptExample.SignedRequest sm2 = YopSM2EncryptExample.signRequest(YopSM2EncryptExample.YopRequestMethod.POST,
                "/yos/v1.0/test/upload", YopSM2EncryptExample.YopRequestContentType.MULTIPART_FORM, null, body, null, null, null,
                APP_KEY, SM2_SERIAL_NO, b64(sPlatform.getPublic().getEncoded()), b64(sIsv.getPrivate().getEncoded()), "rid", new Date());
        String sm2Part = multipartText(YopSM2EncryptExample.buildHttpRequest("https://localhost/yos/v1.0/test/upload", sm2));

        String expected = "name=\"clientId\"\r\n\r\n" + HttpUtils.normalize(SPECIAL_VALUE) + "\r\n";
        check("RSA multipart 文本参数只编码一次(与SDK apache客户端一致)", rsaPart.contains(expected), true);
        check("SM2 multipart 文本参数只编码一次(与SDK apache客户端一致)", sm2Part.contains(expected), true);
        check("RSA multipart 无二次编码(%25)", rsaPart.contains("%25"), false);
        check("SM2 multipart 无二次编码(%25)", sm2Part.contains("%25"), false);
    }

    private static String multipartText(HttpUriRequest request) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ((HttpEntityEnclosingRequest) request).getEntity().writeTo(out);
        return new String(out.toByteArray(), "UTF-8");
    }

    // ------------------------------------------------------------------ 响应：RSA

    private static void rsaResponseChecks() throws Exception {
        KeyPair isv = rsaKeyPair(), platform = rsaKeyPair();
        String isvPri = b64(isv.getPrivate().getEncoded()), platformPub = b64(platform.getPublic().getEncoded());
        String aesKey = b64(randomBytes(16));
        YopEncryptor aes = YopEncryptorFactory.getEncryptor(RSA_AES_ALG);
        EncryptOptions options = new EncryptOptions(new YopSymmetricCredentials(APP_KEY, aesKey), RSA_AES_ALG);
        String bizJson = "{\"code\":\"OPR00000\",\"name\":\"" + SPECIAL_VALUE + "\"}";

        // 明文响应：平台签名(标准Base64，同网关)
        String plainBody = "{\n  \"result\" : " + bizJson + "\n}";
        Object r1 = YopRsaEncryptExample.handleResponse(YopRsaEncryptExample.YopRequestType.WEB,
                jsonResponse(plainBody, rsaPlatformSign(plainBody, platform, false), null),
                platformPub, isvPri, null).getResult();
        check("RSA响应 验签+明文解析", r1.toString().contains(SPECIAL_VALUE), true);

        // 整体加密响应：加密头沿用请求会话密钥
        String cipherBody = "{\"result\":\"" + aes.encryptToBase64(bizJson, options) + "\"}";
        String encHeader = "yop-encrypt-v1//AES_ECB_PKCS5Padding//" + "/stream//" + Encodes.encodeUrlSafeBase64("$".getBytes("UTF-8"));
        Object r2 = YopRsaEncryptExample.handleResponse(YopRsaEncryptExample.YopRequestType.WEB,
                jsonResponse(cipherBody, rsaPlatformSign(cipherBody, platform, true), encHeader),
                platformPub, isvPri, aesKey).getResult();
        check("RSA响应 整体加密解密", String.valueOf(((Map<?, ?>) r2).get("name")), SPECIAL_VALUE);

        // 部分加密响应 + 加密头携带商户公钥加密的会话密钥
        String newKey = b64(randomBytes(16));
        EncryptOptions newOptions = new EncryptOptions(new YopSymmetricCredentials(APP_KEY, newKey), RSA_AES_ALG);
        String partBody = "{\"result\":{\"code\":\"OPR00000\",\"name\":\"" + aes.encryptToBase64(SPECIAL_VALUE, newOptions) + "\"}}";
        String partHeader = "yop-encrypt-v1//AES_ECB_PKCS5Padding/"
                + Encodes.encodeUrlSafeBase64(RSA.encrypt(Encodes.decodeBase64(newKey), isv.getPublic()))
                + "//stream//" + Encodes.encodeUrlSafeBase64("$.name".getBytes("UTF-8"));
        Object r3 = YopRsaEncryptExample.handleResponse(YopRsaEncryptExample.YopRequestType.WEB,
                jsonResponse(partBody, rsaPlatformSign(partBody, platform, false), partHeader),
                platformPub, isvPri, aesKey).getResult();
        check("RSA响应 部分加密+响应会话密钥解密", String.valueOf(((Map<?, ?>) r3).get("name")), SPECIAL_VALUE);

        // 篡改后验签失败
        boolean rejected = false;
        try {
            YopRsaEncryptExample.handleResponse(YopRsaEncryptExample.YopRequestType.WEB,
                    jsonResponse(plainBody.replace("OPR00000", "OPR00001"), rsaPlatformSign(plainBody, platform, false), null),
                    platformPub, isvPri, null);
        } catch (SecurityException e) {
            rejected = true;
        }
        check("RSA响应 篡改后验签失败", rejected, true);

        // 加密的下载流
        byte[] file = ("文件内容-" + UUID.randomUUID()).getBytes("UTF-8");
        byte[] encFile = toBytes(aes.encrypt(new ByteArrayInputStream(file), options));
        File saved = (File) YopRsaEncryptExample.handleResponse(YopRsaEncryptExample.YopRequestType.FILE_DOWNLOAD,
                streamResponse(encFile, encHeader), platformPub, isvPri, aesKey).getResult();
        check("RSA响应 下载流解密", Arrays.equals(Files.readAllBytes(saved.toPath()), file), true);
        saved.delete();
    }

    // ------------------------------------------------------------------ 响应：SM2

    private static void sm2ResponseChecks() throws Exception {
        KeyPair isv = Sm2Utils.generateKeyPair(), platform = Sm2Utils.generateKeyPair();
        String isvPri = b64(isv.getPrivate().getEncoded()), platformPub = b64(platform.getPublic().getEncoded());
        String sm4Key = b64(randomBytes(16)), iv = Encodes.encodeUrlSafeBase64(randomBytes(16));
        YopEncryptor sm4 = YopEncryptorFactory.getEncryptor(SM4_ALG);
        EncryptOptions options = new EncryptOptions(new YopSymmetricCredentials(APP_KEY, sm4Key), SM4_ALG, iv, SM4_AAD);
        String bizJson = "{\"code\":\"OPR00000\",\"name\":\"" + SPECIAL_VALUE + "\"}";

        String plainBody = "{\n  \"result\" : " + bizJson + "\n}";
        Object r1 = YopSM2EncryptExample.handleResponse(YopSM2EncryptExample.YopRequestType.WEB,
                sm2JsonResponse(plainBody, platform, null), SM2_SERIAL_NO, platformPub, isvPri, null, null).getResult();
        check("SM2响应 验签+明文解析", r1.toString().contains(SPECIAL_VALUE), true);

        String cipherBody = "{\"result\":\"" + sm4.encryptToBase64(bizJson, options) + "\"}";
        String encHeader = "yop-encrypt-v1/" + SM2_SERIAL_NO + "/SM4_CBC_PKCS5Padding//" + iv + ";" + SM4_AAD
                + "/stream//" + Encodes.encodeUrlSafeBase64("$".getBytes("UTF-8"));
        Object r2 = YopSM2EncryptExample.handleResponse(YopSM2EncryptExample.YopRequestType.WEB,
                sm2JsonResponse(cipherBody, platform, encHeader), SM2_SERIAL_NO, platformPub, isvPri, sm4Key, iv).getResult();
        check("SM2响应 整体加密解密", String.valueOf(((Map<?, ?>) r2).get("name")), SPECIAL_VALUE);

        String newKey = b64(randomBytes(16)), newIv = Encodes.encodeUrlSafeBase64(randomBytes(16));
        EncryptOptions newOptions = new EncryptOptions(new YopSymmetricCredentials(APP_KEY, newKey), SM4_ALG, newIv, SM4_AAD);
        String partBody = "{\"result\":{\"code\":\"OPR00000\",\"name\":\"" + sm4.encryptToBase64(SPECIAL_VALUE, newOptions) + "\"}}";
        String partHeader = "yop-encrypt-v1/" + SM2_SERIAL_NO + "/SM4_CBC_PKCS5Padding/"
                + Encodes.encodeUrlSafeBase64(Sm2Utils.encrypt((BCECPublicKey) isv.getPublic(), Encodes.decodeBase64(newKey)))
                + "/" + newIv + ";" + SM4_AAD + "/stream//" + Encodes.encodeUrlSafeBase64("$.name".getBytes("UTF-8"));
        Object r3 = YopSM2EncryptExample.handleResponse(YopSM2EncryptExample.YopRequestType.WEB,
                sm2JsonResponse(partBody, platform, partHeader), SM2_SERIAL_NO, platformPub, isvPri, sm4Key, iv).getResult();
        check("SM2响应 部分加密+响应会话密钥解密", String.valueOf(((Map<?, ?>) r3).get("name")), SPECIAL_VALUE);

        boolean rejected = false;
        try {
            BasicHttpResponse tampered = sm2JsonResponse(plainBody, platform, null);
            tampered.setEntity(new StringEntity(plainBody.replace("OPR00000", "OPR00001"), ContentType.APPLICATION_JSON));
            YopSM2EncryptExample.handleResponse(YopSM2EncryptExample.YopRequestType.WEB, tampered,
                    SM2_SERIAL_NO, platformPub, isvPri, null, null);
        } catch (SecurityException e) {
            rejected = true;
        }
        check("SM2响应 篡改后验签失败", rejected, true);

        byte[] file = ("文件内容-" + UUID.randomUUID()).getBytes("UTF-8");
        byte[] encFile = toBytes(sm4.encrypt(new ByteArrayInputStream(file), options));
        File saved = (File) YopSM2EncryptExample.handleResponse(YopSM2EncryptExample.YopRequestType.FILE_DOWNLOAD,
                streamResponse(encFile, encHeader), SM2_SERIAL_NO, platformPub, isvPri, sm4Key, iv).getResult();
        check("SM2响应 下载流解密", Arrays.equals(Files.readAllBytes(saved.toPath()), file), true);
        saved.delete();
    }

    // ------------------------------------------------------------------ 回调：RSA

    private static void rsaCallbackCheck() throws Exception {
        KeyPair isv = rsaKeyPair(), platform = rsaKeyPair();
        String bizData = "{\"orderId\":\"p2check\",\"status\":\"SUCCESS\",\"name\":\"" + SPECIAL_VALUE + "\"}";
        // 模拟平台：按 DigitalEnvelopeUtils 的逆过程生成数字信封
        byte[] randomKey = randomBytes(16);
        String sign = RSA.sign(bizData, platform.getPrivate(), DigestAlgEnum.SHA256);
        EncryptOptions aesOptions = new EncryptOptions(new YopSymmetricCredentials(Encodes.encodeBase64(randomKey)), YopConstants.AES);
        String encryptedData = YopEncryptorFactory.getEncryptor(YopConstants.AES).encryptToBase64(bizData + "$" + sign, aesOptions);
        String encryptedKey = Encodes.encodeUrlSafeBase64(RSA.encrypt(randomKey, isv.getPublic()));
        String response = encryptedKey + "$" + encryptedData + "$AES$SHA256";
        String formBody = "customerIdentification=" + APP_KEY + "&response=" + URLEncoder.encode(response, "UTF-8");

        Map<String, String> params = YopRsaCallbackExample.parseFormBody(formBody);
        check("RSA回调 appKey", params.get("customerIdentification"), APP_KEY);
        String plain = YopRsaCallbackExample.decrypt(params.get("response"),
                YopRsaCallbackExample.string2PrivateKey(b64(isv.getPrivate().getEncoded())),
                YopRsaCallbackExample.string2PublicKey(b64(platform.getPublic().getEncoded())));
        check("RSA回调 验签+解密", plain, bizData);

        boolean rejected = false;
        try {
            YopRsaCallbackExample.decrypt(response, isv.getPrivate(), rsaKeyPair().getPublic());
        } catch (SecurityException e) {
            rejected = true;
        }
        check("RSA回调 错误平台公钥验签失败", rejected, true);
    }

    // ------------------------------------------------------------------ 回调：SM2

    private static void sm2CallbackCheck() throws Exception {
        KeyPair isv = Sm2Utils.generateKeyPair(), platform = Sm2Utils.generateKeyPair();
        String bizData = "{\"orderId\":\"p2check\",\"status\":\"SUCCESS\",\"name\":\"" + SPECIAL_VALUE + "\"}";
        String httpPath = "/yop-callback/payNotify";

        // 模拟平台：SM4 加密通知体，SM2 加密会话密钥，SM2 签名
        String sm4Key = b64(randomBytes(16)), iv = Encodes.encodeUrlSafeBase64(randomBytes(16));
        EncryptOptions options = new EncryptOptions(new YopSymmetricCredentials(APP_KEY, sm4Key), SM4_ALG, iv, SM4_AAD);
        String body = "\"" + YopEncryptorFactory.getEncryptor(SM4_ALG).encryptToBase64(bizData, options) + "\"";
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("x-yop-request-id", "cs_" + System.currentTimeMillis());
        headers.put("x-yop-appkey", APP_KEY);
        headers.put("x-yop-content-sm3", Encodes.encodeHex(MessageDigest.getInstance("SM3", "BC").digest(body.getBytes("UTF-8"))));
        headers.put("x-yop-encrypt", "yop-encrypt-v1//SM4_CBC_PKCS5Padding/"
                + Encodes.encodeUrlSafeBase64(Sm2Utils.encrypt((BCECPublicKey) isv.getPublic(), Encodes.decodeBase64(sm4Key)))
                + "/" + iv + ";" + SM4_AAD + "/stream//" + Encodes.encodeUrlSafeBase64("$".getBytes("UTF-8")));
        // 证书序列号用10进制传，验证示例的16进制转换
        headers.put("x-yop-sign-serial-no", "275568425014");
        String signedHeaders = "content-length;content-type;x-yop-content-sm3;x-yop-encrypt;x-yop-request-id";
        String authString = "yop-auth-v3/" + APP_KEY + "/" + utc(new Date()) + "/1800";
        // 规范串按 SDK YopSm2CallbackProtocol.preparePlainText 构造；content-length 不在请求头时按请求体计算
        List<String> kvs = new ArrayList<>();
        Map<String, String> lower = new HashMap<>();
        for (Map.Entry<String, String> e : headers.entrySet()) {
            lower.put(e.getKey().toLowerCase(), e.getValue());
        }
        lower.put("content-length", String.valueOf(body.getBytes("UTF-8").length));
        for (String h : signedHeaders.split(";")) {
            kvs.add(HttpUtils.normalize(h) + ":" + HttpUtils.normalize(lower.get(h).trim()));
        }
        Collections.sort(kvs);
        String canonical = authString + "\nPOST\n" + HttpUtils.getCanonicalURIPath(httpPath) + "\n\n" + String.join("\n", kvs);
        String signature = Sm2Utils.sign(canonical, (BCECPrivateKey) platform.getPrivate());
        headers.put("Authorization", "YOP-SM2-SM3 " + authString + "/" + signedHeaders + "/" + signature + "$SM3");

        Map<String, BCECPublicKey> yopPublicKeys = Collections.singletonMap(Long.toHexString(275568425014L),
                YopSm2CallbackExample.string2PublicKey(b64(platform.getPublic().getEncoded())));
        BCECPrivateKey isvPri = YopSm2CallbackExample.string2PrivateKey(b64(isv.getPrivate().getEncoded()));
        String plain = YopSm2CallbackExample.handleCallback("POST", httpPath, Collections.<String, String>emptyMap(),
                headers, body, yopPublicKeys, isvPri);
        check("SM2回调 验签+解密", plain, bizData);

        boolean rejected = false;
        try {
            YopSm2CallbackExample.handleCallback("POST", "/other", Collections.<String, String>emptyMap(),
                    headers, body, yopPublicKeys, isvPri);
        } catch (SecurityException e) {
            rejected = true;
        }
        check("SM2回调 路径不符验签失败", rejected, true);

        // 应答签名可被 SDK 用商户公钥验证(平台侧验签)
        Map<String, String> respHeaders = YopSm2CallbackExample.buildResponseHeaders(YopSm2CallbackExample.SUCCESS_BODY, isvPri);
        check("SM2回调 应答签名", Sm2Utils.verifySign(YopSm2CallbackExample.SUCCESS_BODY, respHeaders.get("x-yop-sign"),
                (BCECPublicKey) isv.getPublic()), true);
    }

    // ------------------------------------------------------------------ 工具

    private static final class YopRsaEncryptExampleJson {
        private static final ObjectMapper MAPPER = new ObjectMapper();

        static Object toJson(Object value) throws Exception {
            return MAPPER.writeValueAsString(value);
        }
    }

    private static class Case {
        final String name, method, uri, contentType;
        final Map<String, Object> params;
        final Set<String> encryptParams;

        Case(String name, String method, String uri, String contentType, Map<String, Object> params, Set<String> encryptParams) {
            this.name = name;
            this.method = method;
            this.uri = uri;
            this.contentType = contentType;
            this.params = params;
            this.encryptParams = encryptParams;
        }

        Map<String, Object> query() {
            return "GET".equals(method) ? params : null;
        }

        Map<String, Object> body() {
            if ("GET".equals(method)) {
                return null;
            }
            // 文件参数每次都要新的流
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : params.entrySet()) {
                copy.put(e.getKey(), e.getValue() instanceof byte[]
                        ? new ByteArrayInputStream((byte[]) e.getValue()) : e.getValue());
            }
            return copy;
        }
    }

    private static List<Case> cases() throws Exception {
        Map<String, Object> getParams = new LinkedHashMap<>();
        getParams.put("parentMerchantNo", "10080019187");
        getParams.put("orderId", SPECIAL_VALUE);
        Map<String, Object> formParams = new LinkedHashMap<>(getParams);
        formParams.put("smsCode", "111111");
        Map<String, Object> jsonParams = new LinkedHashMap<>();
        Map<String, Object> arg0 = new LinkedHashMap<>();
        arg0.put("string", SPECIAL_VALUE);
        arg0.put("array", Collections.singletonList("test"));
        jsonParams.put("arg0", arg0);
        Map<String, Object> uploadParams = new LinkedHashMap<>();
        uploadParams.put("clientId", SPECIAL_VALUE);
        uploadParams.put("merQual", "file-content".getBytes("UTF-8"));
        return Arrays.asList(
                new Case("GET form", "GET", "/rest/v1.0/trade/order/query", "FORM_URL_ENCODE", getParams,
                        Collections.singleton("orderId")),
                new Case("POST form", "POST", "/rest/v1.0/frontcashier/agreement/sign/confirm", "FORM_URL_ENCODE", formParams,
                        Collections.singleton("smsCode")),
                new Case("POST json", "POST", "/rest/v1.0/test/http-json/test", "JSON", jsonParams,
                        Collections.singleton("$")),
                new Case("文件上传", "POST", "/yos/v1.0/sys/merchant/qual/upload", "MULTIPART_FORM", uploadParams,
                        Collections.singleton("clientId")));
    }

    private static BasicHttpResponse jsonResponse(String body, String sign, String encryptHeader) {
        BasicHttpResponse response = new BasicHttpResponse(HttpVersion.HTTP_1_1, 200, "OK");
        response.setEntity(new StringEntity(body, ContentType.APPLICATION_JSON));
        response.addHeader("x-yop-request-id", UUID.randomUUID().toString());
        response.addHeader("x-yop-sign", sign);
        if (null != encryptHeader) {
            response.addHeader("x-yop-encrypt", encryptHeader);
        }
        return response;
    }

    private static BasicHttpResponse sm2JsonResponse(String body, KeyPair platform, String encryptHeader) {
        // 与 SDK YopSigner.checkSignature 一致：去除空白字符后签名
        BasicHttpResponse response = jsonResponse(body, Sm2Utils.sign(body.replaceAll("[ \t\n]", ""),
                (BCECPrivateKey) platform.getPrivate()), encryptHeader);
        response.addHeader("x-yop-sign-serial-no", SM2_SERIAL_NO);
        return response;
    }

    private static BasicHttpResponse streamResponse(byte[] content, String encryptHeader) {
        BasicHttpResponse response = new BasicHttpResponse(HttpVersion.HTTP_1_1, 200, "OK");
        ByteArrayEntity entity = new ByteArrayEntity(content, ContentType.APPLICATION_OCTET_STREAM);
        response.setEntity(entity);
        response.addHeader("Content-Disposition", "attachment; filename=p2check.txt");
        response.addHeader("x-yop-encrypt", encryptHeader);
        return response;
    }

    private static String rsaPlatformSign(String body, KeyPair platform, boolean urlSafe) {
        String content = body.replaceAll("[ \t\n]", "");
        return RSA.sign(content, platform.getPrivate(), DigestAlgEnum.SHA256, new SignOptions().withUrlSafe(urlSafe)) + "$SHA256";
    }

    private static String[] encryptItems(String encryptHeader) {
        return encryptHeader.split("/", -1);
    }

    private static String authTime(Request<YopRequest> request) {
        return request.getHeaders().get(Headers.AUTHORIZATION).split(" ")[1].split("/")[2];
    }

    private static String utc(Date date) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
        return sdf.format(date);
    }

    private static KeyPair rsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static byte[] randomBytes(int len) {
        byte[] bytes = new byte[len];
        new Random().nextBytes(bytes);
        return bytes;
    }

    private static String b64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static byte[] toBytes(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int n;
        while ((n = in.read(buffer)) > -1) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static void check(String name, Object actual, Object expected) {
        boolean ok = Objects.equals(actual, expected);
        if (!ok) {
            failures++;
        }
        System.out.println((ok ? "[PASS] " : "[FAIL] ") + name + (ok ? "" : ("\n    expected: " + expected + "\n    actual:   " + actual)));
    }
}
