package com.yeepay.yop.sdk.example;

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

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.SecureRandom;
import java.security.Security;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;


/**
 * title: Sm2回调处理（不依赖 yop-java-sdk，可整类复制使用）<br>
 * description: 回调验签 + 通知体解密 + 应答签名，与 SDK YopSm2CallbackProtocol、YopCallbackEngine 一致<br>
 * <p>
 * 易宝发起的回调为 HTTP POST(application/json)，关键请求头：
 * Authorization: YOP-SM2-SM3 yop-auth-v3/{appKey}/{时间}/{有效期}/{签名头}/{签名}$SM3
 * x-yop-sign-serial-no: 平台SM2证书序列号
 * x-yop-encrypt: yop-encrypt-v1/{序列号}/SM4_CBC_PKCS5Padding/{SM2加密的会话密钥}/{iv};{aad}/stream/{加密头}/{加密参数}
 * 请求体：SM4加密后的业务数据(Base64)，为json字符串(两侧有双引号)
 * <p>
 * 该类只依赖以下三方包（复制本类时引入即可）：
 * 1. org.bouncycastle:bcprov-jdk18on 1.78以上(JDK8及以上；老项目可用 bcprov-jdk15on，版本须1.62以上)
 * <p>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2023/10/23
 */
public class YopSm2CallbackExample {

    // 初始化国密算法类库
    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private static final String UTF_8 = "UTF-8";
    private static final String LF = "\n";
    private static final String SPACE = " ";
    private static final String SLASH = "/";
    private static final String SEMICOLON = ";";
    private static final String COLON = ":";
    private static final String DOLLAR = "$";
    private static final String EMPTY = "";
    private static final String AUTH_PREFIX_SM2 = "YOP-SM2-SM3";
    private static final String YOP_ENCRYPT_PROTOCOL = "yop-encrypt-v1";
    private static final String ENCRYPT_ALG = "SM4/CBC/PKCS5Padding";
    private static final String CONTENT_LENGTH = "content-length";

    /**
     * 处理成功后返回给易宝的响应体(application/json)
     */
    public static final String SUCCESS_BODY = "{\"result\":\"SUCCESS\"}";

    public static void main(String[] args) throws Exception {
        // TODO 替换为商户SM2私钥(PKCS8格式，Base64编码)，请妥善保管，切勿提交到代码仓库
        String isvPrivateKey = "替换为商户SM2私钥";
        // TODO <平台SM2证书序列号(16进制), 平台SM2公钥(X509格式，Base64编码)>，平台证书更换后序列号会变，可配置多个
        Map<String, BCECPublicKey> yopPublicKeys = new HashMap<>();
        // yopPublicKeys.put("替换为平台证书序列号", string2PublicKey("替换为平台SM2公钥"));
        if (isvPrivateKey.startsWith("替换为") || yopPublicKeys.isEmpty()) {
            System.out.println("请先替换商户私钥、平台公钥，并从易宝回调请求中取出请求头、请求体再运行示例");
            return;
        }

        // TODO 从易宝发起的http请求中解析以下内容
        // 注意：请求路径为商户提供的回调地址的path部分(不含域名、query)，
        // 举例说明：假如回调地址为"https://callback.test/payNotify"，则httpPath为"/payNotify"
        // 举例说明：假如回调地址为"https://callback.test"，则httpPath为"/"
        String httpMethod = "POST";
        String httpPath = "/yop-callback/notify";
        // 回调地址上的query参数，没有则为空
        Map<String, String> queryParams = Collections.emptyMap();
        // 请求头(名称忽略大小写)，至少包含 Authorization、x-yop-sign-serial-no、x-yop-encrypt、
        // 以及 Authorization 里签名头列出的头(如 content-length、content-type、x-yop-content-sm3、x-yop-request-id)
        Map<String, String> headers = new HashMap<>();
        // 原始请求体：两侧的双引号要保留，代表json字符串
        String body = "\"通知密文\"";

        // 验签 & 解密
        String bizContent = handleCallback(httpMethod, httpPath, queryParams, headers, body,
                yopPublicKeys, string2PrivateKey(isvPrivateKey));
        System.out.println("解密结果：" + bizContent);

        // TODO 处理业务，成功后按以下方式应答
        Map<String, String> respHeaders = buildResponseHeaders(SUCCESS_BODY, string2PrivateKey(isvPrivateKey));
        // HttpServletResponse resp;
        // respHeaders.forEach(resp::addHeader);
        // resp.setContentType("application/json");
        // resp.getOutputStream().write(SUCCESS_BODY.getBytes(UTF_8));
        System.out.println("应答头：" + respHeaders + ", 应答体：" + SUCCESS_BODY);
    }

