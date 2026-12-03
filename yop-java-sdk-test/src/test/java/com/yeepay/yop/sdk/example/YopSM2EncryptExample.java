/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.example;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.apache.http.Header;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.entity.ByteArrayEntity;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.entity.mime.HttpMultipartMode;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.bouncycastle.asn1.ASN1EncodableVector;
import org.bouncycastle.asn1.ASN1Encoding;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.crypto.engines.SM2Engine;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.crypto.params.ParametersWithRandom;
import org.bouncycastle.crypto.signers.SM2Signer;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPrivateKey;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.jce.spec.ECParameterSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.math.BigInteger;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * title: SM2 加密示例（不依赖 yop-java-sdk，可整类复制使用）<br>
 * description: 覆盖 GET form、POST form、POST json、文件上传、文件下载、敏感字段加密、响应验签、响应解密<br>
 * <p>
 * 协议：yop-auth-v3（YOP-SM2-SM3），与 yop-java-sdk 中 YopPKISigner、RequestEncryptor、
 * YopSignatureCheckAnalyzer、YopContentDecryptAnalyzer 的实现保持一致。
 * <p>
 * 该类只依赖以下三方包（复制本类时引入即可）：
 * 1. org.apache.httpcomponents:httpclient，版本4.5.13以上（会传递引入 httpcore、commons-logging）
 * 2. org.apache.httpcomponents:httpmime，版本4.5.13以上（文件上传）
 * 3. com.fasterxml.jackson.core:jackson-databind，版本2.13.2以上
 * 4. org.slf4j:slf4j-api，版本1.7以上
 * 5. org.bouncycastle:bcprov-jdk18on 1.78以上(JDK8及以上；老项目可用 bcprov-jdk15on，版本须1.62以上，低版本不支持C1C3C2，无法加密)
 * <p>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2023/9/27
 */
public class YopSM2EncryptExample {

    private static final Logger LOGGER = LoggerFactory.getLogger(YopSM2EncryptExample.class);

    //须引入第三方包 org.apache.httpcomponents:httpclient
    private static final CloseableHttpClient httpClient;
    //须引入第三方包 com.fasterxml.jackson.core:jackson-databind
    private static final ObjectMapper OBJECT_MAPPER;

