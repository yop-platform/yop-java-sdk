/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.example;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * title: RSA回调处理（不依赖 yop-java-sdk，可整类复制使用）<br>
 * description: 回调通知验签 + 通知体解密(数字信封)，与 SDK YopRsaCallbackProtocol、DigitalEnvelopeUtils 一致<br>
 * <p>
 * 通知报文：POST application/x-www-form-urlencoded，参数 customerIdentification(应用标识)、response(数字信封密文)；
 * 也可能为 json 格式，取同名字段即可。
 * <p>
 * 数字信封格式：{RSA加密的随机密钥}${AES加密的数据}$AES$SHA256，均为Base64(URL安全)；
 * 解密后的数据格式：{业务数据}${平台对业务数据的SHA256withRSA签名}
 * <p>
 * 处理成功后，HTTP 响应体返回字符串 SUCCESS。
 * <p>
 * 该类只依赖JDK，无需引入三方包。
 * <p>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2023/10/23
 */
public class YopRsaCallbackExample {

    private static final String UTF_8 = "UTF-8";
    private static final String SEPARATOR = "$";
    private static final String AES_ALG = "AES";
    private static final String RSA = "RSA";
    private static final String DIGEST_ALG = "SHA256";
    private static final String SIGN_ALG = "SHA256withRSA";
    private static final String RSA_ECB_PKCS1PADDING = "RSA/ECB/PKCS1Padding";

    /**
     * 处理成功后返回给易宝的响应体
     */
    public static final String SUCCESS = "SUCCESS";

    public static void main(String[] args) throws Exception {
        // TODO 替换为商户RSA私钥(PKCS8格式，Base64编码)，请妥善保管，切勿提交到代码仓库
        String privateKeyStr = "替换为商户RSA私钥";
        // TODO 替换为易宝平台RSA公钥(X509格式，Base64编码)，沙箱与生产不同
        String publicKeyStr = "替换为易宝平台RSA公钥";
        // TODO 替换为易宝回调请求的原始请求体(form格式)，如果框架已解析参数，直接取 response 参数即可
        String requestBody = "customerIdentification=替换为你的appKey&response=替换为通知密文";
        if (privateKeyStr.startsWith("替换为") || publicKeyStr.startsWith("替换为")) {
            System.out.println("请先替换商户私钥、平台公钥及通知报文再运行示例");
            return;
        }

        Map<String, String> params = parseFormBody(requestBody);
        String appKey = params.get("customerIdentification");
        String bizData = decrypt(params.get("response"), string2PrivateKey(privateKeyStr), string2PublicKey(publicKeyStr));
        System.out.println("appKey:" + appKey + ", bizData:" + bizData);

        // TODO 处理业务，成功后响应 SUCCESS
        System.out.println(SUCCESS);
    }

    /**
     * 解析 application/x-www-form-urlencoded 请求体
     */
    public static Map<String, String> parseFormBody(String body) throws UnsupportedEncodingException {
        Map<String, String> params = new HashMap<>();
        if (null == body || body.isEmpty()) {
            return params;
        }
        for (String pair : body.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                params.put(URLDecoder.decode(pair.substring(0, idx), UTF_8), URLDecoder.decode(pair.substring(idx + 1), UTF_8));
            }
        }
        return params;
    }

    public static PrivateKey string2PrivateKey(String priKey) {
        try {
            return KeyFactory.getInstance(RSA).generatePrivate(
                    new PKCS8EncodedKeySpec(decodeBase64(priKey)));
        } catch (Exception e) {
            // 不要把私钥打印到日志
            throw new RuntimeException("ConfigProblem, IsvPrivateKey ParseFail, ex:", e);
        }
    }

    public static PublicKey string2PublicKey(String pubKey) {
        try {
            return KeyFactory.getInstance(RSA).generatePublic(
                    new X509EncodedKeySpec(decodeBase64(pubKey)));
        } catch (Exception e) {
            throw new RuntimeException("ConfigProblem, YopPublicKey ParseFail, value:" + pubKey + ", ex:", e);
        }
    }

    /**
     * Base64 解码，兼容标准Base64与URL安全Base64、有无填充、换行
     */
    private static byte[] decodeBase64(String input) {
        return Base64.getDecoder().decode(input.replaceAll("\\s", "")
                .replace('-', '+').replace('_', '/'));
    }

    /**
     * 解密通知并验签
     *
     * @param cipherText 通知密文(response 参数)
     * @param privateKey 商户私钥
     * @param publicKey  平台公钥
     * @return 业务数据(json)
     */
    public static String decrypt(String cipherText, PrivateKey privateKey, PublicKey publicKey) throws Exception {
        //分解参数
        String[] args = cipherText.split("\\" + SEPARATOR);
        if (args.length != 4) {
            throw new IllegalArgumentException("source invalid : " + cipherText);
        }
        String encryptedRandomKeyToBase64 = args[0];
        String encryptedDataToBase64 = args[1];
        String symmetricEncryptAlg = args[2];
        String digestAlg = args[3];
        if (!AES_ALG.equals(symmetricEncryptAlg) || !DIGEST_ALG.equals(digestAlg)) {
            throw new IllegalArgumentException("unsupported alg, symmetric:" + symmetricEncryptAlg + ", digest:" + digestAlg);
        }

        //用私钥对随机密钥进行解密
        byte[] decryptedRandomKey = rsaDecrypt(decodeBase64(encryptedRandomKeyToBase64), privateKey);

        //用随机对称密钥，解密得到源数据
        byte[] decryptedData = aesDecrypt(decodeBase64(encryptedDataToBase64), decryptedRandomKey);

        //分解参数：业务数据$签名
        String data = new String(decryptedData, UTF_8);
        int idx = data.lastIndexOf(SEPARATOR);
        if (idx < 0) {
            throw new IllegalArgumentException("decrypted data invalid, no signature found");
        }
        String sourceData = data.substring(0, idx);
        String signToBase64 = data.substring(idx + 1);

        // 验签
        if (!verifySign(sourceData.getBytes(UTF_8), decodeBase64(signToBase64), publicKey)) {
            throw new SecurityException("verify sign fail");
        }

        //返回源数据
        return sourceData;
    }

    private static boolean verifySign(byte[] sourceData, byte[] sign, PublicKey publicKey) {
        try {
            Signature signature = Signature.getInstance(SIGN_ALG);
            signature.initVerify(publicKey);
            signature.update(sourceData);
            return signature.verify(sign);
        } catch (Exception e) {
            throw new RuntimeException("verify sign fail, ex:", e);
        }
    }

    /**
     * aes解密(AES/ECB/PKCS5Padding)
     *
     * @param data 数据
     * @param key  密钥
     */
    private static byte[] aesDecrypt(byte[] data, byte[] key) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
        Key secretKey = new SecretKeySpec(key, AES_ALG);
        cipher.init(Cipher.DECRYPT_MODE, secretKey);
        return cipher.doFinal(data);
    }

    /**
     * rsa解密
     *
     * @param data 数据
     * @param key  密钥
     * @return byte[]
     */
    private static byte[] rsaDecrypt(byte[] data, Key key) {
        try {
            Cipher cipher = Cipher.getInstance(RSA_ECB_PKCS1PADDING);
            cipher.init(Cipher.DECRYPT_MODE, key);
            return cipher.doFinal(data);
        } catch (Exception e) {
            throw new RuntimeException("decrypt fail, ex:", e);
        }
    }

}