    /**
     * 处理易宝回调：先验签，再解密
     *
     * @param httpMethod    请求方法(一般为POST)
     * @param httpPath      回调地址的path部分
     * @param queryParams   回调地址上的query参数
     * @param headers       请求头
     * @param body          原始请求体
     * @param yopPublicKeys 平台公钥<证书序列号(16进制), 公钥>
     * @param isvPrivateKey 商户私钥
     * @return 业务数据(json)
     * @throws SecurityException 验签失败
     */
    public static String handleCallback(String httpMethod, String httpPath, Map<String, String> queryParams,
                                        Map<String, String> headers, String body,
                                        Map<String, BCECPublicKey> yopPublicKeys,
                                        BCECPrivateKey isvPrivateKey) throws Exception {
        Map<String, String> canonicalHeaders = new HashMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            canonicalHeaders.put(entry.getKey().trim().toLowerCase(), entry.getValue());
        }
        if (!verifySign(httpMethod, httpPath, queryParams, canonicalHeaders, body, yopPublicKeys)) {
            throw new SecurityException("verify callback sign fail, requestId:" + canonicalHeaders.get("x-yop-request-id"));
        }
        return decryptBizContent(canonicalHeaders.get("x-yop-encrypt"), body, isvPrivateKey);
    }

    /**
     * 回调验签
     *
     * @param canonicalHeaders 请求头(名称已转小写)
     */
    public static boolean verifySign(String httpMethod, String httpPath, Map<String, String> queryParams,
                                     Map<String, String> canonicalHeaders, String body,
                                     Map<String, BCECPublicKey> yopPublicKeys) throws Exception {
        // 解析认证头：{协议前缀} {协议版本}/{appKey}/{时间}/{有效期}/{签名头}/{签名}${摘要算法}
        String authorization = canonicalHeaders.get("authorization");
        if (null == authorization || !authorization.startsWith(AUTH_PREFIX_SM2 + SPACE)) {
            throw new IllegalArgumentException("unsupported authorization:" + authorization);
        }
        String[] authorizationHeaders = authorization.substring(AUTH_PREFIX_SM2.length() + 1).trim().split(SLASH);
        if (authorizationHeaders.length != 6) {
            throw new IllegalArgumentException("illegal authorization:" + authorization);
        }
        String authString = authorizationHeaders[0] + SLASH + authorizationHeaders[1] + SLASH
                + authorizationHeaders[2] + SLASH + Long.parseLong(authorizationHeaders[3]);
        String signedHeaders = authorizationHeaders[4].toLowerCase();
        String signature = authorizationHeaders[5].split("\\" + DOLLAR)[0];

        // 平台证书序列号，十进制时转为16进制
        String platformSerialNo = canonicalHeaders.get("x-yop-sign-serial-no");
        if (isBlank(platformSerialNo)) {
            platformSerialNo = canonicalHeaders.get("x-yop-serial-no");
        }
        BCECPublicKey yopPublicKey = yopPublicKeys.get(parseToHex(platformSerialNo));
        if (null == yopPublicKey) {
            throw new IllegalStateException("平台公钥未配置, serialNo:" + platformSerialNo);
        }

        // 构造待认证字符串
        String contentType = canonicalHeaders.get("content-type");
        String canonicalReqString = authString + LF
                + httpMethod.toUpperCase() + LF
                + getCanonicalURIPath(httpPath) + LF
                + getCanonicalQueryString(httpMethod, contentType, queryParams) + LF
                + getCanonicalHeaders(signedHeaders, canonicalHeaders, body);

        // 验证签名
        return sm2Verify(canonicalReqString.getBytes(UTF_8), decodeBase64(signature), yopPublicKey);
    }

    /**
     * 解密通知体
     *
     * @param yopEncrypt    请求头 x-yop-encrypt
     * @param body          原始请求体
     * @param isvPrivateKey 商户私钥
     * @return 业务数据
     */
    public static String decryptBizContent(String yopEncrypt, String body, BCECPrivateKey isvPrivateKey) throws Exception {
        String[] items = null == yopEncrypt ? new String[0] : yopEncrypt.split(SLASH, -1);
        if (items.length < 8 || !YOP_ENCRYPT_PROTOCOL.equals(items[0]) || isBlank(items[3])) {
            throw new IllegalArgumentException("illegal x-yop-encrypt:" + yopEncrypt);
        }
        String alg = items[2].replace("_", SLASH);
        if (!ENCRYPT_ALG.equals(alg)) {
            throw new UnsupportedOperationException("unsupported encrypt alg:" + alg);
        }
        String iv = isBlank(items[4]) ? null : items[4].split(SEMICOLON, -1)[0];
        if (isBlank(iv)) {
            throw new IllegalArgumentException("iv not found in x-yop-encrypt:" + yopEncrypt);
        }

        // 用商户私钥解密会话密钥
        byte[] secretKey = sm2Decrypt(decodeBase64(items[3]), isvPrivateKey);

        // 解密业务参数，请求体为json字符串，去掉两侧双引号
        if (isBlank(body)) {
            return EMPTY;
        }
        String cipherText = body.trim();
        if (cipherText.length() >= 2 && cipherText.startsWith("\"") && cipherText.endsWith("\"")) {
            cipherText = cipherText.substring(1, cipherText.length() - 1);
        }
        Cipher cipher = Cipher.getInstance(ENCRYPT_ALG, BouncyCastleProvider.PROVIDER_NAME);
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(secretKey, "SM4"), new IvParameterSpec(decodeBase64(iv)));
        return new String(cipher.doFinal(decodeBase64(cipherText)), UTF_8);
    }

    /**
     * 构造应答签名头：对应答体(去除空白字符)做SM2签名，URL安全Base64
     *
     * @param respBody      应答体，如 {"result":"SUCCESS"}
     * @param isvPrivateKey 商户私钥
     * @return 应答头
     */
    public static Map<String, String> buildResponseHeaders(String respBody, BCECPrivateKey isvPrivateKey) throws Exception {
        Map<String, String> respHeaders = new HashMap<>();
        byte[] signData = respBody.replaceAll("[ \t\n]", EMPTY).getBytes(UTF_8);
        respHeaders.put("x-yop-sign", encodeUrlSafeBase64(sm2Sign(signData, isvPrivateKey)));
        // 注意：使用CFCA证书的商户，还需添加 x-yop-sign-serial-no 头，值为商户证书序列号
        return respHeaders;
    }

    /**
     * 规范查询串：POST 且为 form/multipart 时为空，否则为排序后的 query 参数
     */
    private static String getCanonicalQueryString(String httpMethod, String contentType, Map<String, String> queryParams) {
        boolean isForm = null != contentType && (contentType.startsWith("application/x-www-form-urlencoded")
                || contentType.startsWith("multipart/form-data"));
        if ("POST".equalsIgnoreCase(httpMethod) && isForm) {
            return EMPTY;
        }
        if (null == queryParams || queryParams.isEmpty()) {
            return EMPTY;
        }
        List<String> parameterStrings = new ArrayList<>();
        for (Map.Entry<String, String> entry : queryParams.entrySet()) {
            parameterStrings.add(normalize(entry.getKey()) + '=' + normalize(null == entry.getValue() ? EMPTY : entry.getValue()));
        }
        Collections.sort(parameterStrings);
        return String.join("&", parameterStrings);
    }

    /**
     * 规范请求头：按 Authorization 中列出的签名头取值；content-length 缺失时按请求体计算
     */
    private static String getCanonicalHeaders(String signedHeaders, Map<String, String> canonicalHeaders, String body)
            throws UnsupportedEncodingException {
        Set<String> headerNames = new HashSet<>(Arrays.asList(signedHeaders.split(SEMICOLON)));
        List<String> kvs = new ArrayList<>();
        for (String key : headerNames) {
            final String canonicalKey = key.trim().toLowerCase();
            String value = canonicalHeaders.get(canonicalKey);
            if (isBlank(value)) {
                if (CONTENT_LENGTH.equals(canonicalKey)) {
                    value = null == body ? EMPTY : String.valueOf(body.getBytes(UTF_8).length);
                } else {
                    continue;
                }
            }
            kvs.add(normalize(canonicalKey) + COLON + normalize(value.trim()));
        }
        Collections.sort(kvs);
        return String.join(LF, kvs);
    }

    private static String getCanonicalURIPath(String path) {
        if (path == null) {
            return SLASH;
        }
        String normalizedPath = normalize(path).replace("%2F", SLASH);
        return path.startsWith(SLASH) ? normalizedPath : SLASH + normalizedPath;
    }

    /**
     * RFC3986 编码，除 A-Za-z0-9-._~ 外均编码为大写的%XX(与 SDK HttpUtils.normalize 一致)
     */
    private static String normalize(String value) {
        try {
            StringBuilder builder = new StringBuilder();
            for (byte b : value.getBytes(UTF_8)) {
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

    private static final int CURVE_LEN = 32;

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
        ECParameterSpec spec = publicKey.getParameters();
        SM2Signer signer = new SM2Signer();
        signer.init(false, new ECPublicKeyParameters(publicKey.getQ(),
                new ECDomainParameters(spec.getCurve(), spec.getG(), spec.getN(), spec.getH())));
        signer.update(data, 0, data.length);
        return signer.verifySignature(new DERSequence(v).getEncoded(ASN1Encoding.DER));
    }

    /**
     * SM2签名(默认ID 1234567812345678)，返回64字节的 r||s
     */
    private static byte[] sm2Sign(byte[] data, BCECPrivateKey privateKey) throws Exception {
        ECParameterSpec spec = privateKey.getParameters();
        SM2Signer signer = new SM2Signer();
        signer.init(true, new ParametersWithRandom(new ECPrivateKeyParameters(privateKey.getD(),
                new ECDomainParameters(spec.getCurve(), spec.getG(), spec.getN(), spec.getH())), new SecureRandom()));
        signer.update(data, 0, data.length);
        ASN1Sequence as = ASN1Sequence.getInstance(signer.generateSignature());
        byte[] rBytes = fixToCurveLengthBytes(((ASN1Integer) as.getObjectAt(0)).getValue().toByteArray());
        byte[] sBytes = fixToCurveLengthBytes(((ASN1Integer) as.getObjectAt(1)).getValue().toByteArray());
        byte[] rawSign = new byte[CURVE_LEN * 2];
        System.arraycopy(rBytes, 0, rawSign, 0, CURVE_LEN);
        System.arraycopy(sBytes, 0, rawSign, CURVE_LEN, CURVE_LEN);
        return rawSign;
    }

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

    /**
     * SM2解密，密文结构为C1C3C2
     */
    private static byte[] sm2Decrypt(byte[] data, BCECPrivateKey privateKey) {
        try {
            ECParameterSpec spec = privateKey.getParameters();
            SM2Engine engine = new SM2Engine(SM2Engine.Mode.C1C3C2);
            engine.init(false, new ECPrivateKeyParameters(privateKey.getD(),
                    new ECDomainParameters(spec.getCurve(), spec.getG(), spec.getN(), spec.getH())));
            return engine.processBlock(data, 0, data.length);
        } catch (Exception e) {
            throw new RuntimeException("error when decrypt work credential, ", e);
        }
    }

    /**
     * 证书序列号：10进制(长度大于10位)时转为16进制，与 SDK X509CertUtils.parseToHex 一致
     */
    private static String parseToHex(String serialNo) {
        if (isBlank(serialNo) || serialNo.length() <= 10) {
            return serialNo;
        }
        return Long.toHexString(Long.parseLong(serialNo));
    }

    private static boolean isBlank(String str) {
        return null == str || str.trim().isEmpty();
    }

    /**
     * Base64 解码，兼容标准Base64与URL安全Base64、有无填充、换行
     */
    private static byte[] decodeBase64(String input) {
        return Base64.getDecoder().decode(input.replaceAll("\\s", EMPTY)
                .replace('-', '+').replace('_', '/'));
    }

    private static String encodeUrlSafeBase64(byte[] input) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(input);
    }

    public static BCECPrivateKey string2PrivateKey(String priKey) {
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

}