    static {
        // 国密算法依赖 BouncyCastle
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        // 自定义连接池大小、默认超时时间
        httpClient = HttpClients.custom()
                .setMaxConnPerRoute(100)
                .setMaxConnTotal(200)
                .setDefaultRequestConfig(
                        RequestConfig.custom()
                                .setConnectionRequestTimeout(3000)
                                .setConnectTimeout(3000)
                                .setSocketTimeout(30000)
                                .build())
                .build();
        OBJECT_MAPPER = new ObjectMapper();
        OBJECT_MAPPER.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        OBJECT_MAPPER.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        OBJECT_MAPPER.configure(JsonParser.Feature.ALLOW_COMMENTS, true);
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_INVALID_SUBTYPE, false);
        OBJECT_MAPPER.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        OBJECT_MAPPER.enable(SerializationFeature.WRITE_ENUMS_USING_TO_STRING);
        OBJECT_MAPPER.enable(DeserializationFeature.READ_ENUMS_USING_TO_STRING);
        // 小数都用BigDecimal，默认的是Double
        OBJECT_MAPPER.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        OBJECT_MAPPER.setNodeFactory(JsonNodeFactory.withExactBigDecimals(true));
    }

    // TODO 替换为商户自己的应用标识
    private static final String APP_KEY = "替换为你的appKey";
    // TODO 替换为商户SM2私钥(PKCS8格式，Base64编码)，请妥善保管，切勿提交到代码仓库
    private static final String ISV_PRIVATE_KEY = "替换为商户SM2私钥";
    // TODO 替换为易宝平台SM2证书序列号(16进制)，沙箱与生产不同，平台证书更换后序列号会变
    private static final String YOP_CERT_SERIAL_NO = "替换为易宝平台SM2证书序列号";
    // TODO 替换为上述序列号对应的易宝平台SM2公钥(X509格式，Base64编码)，可从易宝开放平台下载平台证书后提取
    private static final String YOP_PUBLIC_KEY = "替换为易宝平台SM2公钥";

    private static final String SERVER_ROOT = "https://sandbox.yeepay.com/yop-center";
    private static final String SLASH = "/";
    private static final String UNDER_LINE = "_";
    private static final String SEMICOLON = ";";
    private static final String EMPTY = "";
    private static final String DOLLAR = "$";

    private static final String SM4 = "SM4";
    private static final String SM4_ENCRYPT_ALG = "SM4/CBC/PKCS5Padding";
    // 附加信息，CBC 模式下不参与运算，与 SDK 保持一致传 "yop" 的URL安全Base64
    private static final String SM4_AAD = "eW9w";
    private static final String YOP_ENCRYPT_PROTOCOL = "yop-encrypt-v1";
    private static final String STREAM = "stream";
    private static final String DEFAULT_ENCODING = "UTF-8";
    private static final String DEFAULT_YOP_PROTOCOL_VERSION = "yop-auth-v3";
    public static final String DEFAULT_AUTH_PREFIX_SM2 = "YOP-SM2-SM3";
    private static final String DEFAULT_DIGEST_ALG = "SM3";
    private static final String SIGNATURE_DIGEST_SUFFIX = "SM3";
    private static final int DEFAULT_EXPIRATION_IN_SECONDS = 1800;

    private static final String YOP_SDK_VERSION = "x-yop-sdk-version";
    private static final String YOP_SDK_LANGS = "x-yop-sdk-langs";
    private static final String YOP_REQUEST_ID = "x-yop-request-id";
    private static final String YOP_APPKEY = "x-yop-appkey";
    private static final String YOP_CONTENT_SM3 = "x-yop-content-sm3";
    private static final String YOP_ENCRYPT = "x-yop-encrypt";
    private static final String YOP_SIGN = "x-yop-sign";
    private static final String YOP_SIGN_SERIAL_NO = "x-yop-sign-serial-no";
    private static final String YOP_SERIAL_NO = "x-yop-serial-no";
    private static final String AUTHORIZATION = "Authorization";
    private static final String CONTENT_DISPOSITION = "Content-Disposition";
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String CONTENT_LENGTH = "content-length";

    /**
     * 参与签名的请求头(请求中存在才签)，与 SDK YopPKISigner 一致
     */
    private static final Set<String> HEADERS_TO_SIGN = new HashSet<>(Arrays.asList(
            "content-length", "content-type", "content-md5",
            "x-yop-request-id", "x-yop-date", "x-yop-appkey",
            "x-yop-content-sha256", "x-yop-hash-crc64ecma", "x-yop-content-sm3", "x-yop-encrypt"));

    public static void main(String[] args) throws Exception {
        if (APP_KEY.startsWith("替换为") || ISV_PRIVATE_KEY.startsWith("替换为")
                || YOP_CERT_SERIAL_NO.startsWith("替换为") || YOP_PUBLIC_KEY.startsWith("替换为")) {
            LOGGER.warn("请先替换 APP_KEY、ISV_PRIVATE_KEY、YOP_CERT_SERIAL_NO、YOP_PUBLIC_KEY 再运行示例");
            return;
        }
        // get请求，form参数，返回json
        getFormExample();

        // 文件下载接口，返回文件流
        downloadExample();

        // post请求，form参数，返回json
        postFormExample();

        // post请求，json参数，返回json
        postJsonExample();

        // post请求，文件上传，返回json
        uploadExample();
    }

    /**
     * HTTP GET 请求
     *
     * @param serverRoot    请求端点地址
     * @param apiUri        请求接口地址
     * @param params        查询参数Map
     * @param encryptParams 指定待加密参数名，为null时不加密(请求、响应均不加密)
     * @param appKey        应用标识
     * @param yopCertSerialNo 平台证书序列号
     * @param yopPublicKey  平台公钥
     * @param isvPrivateKey 商户私钥
     * @return ApiResponse
     */
    public static ApiResponse get(String serverRoot,
                                  String apiUri,
                                  Map<String, Object> params,
                                  Set<String> encryptParams,
                                  String appKey,
                                  String yopCertSerialNo,
                                  String yopPublicKey,
                                  String isvPrivateKey) throws Exception {
        // GET 请求不支持http-body参数，参数都放在query中
        return request(serverRoot, YopRequestType.WEB, YopRequestMethod.GET, apiUri,
                YopRequestContentType.FORM_URL_ENCODE, params, null,
                encryptParams, appKey, yopCertSerialNo, yopPublicKey, isvPrivateKey);
    }

    /**
     * HTTP POST 请求
     *
     * @param serverRoot    请求端点地址
     * @param apiUri        请求接口地址
     * @param contentType   内容类型(form/json)
     * @param params        业务参数Map
     * @param encryptParams 指定待加密参数名，为null时不加密；json请求时整体加密请求体
     * @param appKey        应用标识
     * @param yopCertSerialNo 平台证书序列号
     * @param yopPublicKey  平台公钥
     * @param isvPrivateKey 商户私钥
     * @return ApiResponse
     */
    public static ApiResponse post(String serverRoot,
                                   String apiUri, YopRequestContentType contentType,
                                   Map<String, Object> params,
                                   Set<String> encryptParams,
                                   String appKey,
                                   String yopCertSerialNo,
                                   String yopPublicKey,
                                   String isvPrivateKey) throws Exception {
        if (null == params || params.isEmpty()) {
            throw new IllegalArgumentException("biz params must not be null or empty");
        }

        // 含文件参数时，纠正为文件上传
        for (Object value : params.values()) {
            if (isFileParam(value)) {
                return upload(serverRoot, apiUri, params, encryptParams, appKey, yopCertSerialNo, yopPublicKey, isvPrivateKey);
            }
        }

        return request(serverRoot, YopRequestType.WEB, YopRequestMethod.POST, apiUri, contentType, null, params,
                encryptParams, appKey, yopCertSerialNo, yopPublicKey, isvPrivateKey);
    }

    /**
     * HTTP POST 文件上传(multipart/form-data)
     *
     * @param serverRoot    请求端点地址
     * @param apiUri        请求接口地址
     * @param params        业务参数Map(文件参数支持 File、InputStream、FileParam)
     * @param encryptParams 指定待加密参数名，为null时不加密(文件参数也可加密)
     * @param appKey        应用标识
     * @param yopCertSerialNo 平台证书序列号
     * @param yopPublicKey  平台公钥
     * @param isvPrivateKey 商户私钥
     * @return ApiResponse
     */
    public static ApiResponse upload(String serverRoot,
                                     String apiUri,
                                     Map<String, Object> params,
                                     Set<String> encryptParams,
                                     String appKey,
                                     String yopCertSerialNo,
                                     String yopPublicKey,
                                     String isvPrivateKey) throws Exception {
        if (null == params || params.isEmpty()) {
            throw new IllegalArgumentException("biz params must not be null or empty");
        }
        return request(serverRoot, YopRequestType.MULTI_FILE_UPLOAD, YopRequestMethod.POST, apiUri,
                YopRequestContentType.MULTIPART_FORM, null, params,
                encryptParams, appKey, yopCertSerialNo, yopPublicKey, isvPrivateKey);
    }

    /**
     * HTTP 文件下载 请求
     *
     * @param serverRoot    请求端点地址
     * @param apiUri        请求接口地址
     * @param httpMethod    请求方法
     * @param contentType   内容类型
     * @param params        参数Map
     * @param encryptParams 指定待加密参数名，为null时不加密
     * @param appKey        应用标识
     * @param yopCertSerialNo 平台证书序列号
     * @param yopPublicKey  平台公钥
     * @param isvPrivateKey 商户私钥
     * @return ApiResponse，result 为下载到本地的临时文件
     */
    public static ApiResponse download(String serverRoot,
                                       String apiUri,
                                       YopRequestMethod httpMethod,
                                       YopRequestContentType contentType,
                                       Map<String, Object> params,
                                       Set<String> encryptParams,
                                       String appKey,
                                       String yopCertSerialNo,
                                       String yopPublicKey,
                                       String isvPrivateKey) throws Exception {
        Map<String, Object> queryParams = null, bodyParams = null;
        if (YopRequestMethod.GET == httpMethod) {
            queryParams = params;
        } else {
            bodyParams = params;
        }

        return request(serverRoot, YopRequestType.FILE_DOWNLOAD, httpMethod, apiUri, contentType, queryParams, bodyParams,
                encryptParams, appKey, yopCertSerialNo, yopPublicKey, isvPrivateKey);
    }

    private static void downloadExample() throws Exception {
        // 接口地址
        String apiUri = "/yos/v1.0/test/test/ceph-download";

        // TODO 请求方法，根据接口文档，实际情况来选择GET/POST
        YopRequestMethod httpMethod = YopRequestMethod.GET;

        // TODO 请求内容类型，根据接口文档，实际情况来选择form/json
        YopRequestContentType contentType = YopRequestContentType.FORM_URL_ENCODE;

        //  TODO 构建业务参数，根据接口文档填充接口参数
        Map<String, Object> params = new HashMap<>();
        params.put("fileName", "wym-test.txt");

        // TODO 根据接口需要选择示例1或示例2，如果不涉及敏数据，建议走示例1
        // 示例1、参数不加密
        ApiResponse apiResponse1 = download(SERVER_ROOT, apiUri, httpMethod, contentType,
                params, null, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse1);

        // 示例2、参数加密，填充敏感字段名，下载的文件流会被加密返回，示例中已自动解密
        Set<String> encryptParams = new HashSet<>();
        encryptParams.add("fileName");
        ApiResponse apiResponse2 = download(SERVER_ROOT, apiUri, httpMethod, contentType,
                params, encryptParams, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse2);
    }

    private static void getFormExample() throws Exception {
        // 接口地址
        String apiUri = "/rest/v1.0/test/errorcode2";

        //  TODO 构建业务参数，根据接口文档填充接口参数
        Map<String, Object> params = new HashMap<>();
        params.put("errorCode", "000027");

        // TODO 根据接口需要选择示例1或示例2，如果不涉及敏数据，建议走示例1
        // 示例1、参数不加密
        ApiResponse apiResponse1 = get(SERVER_ROOT, apiUri, params, null, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse1);

        // 示例2、参数加密，填充敏感字段名
        Set<String> encryptParams = new HashSet<>();
        encryptParams.add("errorCode");
        ApiResponse apiResponse2 = get(SERVER_ROOT, apiUri, params, encryptParams, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse2);
    }

    private static void postFormExample() throws Exception {
        // 接口地址
        String apiUri = "/rest/v1.0/frontcashier/agreement/sign/confirm";

        // 请求内容类型
        YopRequestContentType contentType = YopRequestContentType.FORM_URL_ENCODE;

        // POST 请求http-body参数
        Map<String, Object> params = new HashMap<>();
        params.put("parentMerchant", "10080041523");
        params.put("merchantNo", "10080041523");
        params.put("smsCode", "11111131");
        params.put("merchantFlowId", "111111");

        // TODO 根据接口需要选择示例1或示例2，如果不涉及敏数据，建议走示例1
        // 示例1、参数不加密
        ApiResponse apiResponse1 = post(SERVER_ROOT, apiUri, contentType,
                params, null, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse1);

        // 示例2、参数加密，填充敏感字段名
        Set<String> encryptParams = new HashSet<>();
        encryptParams.add("smsCode");
        ApiResponse apiResponse2 = post(SERVER_ROOT, apiUri, contentType,
                params, encryptParams, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse2);
    }

    private static void uploadExample() throws Exception {
        // 接口地址
        String apiUri = "/yos/v1.0/sys/merchant/qual/upload";

        // POST 请求http-body参数
        Map<String, Object> params = new HashMap<>();
        params.put("clientId", APP_KEY);
        // 注意：以下分别展示了远程文件、本地文件两种示例，请根据情况选择其一
        params.put("merQual", new FileParam(new URL("https://open.yeepay.com/apis/docs/apis/common/ALL.json"), "abc.json"));
//        params.put("merQual", new File("/tmp/abc.json"));

        // TODO 根据接口需要选择示例1或示例2，如果不涉及敏数据，建议走示例1
        // 示例1、参数不加密
        ApiResponse apiResponse1 = upload(SERVER_ROOT, apiUri,
                params, null, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse1);

        // 示例2、参数加密，填充敏感字段名（文件参数名也可以放进来，文件流会被加密上传）
//        params.put("merQual", new FileParam(new URL("https://open.yeepay.com/apis/docs/apis/common/ALL.json"), "abc.json"));
//        Set<String> encryptParams = new HashSet<>();
//        encryptParams.add("clientId");
//        ApiResponse apiResponse2 = upload(SERVER_ROOT, apiUri,
//                params, encryptParams, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
//        LOGGER.info("apiResponse:{}", apiResponse2);
    }

    private static void postJsonExample() throws Exception {
        // 接口地址
        String apiUri = "/rest/v1.0/test-wdc/test/http-json/test";

        // 请求内容类型
        YopRequestContentType contentType = YopRequestContentType.JSON;

        // POST-json请求支持http-body参数，此处为嵌套复杂对象示例
        Map<String, Object> params = new HashMap<>();
        Map<String, Object> arg0 = new HashMap<>();
        arg0.put("string", "hello world");
        arg0.put("array", Arrays.asList("test"));
        params.put("arg0", arg0);
        Map<String, Object> arg1 = new HashMap<>();
        arg1.put("appId", "app_1111111111");
        arg1.put("customerNo", "333333333");
        params.put("arg1", arg1);

        // TODO 根据接口需要选择示例1或示例2，如果不涉及敏数据，建议走示例1
        // 示例1、参数不加密
        ApiResponse apiResponse1 = post(SERVER_ROOT, apiUri, contentType,
                params, null, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse1);

        // 示例2、参数加密，json方式时，直接加密整个请求体即可
        Set<String> encryptParams = new HashSet<>();
        encryptParams.add(DOLLAR);// $代表整体加密(所有参数均加密)
        ApiResponse apiResponse2 = post(SERVER_ROOT, apiUri, contentType,
                params, encryptParams, APP_KEY, YOP_CERT_SERIAL_NO, YOP_PUBLIC_KEY, ISV_PRIVATE_KEY);
        LOGGER.info("apiResponse:{}", apiResponse2);
    }

    /**
     * 请求响应处理
     *
     * @param serverRoot    请求端点地址
     * @param requestType   请求类型
     * @param httpMethod    请求方法
     * @param apiUri        请求接口地址
     * @param contentType   请求内容类型
     * @param queryParams   http-query参数
     * @param bodyParams    http-body参数
     * @param encryptParams 待加密参数名，为null时不加密
     * @param appKey        应用标识
     * @param yopCertSerialNo 平台证书序列号
     * @param yopPublicKey  平台公钥
     * @param isvPrivateKey 商户私钥
     * @return ApiResponse
     */
    public static ApiResponse request(String serverRoot,
                                      YopRequestType requestType, YopRequestMethod httpMethod, String apiUri,
                                      YopRequestContentType contentType, Map<String, Object> queryParams,
                                      Map<String, Object> bodyParams, Set<String> encryptParams,
                                      String appKey, String yopCertSerialNo, String yopPublicKey,
                                      String isvPrivateKey) throws Exception {
        // 会话密钥及IV，需要加密时每笔请求随机生成
        String encryptKey = null, encryptIv = null;
        if (null != encryptParams) {
            encryptKey = encodeBase64(generateRandomKey());
            encryptIv = encodeBase64(generateRandomIv());
        }

        // 参数加密、计算摘要、签名
        SignedRequest signedRequest = signRequest(httpMethod, apiUri, contentType, queryParams, bodyParams,
                encryptParams, encryptKey, encryptIv, appKey, yopCertSerialNo, yopPublicKey, isvPrivateKey,
                UUID.randomUUID().toString(), new Date());

        // 构建http请求
        HttpUriRequest httpUriRequest = buildHttpRequest(serverRoot + apiUri, signedRequest);

        // 发送http请求，并处理API响应
        CloseableHttpResponse response = httpClient.execute(httpUriRequest);
        try {
            return handleResponse(requestType, response, yopCertSerialNo, yopPublicKey, isvPrivateKey,
                    encryptKey, encryptIv);
        } finally {
            closeQuietly(response);
        }
    }

    /**
     * 已签名的请求
     */
    static class SignedRequest {
        YopRequestMethod httpMethod;
        YopRequestContentType contentType;
        // 处理后(已加密)的query参数
        Map<String, Object> queryParams;
        // 处理后(已加密)的body参数，json请求时为json字符串，否则为Map
        Object bodyParams;
        // 待发送的请求头(含签名头)
        Map<String, String> headers;
        // 规范请求串，排查验签问题时可打印
        String canonicalRequest;
    }

    /**
     * 参数加密、计算摘要、签名
     *
     * @param encryptKey 会话密钥(SM4，Base64)，为null时不加密
     * @param encryptIv  会话IV(Base64)
     * @param requestId  请求号
     * @param timestamp  签名时间
     */
    static SignedRequest signRequest(YopRequestMethod httpMethod, String apiUri, YopRequestContentType contentType,
                                     Map<String, Object> queryParams, Map<String, Object> bodyParams,
                                     Set<String> encryptParams, String encryptKey, String encryptIv,
                                     String appKey, String yopCertSerialNo, String yopPublicKey,
                                     String isvPrivateKey, String requestId, Date timestamp) throws Exception {
        // 非法参数过滤
        queryParams = autoFixParams(queryParams);
        bodyParams = autoFixParams(bodyParams);

        // 敏感业务参数加密
        boolean encrypt = null != encryptKey;
        Set<String> toEncrypt = encrypt && null != encryptParams ? encryptParams : Collections.<String>emptySet();
        Set<String> handledEncryptParams = new LinkedHashSet<>();
        Map<String, Object> handledQueryParams = encryptParams(queryParams, toEncrypt, encryptKey, encryptIv,
                handledEncryptParams);
        Object handledBodyParams;
        if (contentType == YopRequestContentType.JSON) {
            String json = toJsonString(bodyParams);
            if (encrypt) {
                // json请求，整体加密，请求体为密文的json字符串
                json = toJsonString(encryptParam(encryptKey, encryptIv, json));
                handledEncryptParams.add(DOLLAR);
            }
            handledBodyParams = json;
        } else {
            handledBodyParams = encryptParams(bodyParams, toEncrypt, encryptKey, encryptIv, handledEncryptParams);
        }

        // 请求头
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(YOP_SDK_LANGS, "java");
        headers.put(YOP_SDK_VERSION, "4.0.0");
        headers.put(YOP_APPKEY, appKey);
        headers.put(YOP_REQUEST_ID, requestId);
        // multipart 的 Content-Type 由 httpclient 自动生成(带boundary)，不参与签名
        if (contentType != YopRequestContentType.MULTIPART_FORM) {
            headers.put(CONTENT_TYPE, contentType.getValue());
        }

        // 加密头：请求参数没有命中加密的情况下也带上加密头，用于响应结果加密
        if (encrypt) {
            headers.put(YOP_ENCRYPT, buildEncryptHeader(Collections.<String>emptySet(), handledEncryptParams,
                    encryptKey, encryptIv, yopCertSerialNo, yopPublicKey));
        }

        // 摘要头
        headers.put(YOP_CONTENT_SM3, calculateContentSm3(httpMethod, contentType, handledBodyParams));

        // 待签名头
        SortedMap<String, String> headersToSign = new TreeMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String name = entry.getKey().trim().toLowerCase();
            if (HEADERS_TO_SIGN.contains(name) && isNotBlank(entry.getValue())) {
                headersToSign.put(name, entry.getValue());
            }
        }
        if (contentType == YopRequestContentType.JSON) {
            // httpclient 会按请求体自动设置 Content-Length，这里只参与签名
            headersToSign.put(CONTENT_LENGTH, String.valueOf(((String) handledBodyParams).getBytes(DEFAULT_ENCODING).length));
        }

        // 签名头
        String authString = buildAuthString(appKey, timestamp, DEFAULT_EXPIRATION_IN_SECONDS);
        String canonicalRequest = buildCanonicalRequest(authString, httpMethod, apiUri, contentType,
                handledQueryParams, headersToSign);
        String signature = encodeUrlSafeBase64(sign(canonicalRequest.getBytes(DEFAULT_ENCODING), isvPrivateKey))
                + DOLLAR + SIGNATURE_DIGEST_SUFFIX;
        headers.put(AUTHORIZATION, buildAuthorizationHeader(authString,
                String.join(SEMICOLON, headersToSign.keySet()), signature));

        SignedRequest signedRequest = new SignedRequest();
        signedRequest.httpMethod = httpMethod;
        signedRequest.contentType = contentType;
        signedRequest.queryParams = handledQueryParams;
        signedRequest.bodyParams = handledBodyParams;
        signedRequest.headers = headers;
        signedRequest.canonicalRequest = canonicalRequest;
        return signedRequest;
    }

    private static Map<String, Object> encryptParams(Map<String, Object> params, Set<String> encryptParams,
                                                     String encryptKey, String encryptIv,
                                                     Set<String> handledEncryptParams) throws Exception {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (encryptParams.contains(key)) {
                if (isFileParam(value)) {
                    // 文件参数，加密文件流
                    FileParam fileParam = toFileParam(value);
                    result.put(key, new FileParam(encryptStream(encryptKey, encryptIv, fileParam.getInputStream()),
                            fileParam.getFileName()));
                } else {
                    result.put(key, encryptParam(encryptKey, encryptIv, value.toString()));
                }
                handledEncryptParams.add(key);
            } else {
                result.put(key, value);
            }
        }
        return result;
    }

    private static Map<String, Object> autoFixParams(Map<String, Object> params) {
        if (null == params || params.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            if (null != entry.getKey() && null != entry.getValue()) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    /**
     * 处理API响应
     *
     * @param requestType   请求类型
     * @param response      HTTP响应
     * @param yopCertSerialNo 平台证书序列号
     * @param yopCertSerialNo 平台证书序列号
     * @param yopPublicKey  平台公钥
     * @param isvPrivateKey 商户私钥(响应加密头中带有加密密钥时用来解密)
     * @param encryptKey    请求时的会话密钥
     * @param encryptIv     请求时的会话IV
     * @return API响应对象
     */
    public static ApiResponse handleResponse(YopRequestType requestType, HttpResponse response,
                                             String yopCertSerialNo, String yopPublicKey, String isvPrivateKey,
                                             String encryptKey, String encryptIv) throws Exception {
        // 1. 获取状态码
        int statusCode = response.getStatusLine().getStatusCode();

        // 2. 获取响应头(忽略大小写)
        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Header header : response.getAllHeaders()) {
            headers.put(header.getName(), header.getValue());
        }
        String signature = headers.get(YOP_SIGN);
        String requestId = headers.get(YOP_REQUEST_ID);
        String signSerialNo = headers.get(YOP_SIGN_SERIAL_NO);
        if (!isNotBlank(signSerialNo)) {
            signSerialNo = headers.get(YOP_SERIAL_NO);
        }

        // 3. 解析响应加密头
        ResponseEncrypt responseEncrypt = parseResponseEncrypt(headers.get(YOP_ENCRYPT), isvPrivateKey,
                encryptKey, encryptIv);
        if (null != responseEncrypt) {
            for (String encryptHeader : responseEncrypt.encryptHeaders) {
                if (headers.containsKey(encryptHeader)) {
                    headers.put(encryptHeader, decryptParam(responseEncrypt.encryptKey, responseEncrypt.encryptIv,
                            headers.get(encryptHeader)));
                }
            }
        }

        // 4. 文件下载响应
        HttpEntity entity = response.getEntity();
        if (requestType == YopRequestType.FILE_DOWNLOAD && isSuccess(statusCode) && isDownloadResponse(response)) {
            return handleFileDownloadResponse(headers, response, requestId, responseEncrypt);
        }

        // 5. 获取响应内容
        String responseContent = null == entity ? EMPTY : EntityUtils.toString(entity, DEFAULT_ENCODING);

        // 6. 验证响应签名（如果有），验签基于密文
        if (isNotBlank(signature)) {
            // 平台证书更换后序列号会变化，需更新平台公钥
            if (isNotBlank(signSerialNo) && !parseToHex(signSerialNo).equalsIgnoreCase(yopCertSerialNo)) {
                throw new SecurityException("响应签名的平台证书序列号与配置不一致, 请更新平台公钥, serialNo:"
                        + signSerialNo + ", requestId:" + requestId);
            }
            if (!verifyResponseSignature(responseContent, signature, yopPublicKey)) {
                throw new SecurityException("响应签名验证失败, requestId:" + requestId);
            }
        }

        // 7. 解析响应内容
        ApiResponse apiResponse = new ApiResponse();
        apiResponse.setStatusCode(statusCode);
        apiResponse.setRequestId(requestId);
        apiResponse.setRawContent(responseContent);

        // 8. 根据状态码处理
        if (isSuccess(statusCode)) {
            // 成功响应
            apiResponse.setSuccess(true);
            apiResponse.setResult(parseSuccessResponse(responseContent, responseEncrypt));
        } else if (isJson(responseContent)) {
            // 业务错误/网关错误
            apiResponse.setSuccess(false);
            apiResponse.setError(parseErrorResponse(responseContent));
        } else {
            // 其他错误
            apiResponse.setSuccess(false);
            ApiError error = new ApiError();
            error.setCode("SYSTEM_ERROR");
            error.setMessage("Unexpected status code: " + statusCode);
            apiResponse.setError(error);
        }
        return apiResponse;
    }

    private static boolean isSuccess(int statusCode) {
        return statusCode / 100 == 2 && statusCode != 204;
    }

    private static boolean isJson(String content) {
        String trimmed = null == content ? EMPTY : content.trim();
        return trimmed.startsWith("{");
    }

    private static ApiResponse handleFileDownloadResponse(Map<String, String> rspHeaders, HttpResponse response,
                                                          String requestId, ResponseEncrypt responseEncrypt) throws Exception {
        ApiResponse apiResponse = new ApiResponse();
        apiResponse.setStatusCode(response.getStatusLine().getStatusCode());
        apiResponse.setRequestId(requestId);
        apiResponse.setSuccess(true);
        InputStream rawContent = response.getEntity().getContent();
        if (null != responseEncrypt) {
            rawContent = decryptStream(responseEncrypt.encryptKey, responseEncrypt.encryptIv, rawContent);
        }
        File tmpFile = saveFile(rawContent, rspHeaders);
        apiResponse.setRawContent(tmpFile.getAbsolutePath());
        apiResponse.setResult(tmpFile);
        return apiResponse;
    }

    /**
     * 保存文件到本地
     *
     * @param content 文件流
     * @param headers 响应头
     * @return File
     */
    public static File saveFile(InputStream content, Map<String, String> headers) {
        InputStream fileContent = content;
        try {
            String filePrefix = "yos-", fileSuffix = ".tmp";
            final String contentDisposition = headers.get(CONTENT_DISPOSITION);
            try {
                String fileName = getFileNameFromHeader(contentDisposition);
                if (isNotBlank(fileName)) {
                    final String[] split = fileName.split("\\.");
                    if (split.length == 2) {
                        if (strLength(split[0]) > 3) {
                            filePrefix = split[0];
                        }
                        if (isNotBlank(split[1])) {
                            fileSuffix = "." + split[1];
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.error("parse Content-Disposition fail, value:{}, ex:", contentDisposition, e);
            }
            File tmpFile = File.createTempFile(filePrefix, fileSuffix);
            long fileSize;
            try (OutputStream output = Files.newOutputStream(tmpFile.toPath())) {
                fileSize = copyStream(fileContent, output);
            }
            LOGGER.info("downloaded file, name:{}, size:{}", tmpFile.getName(), fileSize);
            return tmpFile;
        } catch (Throwable ex) {
            throw new RuntimeException("fail to save file", ex);
        } finally {
            closeQuietly(fileContent);
        }
    }

    private static long copyStream(final InputStream input, final OutputStream output)
            throws IOException {
        long count = 0;
        if (input != null) {
            byte[] buffer = new byte[8192];
            int n;
            while (-1 != (n = input.read(buffer))) {
                output.write(buffer, 0, n);
                count += n;
            }
        }
        return count;
    }

    private static boolean isNotBlank(String str) {
        return null != str && !str.trim().isEmpty();
    }

    private static int strLength(final CharSequence cs) {
        return cs == null ? 0 : cs.length();
    }

    public static void closeQuietly(Closeable closeable) {
        try {
            if (null != closeable) {
                closeable.close();
            }
        } catch (IOException e) {
            LOGGER.warn("close fail", e);
        }
    }

    private static String getFileNameFromHeader(String contentDisposition) {
        if (!isNotBlank(contentDisposition)) {
            return null;
        }

        final String[] parts = contentDisposition.split("filename=");
        if (parts.length == 2) {
            return parts[1].trim().replace("\"", EMPTY);
        }
        return null;
    }

    private static boolean isDownloadResponse(HttpResponse response) {
        return null != response.getEntity() && null != response.getEntity().getContentType() &&
                response.getEntity().getContentType().getValue().startsWith(YOP_HTTP_CONTENT_TYPE_STREAM);
    }

    /**
     * 解析错误响应
     * <p>
     * 须引入第三方包 com.fasterxml.jackson.core:jackson-databind
     *
     * @param content 响应内容
     * @return 错误对象
     */
    private static ApiError parseErrorResponse(String content) throws Exception {
        JsonNode rootNode = OBJECT_MAPPER.readTree(content);

        ApiError error = new ApiError();

        // 提取错误信息
        if (rootNode.has("code")) {
            error.setCode(rootNode.get("code").asText());
        }

        if (rootNode.has("message")) {
            error.setMessage(rootNode.get("message").asText());
        }

        if (rootNode.has("subCode")) {
            error.setSubCode(rootNode.get("subCode").asText());
        }

        if (rootNode.has("subMessage")) {
            error.setSubMessage(rootNode.get("subMessage").asText());
        }

        return error;
    }

    /**
     * 解析成功响应
     * <p>
     * 须引入第三方包 com.fasterxml.jackson.core:jackson-databind
     *
     * @param content         响应内容
     * @param responseEncrypt 响应加密信息，为null时未加密
     * @return 解析后的结果对象
     */
    static Object parseSuccessResponse(String content, ResponseEncrypt responseEncrypt) throws Exception {
        JsonNode rootNode = OBJECT_MAPPER.readTree(content);

        // 获取result节点
        JsonNode resultNode = rootNode.get("result");
        if (resultNode == null) {
            // 没有result节点
            throw new RuntimeException("Unexpected响应字符串：" + content);
        }
        if (null == responseEncrypt || responseEncrypt.encryptParams.isEmpty()) {
            return OBJECT_MAPPER.convertValue(resultNode, Object.class);
        }
        if (responseEncrypt.isTotalEncrypt()) {
            // 整体加密：result 为密文字符串，解密后为json
            String decryptBizData = decryptParam(responseEncrypt.encryptKey, responseEncrypt.encryptIv, resultNode.asText());
            return OBJECT_MAPPER.readValue(decryptBizData, Object.class);
        }
        // 部分加密：按 jsonPath 解密对应字段(仅支持 $.a.b 形式)
        for (String path : responseEncrypt.encryptParams) {
            decryptJsonPath(resultNode, path, responseEncrypt);
        }
        return OBJECT_MAPPER.convertValue(resultNode, Object.class);
    }

    private static void decryptJsonPath(JsonNode root, String path, ResponseEncrypt responseEncrypt) throws Exception {
        if (!path.startsWith("$.")) {
            throw new UnsupportedOperationException("unsupported jsonPath:" + path);
        }
        String[] names = path.substring(2).split("\\.");
        JsonNode parent = root;
        for (int i = 0; i < names.length - 1 && null != parent; i++) {
            parent = parent.get(names[i]);
        }
        String last = names[names.length - 1];
        if (parent instanceof ObjectNode && parent.has(last) && isNotBlank(parent.get(last).asText())) {
            ((ObjectNode) parent).set(last, TextNode.valueOf(decryptParam(responseEncrypt.encryptKey,
                    responseEncrypt.encryptIv, parent.get(last).asText())));
        }
    }

    /**
     * 验证响应签名
     *
     * @param content            响应内容
     * @param signature          响应签名（来自x-yop-sign头）
     * @param publicKeyBase64Str 平台公钥(base64格式)
     * @return 验证结果
     */
    public static boolean verifyResponseSignature(
            String content,
            String signature,
            String publicKeyBase64Str) {

        try {
            // 1. 准备验证数据（移除空白字符）
            String normalizedContent = content.replaceAll("[ \t\n]", EMPTY);
            byte[] contentBytes = normalizedContent.getBytes(DEFAULT_ENCODING);

            // 2. 解析签名，如果签名包含算法标识，分离出来
            String signatureValue = signature;
            if (signature.contains(DOLLAR)) {
                signatureValue = signature.substring(0, signature.indexOf(DOLLAR));
            }

            // 3. 解码签名（兼容URL安全Base64与标准Base64），签名为64字节的 r||s
            byte[] signatureBytes = decodeBase64(signatureValue);

            // 4. 加载公钥并验证签名
            return sm2Verify(contentBytes, signatureBytes, string2PublicKey(publicKeyBase64Str));
        } catch (Exception e) {
            throw new RuntimeException("验证响应签名失败", e);
        }
    }

    /**
     * 构造HttpRequest
     *
     * @param requestUrl    请求URL
     * @param signedRequest 已签名的请求
     * @return HttpUriRequest
     */
    static HttpUriRequest buildHttpRequest(String requestUrl, SignedRequest signedRequest) throws IOException {
        HttpRequestBase request;

        // query参数，注意，此处值需要urlEncode两次(与SDK一致)
        String queryString = encodeParams(signedRequest.queryParams);
        if (isNotBlank(queryString)) {
            requestUrl = requestUrl + "?" + queryString;
        }

        if (signedRequest.httpMethod == YopRequestMethod.POST) {
            HttpPost post = new HttpPost(requestUrl);
            if (signedRequest.contentType == YopRequestContentType.JSON) {
                // application/json格式请求体
                post.setEntity(new ByteArrayEntity(((String) signedRequest.bodyParams).getBytes(DEFAULT_ENCODING)));
            } else if (signedRequest.contentType == YopRequestContentType.MULTIPART_FORM) {
                // multipart/form-data格式请求体
                MultipartEntityBuilder builder = MultipartEntityBuilder.create();
                builder.setMode(HttpMultipartMode.BROWSER_COMPATIBLE);
                for (Map.Entry<String, Object> entry : castToMap(signedRequest.bodyParams).entrySet()) {
                    String name = entry.getKey();
                    Object value = entry.getValue();
                    if (isFileParam(value)) {
                        FileParam file = toFileParam(value);
                        builder.addBinaryBody(name, file.getInputStream(), ContentType.DEFAULT_BINARY, file.getFileName());
                    } else {
                        // 普通字符串参数，注意，此处只urlEncode一次(与签名时的编码方式相同)
                        builder.addTextBody(normalize(name), normalize(value.toString()));
                    }
                }
                post.setEntity(builder.build());
            } else {
                // application/x-www-form-urlencoded格式请求体，注意，此处值需要urlEncode两次(与SDK一致)
                post.setEntity(new StringEntity(encodeParams(castToMap(signedRequest.bodyParams)), DEFAULT_ENCODING));
            }
            request = post;
        } else {
            // GET请求
            request = new HttpGet(requestUrl);
        }

        // 添加请求头
        for (Map.Entry<String, String> entry : signedRequest.headers.entrySet()) {
            request.addHeader(entry.getKey(), entry.getValue());
        }
        return request;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castToMap(Object params) {
        return (Map<String, Object>) params;
    }

    /**
     * 构造 query/form 参数串：name 编码一次，value 编码两次(与 SDK HttpUtils.encodeParameters 一致)
     */
    private static String encodeParams(Map<String, Object> params) throws UnsupportedEncodingException {
        if (null == params || params.isEmpty()) {
            return EMPTY;
        }
        List<String> pairs = new ArrayList<>();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            String encodedValue = URLEncoder.encode(entry.getValue().toString(), DEFAULT_ENCODING);
            pairs.add(URLEncoder.encode(entry.getKey(), DEFAULT_ENCODING) + "="
                    + URLEncoder.encode(encodedValue, DEFAULT_ENCODING));
        }
        return String.join("&", pairs);
    }

    private static byte[] generateRandomKey() throws NoSuchAlgorithmException, NoSuchProviderException {
        //实例化
        KeyGenerator generator = KeyGenerator.getInstance(SM4, BouncyCastleProvider.PROVIDER_NAME);
        //设置密钥长度，SM4算法目前只支持128位（即密钥16字节）
        generator.init(128);
        //生成密钥
        return generator.generateKey().getEncoded();
    }

    private static byte[] generateRandomIv() {
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        return iv;
    }

    /**
     * 构建认证头
     *
     * @param authString    认证字符串
     * @param signedHeaders 已签名的请求头
     * @param signature     签名结果
     * @return 认证头值
     */
    public static String buildAuthorizationHeader(String authString, String signedHeaders, String signature) {
        return DEFAULT_AUTH_PREFIX_SM2 + " " +
                authString + SLASH +
                signedHeaders + SLASH +
                signature;
    }

    /**
     * 构建规范请求串
     */
    private static String buildCanonicalRequest(String authString, YopRequestMethod httpMethod, String apiUri,
                                                YopRequestContentType contentType, Map<String, Object> queryParams,
                                                SortedMap<String, String> headersToSign) {
        return authString + "\n" +
                httpMethod.name() + "\n" +
                getCanonicalURIPath(apiUri) + "\n" +
                buildCanonicalQueryString(httpMethod, contentType, queryParams) + "\n" +
                buildCanonicalHeaders(headersToSign);
    }

    private static String getCanonicalURIPath(String path) {
        if (path == null) {
            return SLASH;
        }
        String normalizedPath = normalize(path).replace("%2F", SLASH);
        return path.startsWith(SLASH) ? normalizedPath : SLASH + normalizedPath;
    }

    /**
     * 构建规范请求头：名称小写，名称与值均做 RFC3986 编码，按字符串排序后用\n连接
     */
    private static String buildCanonicalHeaders(SortedMap<String, String> headersToSign) {
        List<String> canonicalHeaders = new ArrayList<>();
        for (Map.Entry<String, String> entry : headersToSign.entrySet()) {
            canonicalHeaders.add(normalize(entry.getKey().trim().toLowerCase()) + ":" + normalize(entry.getValue().trim()));
        }
        Collections.sort(canonicalHeaders);
        return String.join("\n", canonicalHeaders);
    }

    /**
     * 构建规范查询字符串
     *
     * @param queryParams 请求query参数
     * @return 规范查询字符串
     */
    private static String buildCanonicalQueryString(YopRequestMethod httpMethod,
                                                    YopRequestContentType contentType,
                                                    Map<String, Object> queryParams) {
        // 针对POST请求，且内容类型为form，即application/x-www-form-urlencoded或者multipart/form-data的请求，返回空字符串
        if (httpMethod == YopRequestMethod.POST && contentType != YopRequestContentType.JSON) {
            return EMPTY;
        }
        // 参数编码&排序
        return sortAndEncodeParams(queryParams);
    }

    /**
     * SM2签名(默认ID 1234567812345678)，返回64字节的 r||s
     */
    public static byte[] sign(byte[] data, String isvPrivateKey) {
        try {
            BCECPrivateKey privateKey = string2PrivateKey(isvPrivateKey);
            SM2Signer signer = new SM2Signer();
            signer.init(true, new ParametersWithRandom(toPrivateKeyParameters(privateKey), new SecureRandom()));
            signer.update(data, 0, data.length);
            // der编码后的签名值，解码为 r||s，各32字节
            ASN1Sequence as = ASN1Sequence.getInstance(signer.generateSignature());
            byte[] rBytes = fixToCurveLengthBytes(((ASN1Integer) as.getObjectAt(0)).getValue().toByteArray());
            byte[] sBytes = fixToCurveLengthBytes(((ASN1Integer) as.getObjectAt(1)).getValue().toByteArray());
            byte[] rawSign = new byte[rBytes.length + sBytes.length];
            System.arraycopy(rBytes, 0, rawSign, 0, rBytes.length);
            System.arraycopy(sBytes, 0, rawSign, rBytes.length, sBytes.length);
            return rawSign;
        } catch (Exception e) {
            throw new RuntimeException("SystemError, Sign Fail, ex:", e);
        }
    }

    /**
     * SM2验签(默认ID 1234567812345678)
     *
     * @param rawSign 64字节的 r||s
     */
    private static boolean sm2Verify(byte[] data, byte[] rawSign, BCECPublicKey publicKey) throws IOException {
        if (rawSign.length != CURVE_LEN * 2) {
            return false;
        }
        ASN1EncodableVector v = new ASN1EncodableVector();
        v.add(new ASN1Integer(new BigInteger(1, Arrays.copyOfRange(rawSign, 0, CURVE_LEN))));
        v.add(new ASN1Integer(new BigInteger(1, Arrays.copyOfRange(rawSign, CURVE_LEN, CURVE_LEN * 2))));
        SM2Signer signer = new SM2Signer();
        signer.init(false, toPublicKeyParameters(publicKey));
        signer.update(data, 0, data.length);
        return signer.verifySignature(new DERSequence(v).getEncoded(ASN1Encoding.DER));
    }

    private static final int CURVE_LEN = 32;

    /**
     * 由于大数的补0规则，可能会出现33个字节或不足32字节的情况，要修正回32个字节
     */
    private static byte[] fixToCurveLengthBytes(byte[] src) {
        if (src.length == CURVE_LEN) {
            return src;
        }
        byte[] result = new byte[CURVE_LEN];
        if (src.length > CURVE_LEN) {
            System.arraycopy(src, src.length - result.length, result, 0, result.length);
        } else {
            System.arraycopy(src, 0, result, result.length - src.length, src.length);
        }
        return result;
    }

    private static ECPrivateKeyParameters toPrivateKeyParameters(BCECPrivateKey privateKey) {
        ECParameterSpec spec = privateKey.getParameters();
        return new ECPrivateKeyParameters(privateKey.getD(),
                new ECDomainParameters(spec.getCurve(), spec.getG(), spec.getN(), spec.getH()));
    }

    private static ECPublicKeyParameters toPublicKeyParameters(BCECPublicKey publicKey) {
        ECParameterSpec spec = publicKey.getParameters();
        return new ECPublicKeyParameters(publicKey.getQ(),
                new ECDomainParameters(spec.getCurve(), spec.getG(), spec.getN(), spec.getH()));
    }

    private static BCECPrivateKey string2PrivateKey(String priKey) {
        try {
            return (BCECPrivateKey) KeyFactory.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME).generatePrivate(
                    new PKCS8EncodedKeySpec(decodeBase64(priKey)));
        } catch (Exception e) {
            // 不要把私钥打印到日志
            throw new RuntimeException("ConfigProblem, IsvPrivateKey ParseFail, ex:", e);
        }
    }

    public static BCECPublicKey string2PublicKey(String pubKey) {
        try {
            return (BCECPublicKey) KeyFactory.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME).generatePublic(
                    new X509EncodedKeySpec(decodeBase64(pubKey)));
        } catch (Exception e) {
            throw new RuntimeException("ConfigProblem, YopPublicKey ParseFail, value:" + pubKey + ", ex:", e);
        }
    }

    /**
     * 证书序列号：10进制(长度大于10位)时转为16进制，与 SDK X509CertUtils.parseToHex 一致
     */
    private static String parseToHex(String serialNo) {
        if (!isNotBlank(serialNo) || serialNo.length() <= 10) {
            return serialNo;
        }
        return Long.toHexString(Long.parseLong(serialNo));
    }

    /**
     * 构建认证字符串
     *
     * @param appKey         应用标识
     * @param timestamp      签名时间
     * @param expiredSeconds 过期时间（秒）
     * @return 认证字符串
     */
    public static String buildAuthString(String appKey, Date timestamp, int expiredSeconds) {
        // ISO8601格式时间戳(UTC)
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));

        // 协议版本/应用标识/时间戳/过期时间（秒）
        return DEFAULT_YOP_PROTOCOL_VERSION + SLASH + appKey + SLASH + sdf.format(timestamp) + SLASH + expiredSeconds;
    }

    /**
     * 计算请求摘要头
     */
    private static String calculateContentSm3(YopRequestMethod httpMethod,
                                                 YopRequestContentType contentType,
                                                 Object bodyParams) {
        // 针对GET请求，计算为空字符串
        if (httpMethod == YopRequestMethod.GET) {
            return sm3ToHex(EMPTY);
        }

        // 针对POST-JSON格式请求，计算整个json请求体
        if (contentType == YopRequestContentType.JSON) {
            return sm3ToHex((String) bodyParams);
        }

        // 其他格式请求(form、multipart)，仅计算非文件类参数
        Map<String, Object> nonFileParams = new HashMap<>();
        for (Map.Entry<String, Object> entry : castToMap(bodyParams).entrySet()) {
            if (!isFileParam(entry.getValue())) {
                nonFileParams.put(entry.getKey(), entry.getValue());
            }
        }
        return sm3ToHex(sortAndEncodeParams(nonFileParams));
    }

    /**
     * 参数编码&排序：每个参数编码为 name=value(RFC3986)，再按字符串升序排序，用&连接
     */
    private static String sortAndEncodeParams(Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return EMPTY;
        }

        List<String> queryParts = new ArrayList<>();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            queryParts.add(normalize(entry.getKey()) + "=" + normalize(entry.getValue().toString()));
        }
        Collections.sort(queryParts);
        return String.join("&", queryParts);
    }

    /**
     * RFC3986 编码，除 A-Za-z0-9-._~ 外均编码为大写的%XX(与 SDK HttpUtils.normalize 一致)
     */
    static String normalize(String value) {
        try {
            StringBuilder builder = new StringBuilder();
            for (byte b : value.getBytes(DEFAULT_ENCODING)) {
                int c = b & 0xFF;
                if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                        || c == '-' || c == '.' || c == '_' || c == '~') {
                    builder.append((char) c);
                } else {
                    builder.append(String.format("%%%02X", c));
                }
            }
            return builder.toString();
        } catch (UnsupportedEncodingException e) {
            throw new RuntimeException(e);
        }
    }

    private static boolean isFileParam(Object value) {
        return value instanceof File || value instanceof InputStream || value instanceof FileParam;
    }

    private static FileParam toFileParam(Object value) throws FileNotFoundException {
        if (value instanceof FileParam) {
            return (FileParam) value;
        } else if (value instanceof File) {
            return new FileParam((File) value);
        }
        return new FileParam((InputStream) value);
    }

    /**
     * 转json字符串
     */
    private static String toJsonString(Object bodyParams) {
        try {
            return OBJECT_MAPPER.writeValueAsString(bodyParams);
        } catch (Exception e) {
            throw new RuntimeException("toJsonString fail", e);
        }
    }

    /**
     * 计算sm3并转16进制字符串
     */
    private static String sm3ToHex(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance(DEFAULT_DIGEST_ALG, BouncyCastleProvider.PROVIDER_NAME);
            return encodeHex(md.digest(content.getBytes(DEFAULT_ENCODING)));
        } catch (Exception e) {
            throw new RuntimeException("sm3 fail", e);
        }
    }

    private static final char[] DIGITS = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'};

    private static String encodeHex(byte[] data) {
        int l = data.length;
        char[] out = new char[l << 1];
        int i = 0;

        for (int j = 0; i < l; ++i) {
            out[j++] = DIGITS[(240 & data[i]) >>> 4];
            out[j++] = DIGITS[15 & data[i]];
        }

        return new String(out);
    }

    /**
     * 加密协议头(请求)：
     * <p>
     * yop-encrypt-v1/{服务端证书序列号}/{密钥类型(必填)}_{分组模式(必填)}_{填充算法(必填)}/{加密密钥值(必填)}/{IV}{;}{附加信息}/{客户端支持的大参数加密模式(必填)}/{encryptHeaders}/{encryptParams}
     * <p>
     * SM2 需传平台证书序列号，加密密钥值为SM2(C1C3C2)加密后的会话密钥；加密密钥值、IV、附加信息与 encryptParams 均为 URL安全Base64(无填充)
     */
    public static String buildEncryptHeader(Set<String> encryptHeaders, Set<String> encryptParams,
                                            String encryptKey, String encryptIv,
                                            String yopCertSerialNo, String yopPublicKey) throws Exception {
        if (null == encryptHeaders) {
            encryptHeaders = Collections.emptySet();
        }
        if (null == encryptParams) {
            encryptParams = Collections.emptySet();
        }

        return YOP_ENCRYPT_PROTOCOL + SLASH +
                yopCertSerialNo + SLASH + //平台SM2证书序列号
                SM4_ENCRYPT_ALG.replace(SLASH, UNDER_LINE) + SLASH +
                encodeUrlSafeBase64(sm2Encrypt(decodeBase64(encryptKey), string2PublicKey(yopPublicKey))) + SLASH +
                encodeUrlSafeBase64(decodeBase64(encryptIv)) + SEMICOLON + SM4_AAD + SLASH +
                STREAM + SLASH +
                String.join(SEMICOLON, encryptHeaders) + SLASH +
                encodeUrlSafeBase64(String.join(SEMICOLON, encryptParams).getBytes(DEFAULT_ENCODING));
    }

    /**
     * 响应加密信息
     */
    static class ResponseEncrypt {
        // 会话密钥(Base64)
        String encryptKey;
        // 会话IV(Base64)
        String encryptIv;
        Set<String> encryptHeaders = new HashSet<>();
        Set<String> encryptParams = new HashSet<>();

        boolean isTotalEncrypt() {
            return encryptParams.size() == 1 && encryptParams.contains(DOLLAR);
        }
    }

    /**
     * 解析响应加密头(格式同请求加密头)
     * <p>
     * 加密密钥值不为空时，用商户私钥解密得到响应的会话密钥；为空时沿用请求的会话密钥
     *
     * @return 响应未加密时返回null
     */
    static ResponseEncrypt parseResponseEncrypt(String encryptHeader, String isvPrivateKey,
                                                String requestEncryptKey, String requestEncryptIv) {
        if (!isNotBlank(encryptHeader)) {
            return null;
        }
        String[] items = encryptHeader.split(SLASH, -1);
        if (items.length < 8 || !YOP_ENCRYPT_PROTOCOL.equals(items[0])) {
            throw new IllegalArgumentException("illegal response encrypt header:" + encryptHeader);
        }
        if (isNotBlank(items[2]) && !SM4_ENCRYPT_ALG.equals(items[2].replace(UNDER_LINE, SLASH))) {
            throw new UnsupportedOperationException("unsupported response encrypt alg:" + items[2]);
        }
        ResponseEncrypt result = new ResponseEncrypt();
        result.encryptKey = requestEncryptKey;
        result.encryptIv = requestEncryptIv;
        if (isNotBlank(items[4])) {
            String iv = items[4].split(SEMICOLON, -1)[0];
            if (isNotBlank(iv)) {
                result.encryptIv = iv;
            }
        }
        if (isNotBlank(items[3])) {
            try {
                result.encryptKey = encodeBase64(sm2Decrypt(decodeBase64(items[3]), string2PrivateKey(isvPrivateKey)));
            } catch (Exception e) {
                LOGGER.warn("decrypt response encrypt key fail, use request encrypt key instead, ex:", e);
            }
        }
        if (null == result.encryptKey) {
            throw new IllegalStateException("response encrypted, but no encrypt key found");
        }
        if (isNotBlank(items[6])) {
            result.encryptHeaders.addAll(Arrays.asList(items[6].split(SEMICOLON)));
        }
        if (isNotBlank(items[7])) {
            // 兼容网关未encode场景
            String params = DOLLAR.equals(items[7]) ? DOLLAR : new String(decodeBase64(items[7]), StandardCharsets.UTF_8);
            result.encryptParams.addAll(Arrays.asList(params.split(SEMICOLON)));
        }
        return result;
    }

    /**
     * SM2加密，密文结构为C1C3C2(与 SDK 一致)
     */
    private static byte[] sm2Encrypt(byte[] data, BCECPublicKey publicKey) {
        try {
            SM2Engine engine = new SM2Engine(SM2Engine.Mode.C1C3C2);
            engine.init(true, new ParametersWithRandom(toPublicKeyParameters(publicKey), new SecureRandom()));
            return engine.processBlock(data, 0, data.length);
        } catch (Exception e) {
            throw new RuntimeException("SystemError, Encrypt Fail, cause:" + e.getMessage(), e);
        }
    }

    private static byte[] sm2Decrypt(byte[] data, BCECPrivateKey privateKey) {
        try {
            SM2Engine engine = new SM2Engine(SM2Engine.Mode.C1C3C2);
            engine.init(false, toPrivateKeyParameters(privateKey));
            return engine.processBlock(data, 0, data.length);
        } catch (Exception e) {
            throw new RuntimeException("SystemError, Decrypt Fail, cause:" + e.getMessage(), e);
        }
    }

    static String encryptParam(String sm4Key, String iv, String plain) throws Exception {
        final Cipher cipher = getInitializedCipher(Cipher.ENCRYPT_MODE, sm4Key, iv);
        return encodeUrlSafeBase64(cipher.doFinal(plain.getBytes(DEFAULT_ENCODING)));
    }

    static String decryptParam(String sm4Key, String iv, String encryptContent) throws Exception {
        final Cipher cipher = getInitializedCipher(Cipher.DECRYPT_MODE, sm4Key, iv);
        return new String(cipher.doFinal(decodeBase64(encryptContent)), DEFAULT_ENCODING);
    }

    private static InputStream encryptStream(String sm4Key, String iv, InputStream plainStream) {
        return new CipherInputStream(plainStream, getInitializedCipher(Cipher.ENCRYPT_MODE, sm4Key, iv));
    }

    static InputStream decryptStream(String sm4Key, String iv, InputStream encryptStream) {
        return new CipherInputStream(encryptStream, getInitializedCipher(Cipher.DECRYPT_MODE, sm4Key, iv));
    }

    private static Cipher getInitializedCipher(int mode, String sm4Key, String iv) {
        try {
            Cipher cipher = Cipher.getInstance(SM4_ENCRYPT_ALG, BouncyCastleProvider.PROVIDER_NAME);
            cipher.init(mode, new SecretKeySpec(decodeBase64(sm4Key), SM4), new IvParameterSpec(decodeBase64(iv)));
            return cipher;
        } catch (Throwable throwable) {
            throw new RuntimeException("error happened when initialize cipher", throwable);
        }
    }

    /**
     * Base64 解码，兼容标准Base64与URL安全Base64、有无填充、换行
     */
    public static byte[] decodeBase64(String input) {
        return Base64.getDecoder().decode(input.replaceAll("\\s", EMPTY)
                .replace('-', '+').replace('_', '/'));
    }

    /**
     * Base64 编码(非url安全)
     */
    public static String encodeBase64(byte[] input) {
        return Base64.getEncoder().encodeToString(input);
    }

    /**
     * URL安全Base64编码(无填充)，与 SDK Encodes.encodeUrlSafeBase64 一致
     */
    public static String encodeUrlSafeBase64(byte[] input) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(input);
    }

    public enum YopRequestMethod {
        GET,
        POST
    }

    public enum YopRequestType {
        /**
         * 普通请求，json返回
         */
        WEB,
        /**
         * 文件下载请求，返回文件流
         */
        FILE_DOWNLOAD,

        /**
         * 文件上传请求，返回json
         */
        MULTI_FILE_UPLOAD,
    }

    // 与 SDK 保持一致，不带 charset
    private static final String YOP_HTTP_CONTENT_TYPE_JSON = "application/json";
    private static final String YOP_HTTP_CONTENT_TYPE_FORM = "application/x-www-form-urlencoded";
    private static final String YOP_HTTP_CONTENT_TYPE_MULTIPART_FORM = "multipart/form-data";
    private static final String YOP_HTTP_CONTENT_TYPE_STREAM = "application/octet-stream";

    public enum YopRequestContentType {
        FORM_URL_ENCODE(YOP_HTTP_CONTENT_TYPE_FORM),
        MULTIPART_FORM(YOP_HTTP_CONTENT_TYPE_MULTIPART_FORM),
        JSON(YOP_HTTP_CONTENT_TYPE_JSON);

        private final String value;

        YopRequestContentType(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }
    }

    private static String randomFileName() {
        return UUID.randomUUID() + ".bin";
    }

    public static class FileParam implements Serializable {
        private static final long serialVersionUID = -1L;

        // 文件流
        private final transient InputStream inputStream;

        // 文件名
        private String fileName = randomFileName();

        public FileParam(InputStream inputStream) {
            this.inputStream = inputStream;
        }

        // 本地文件
        public FileParam(File file) throws FileNotFoundException {
            this.inputStream = new FileInputStream(file);
            this.fileName = file.getName();
        }

        // 文件流
        public FileParam(InputStream inputStream, String fileName) {
            this.inputStream = inputStream;
            this.fileName = fileName;
        }

        // 远端文件
        public FileParam(URL url, String fileName) throws IOException {
            this.inputStream = url.openStream();
            this.fileName = fileName;
        }

        public InputStream getInputStream() {
            return inputStream;
        }

        public String getFileName() {
            return fileName;
        }
    }

    public static class ApiResponse implements Serializable {
        private static final long serialVersionUID = -1L;

        private int statusCode;
        private String requestId;
        private Object rawContent;
        private boolean success;
        private Object result;
        private ApiError error;

        public int getStatusCode() {
            return statusCode;
        }

        public void setStatusCode(int statusCode) {
            this.statusCode = statusCode;
        }

        public String getRequestId() {
            return requestId;
        }

        public void setRequestId(String requestId) {
            this.requestId = requestId;
        }

        public Object getRawContent() {
            return rawContent;
        }

        public void setRawContent(Object rawContent) {
            this.rawContent = rawContent;
        }

        public boolean isSuccess() {
            return success;
        }

        public void setSuccess(boolean success) {
            this.success = success;
        }

        public Object getResult() {
            return result;
        }

        public void setResult(Object result) {
            this.result = result;
        }

        public ApiError getError() {
            return error;
        }

        public void setError(ApiError error) {
            this.error = error;
        }

        @Override
        public String toString() {
            return "ApiResponse{" +
                    "statusCode=" + statusCode +
                    ", requestId='" + requestId + '\'' +
                    ", rawContent='" + rawContent + '\'' +
                    ", success=" + success +
                    ", result=" + result +
                    ", error=" + error +
                    '}';
        }
    }

    public static class ApiError implements Serializable {
        private static final long serialVersionUID = -1L;
        private String code;
        private String message;
        private String subCode;
        private String subMessage;

        public ApiError() {
        }

        public ApiError(String code, String message) {
            this.code = code;
            this.message = message;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }

        public String getSubCode() {
            return subCode;
        }

        public void setSubCode(String subCode) {
            this.subCode = subCode;
        }

        public String getSubMessage() {
            return subMessage;
        }

        public void setSubMessage(String subMessage) {
            this.subMessage = subMessage;
        }

        @Override
        public String toString() {
            return "ApiError{code='" + code + "', message='" + message + "', subCode='" + subCode
                    + "', subMessage='" + subMessage + "'}";
        }
    }
}
