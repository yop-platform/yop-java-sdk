# YOP Open Platform Java SDK (yop-java-sdk)

[![Maven Central](https://img.shields.io/maven-central/v/com.yeepay.yop.sdk/yop-java-sdk.svg)](https://search.maven.org/artifact/com.yeepay.yop.sdk/yop-java-sdk)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

[阅读中文文档](README_zh-CN.md)

**Empowering merchants with secure and efficient access to YeePay's comprehensive services.**

This SDK aims to provide Java developers with a convenient, secure, and reliable toolkit to quickly integrate various API services of the YeePay Open Platform (YOP). Whether you are a first-time user or an experienced developer, this SDK enables you to seamlessly connect with the YeePay payment system.

---

## ✨ Core Advantages

*   **🚀 Rapid Integration**: Clean API design and clear documentation help you integrate payment, account, marketing, and other capabilities within hours.
*   **🛡️ Secure and Reliable**: Built-in comprehensive signature, verification, encryption, and decryption mechanisms, with full support for Chinese national cryptographic algorithms (SM2/SM3/SM4) and international standard encryption algorithms (RSA/AES), ensuring the confidentiality and integrity of transaction data.
*   **🧩 Flexible Extension**: Modular design, supporting multiple HTTP clients (Apache HttpClient, OkHttp), and providing rich interfaces for merchants to customize credential management, hardware security module integration, and other advanced features.
*   **🇨🇳 National Cryptographic Compliance**: Deep integration of Chinese national cryptographic algorithm support, meeting financial security compliance requirements, safeguarding your business.
*   **🌍 International Perspective**: Simultaneous support for international common encryption standards, facilitating global business expansion.
*   **📄 Comprehensive Examples**: Providing rich API call examples and test code, reducing learning costs and accelerating development.

---

## 🏁 Quick Start

### 1. Environment Requirements
*   JDK 8 or higher (verified on JDK 8 / 11 / 17 / 21 / 25)
*   Maven 3.x or Gradle

### 2. Add Dependency

`yop-java-sdk` does not include crypto implementations. Add `yop-java-sdk-crypto-inter` (RSA) and/or `yop-java-sdk-crypto-gm` (SM2) according to your key type.

**Maven Users:**
```xml
<dependency>
  <groupId>com.yeepay.yop.sdk</groupId>
  <artifactId>yop-java-sdk</artifactId>
  <version>5.0.0</version> <!-- Please replace with the latest stable version -->
</dependency>
<!-- International algorithms (RSA) -->
<dependency>
  <groupId>com.yeepay.yop.sdk</groupId>
  <artifactId>yop-java-sdk-crypto-inter</artifactId>
  <version>5.0.0</version>
</dependency>
<!-- Chinese national algorithms (SM2/SM3/SM4) -->
<dependency>
  <groupId>com.yeepay.yop.sdk</groupId>
  <artifactId>yop-java-sdk-crypto-gm</artifactId>
  <version>5.0.0</version>
</dependency>
```

**Gradle Users:**
```groovy
implementation 'com.yeepay.yop.sdk:yop-java-sdk:5.0.0' // Please replace with the latest stable version
implementation 'com.yeepay.yop.sdk:yop-java-sdk-crypto-inter:5.0.0' // RSA
implementation 'com.yeepay.yop.sdk:yop-java-sdk-crypto-gm:5.0.0'    // SM2
```

**Upgrading from 4.x to 5.0.0:** The SDK depends on `bcprov-jdk18on` / `bcpkix-jdk18on` 1.87. If your project (or dependencies such as hutool or iText) still brings in `bcprov-jdk15on` / `bcpkix-jdk15on`, exclude them so that only one BouncyCastle is on the classpath. No business code changes are needed.

### 3. Configure Your Merchant Credentials

By default the SDK reads `config/yop_sdk_config_default.json` from the classpath. For a single application, put a file with that name under `src/main/resources/config/` and fill in `app_key` and `isv_private_key`; everything else falls back to the SDK's built-in defaults.

```json
{
  "app_key": "替换为你的appKey",
  "isv_private_key": [
    {
      "app_key": "替换为你的appKey",
      "store_type": "string",
      "cert_type": "RSA2048",
      "value": "替换为你的RSA私钥(PKCS8格式，Base64编码)"
    }
  ]
  // To use a proxy, add:
  // ,"proxy": { "host": "proxy-host", "port": 8080 }
}
```

Notes:

*   `isv_private_key` is an array, so RSA and SM2 keys can be configured together. `store_type` is `string` for key text (`file_p12` for a p12 file, which also needs `password`); `cert_type` is `RSA2048` or `SM2`. All three fields are required, otherwise the private key fails to load.
*   `//` comments are allowed in the file.
*   Endpoints, timeouts and circuit breaking usually need no configuration. Built-in defaults: `preferred_server_roots` for normal APIs are `https://openapi-a.yeepay.com/yop-center` and `https://openapi-h.yeepay.com/yop-center`; `yos_server_root` for file upload/download is `https://yos.yeepay.com/yop-center`; connect timeout 3000 ms, read timeout 30000 ms. Only write the fields you really need to override; see the appendix of the [official guide](https://open.yeepay.com/docs-v3/platform/201.md) for all options.

**Custom configuration file path:** specify it with the JVM argument `-Dyop.sdk.config.file`:
*   **Mac/Linux:** `-Dyop.sdk.config.file=file:///path/to/yop_sdk_config_yours.json`
*   **Windows:** `-Dyop.sdk.config.file=file:///D:/path/to/yop_sdk_config_yours.json`

**Multiple applications:** implement `YopCredentialsProvider` (or extend `YopFixedCredentialsProvider`) to load keys by appKey from a database or elsewhere, and call `YopCredentialsProviderRegistry.registerProvider(...)` once before building the client.

### 4. Make API Calls

`YopClient` is thread-safe. Create it once and reuse it; do not build a new client for every request.

```java
import com.yeepay.yop.sdk.exception.YopClientException;
import com.yeepay.yop.sdk.exception.YopTracedException;
import com.yeepay.yop.sdk.model.yos.YosDownloadInputStream;
import com.yeepay.yop.sdk.model.yos.YosDownloadResponse;
import com.yeepay.yop.sdk.service.common.YopClient;
import com.yeepay.yop.sdk.service.common.YopClientBuilder;
import com.yeepay.yop.sdk.service.common.request.YopRequest;
import com.yeepay.yop.sdk.service.common.response.YopResponse;
import com.yeepay.yop.sdk.service.common.response.YosUploadResponse;
import com.yeepay.yop.sdk.utils.JsonUtils;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

public class YopApiDemo {

    // Thread-safe; reuse a single instance
    private static final YopClient YOP_CLIENT = YopClientBuilder.builder().build();

    private static final String APP_KEY = "替换为你的appKey";

    public static void main(String[] args) throws Exception {
        // 1. GET request with form parameters
        YopRequest getRequest = new YopRequest("/rest/v1.0/trade/order/query", "GET");
        getRequest.getRequestConfig().setAppKey(APP_KEY); // falls back to app_key in the config file
        getRequest.addParameter("parentMerchantNo", "替换为你的商户编号");
        getRequest.addParameter("merchantNo", "替换为你的商户编号");
        getRequest.addParameter("orderId", "替换为你的商户订单号");
        call(getRequest);

        // 2. POST form request; use addEncryptParameter for sensitive fields
        YopRequest formRequest = new YopRequest("替换为接口地址，如/rest/v1.0/xxx", "POST");
        formRequest.getRequestConfig().setAppKey(APP_KEY);
        formRequest.addParameter("orderId", "替换为你的商户订单号");
        formRequest.addEncryptParameter("bankCardNo", "替换为敏感字段值");
        call(formRequest);

        // 3. POST json request (setContent sends json; use setEncryptContent to encrypt the whole body)
        YopRequest jsonRequest = new YopRequest("替换为接口地址，如/rest/v1.0/xxx", "POST");
        jsonRequest.getRequestConfig().setAppKey(APP_KEY);
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", "替换为你的商户订单号");
        jsonRequest.setContent(JsonUtils.toJsonString(body));
        call(jsonRequest);

        // 4. File upload: File keeps its name; for InputStream pass an extension or it is detected from the file header
        YopRequest uploadRequest = new YopRequest("替换为上传接口地址，如/yos/v1.0/xxx", "POST");
        uploadRequest.getRequestConfig().setAppKey(APP_KEY);
        uploadRequest.addMutiPartFile("merQual", new File("替换为本地文件路径"));
        YosUploadResponse uploadResponse = YOP_CLIENT.upload(uploadRequest);
        System.out.println("upload result: " + uploadResponse.getStringResult());

        // 5. File download: always close the stream to avoid connection leaks
        YopRequest downloadRequest = new YopRequest("替换为下载接口地址，如/yos/v1.0/xxx", "GET");
        downloadRequest.getRequestConfig().setAppKey(APP_KEY);
        downloadRequest.addParameter("fileName", "替换为文件名");
        YosDownloadResponse downloadResponse = YOP_CLIENT.download(downloadRequest);
        try (YosDownloadInputStream in = downloadResponse.getResult()) {
            Files.copy(in, Paths.get("替换为本地保存路径"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void call(YopRequest request) {
        try {
            YopResponse response = YOP_CLIENT.request(request);
            // The result of non-download APIs is parsed into a Map; getStringResult() returns the raw JSON
            System.out.println("requestId=" + response.getMetadata().getYopRequestId()
                    + ", result=" + response.getStringResult());
        } catch (YopClientException e) {
            // Gateway business errors, parameter errors, etc.; for payment APIs query the order before retrying
            System.err.println("call failed: " + e.getMessage());
        } catch (RuntimeException e) {
            // Since 5.0.0 error code and request id can be read uniformly
            YopTracedException traced = YopTracedException.find(e);
            System.err.println("call error, errorCode=" + (traced == null ? null : traced.getErrorCode())
                    + ", requestId=" + (traced == null ? null : traced.getRequestId()));
        }
    }
}
```

**Notes:**
*   The API paths and parameters above are only illustrative; follow the [YOP API documentation](https://open.yeepay.com/docs-v2).
*   The signature algorithm is chosen from the configured private key, so `setSecurityReq` is usually unnecessary.
*   To skip the config file, set the key on the request: `request.getRequestConfig().setCredentials(new YopPKICredentials(appKey, new PKICredentialsItem(privateKey, CertTypeEnum.RSA2048)))`.
*   For a complete integration over plain HTTP without the SDK, see `YopRsaEncryptExample` (RSA) and `YopSM2EncryptExample` (SM2) in `yop-java-sdk-test`. They cover GET/POST form, POST json, upload, download, sensitive-field encryption, response signature verification and decryption.

---

## 📖 In-Depth Understanding

### SDK Modular Overview

This SDK is built with Maven and has been carefully designed with a modular structure to meet the customization needs of different merchants:

*   **`yop-java-sdk` (Core Integration Package - Recommended)**
    *   **Functionality**: Merchant's preferred dependency. Integrates Apache HttpClient as the HTTP communication component by default, with built-in encryption, decryption, signing, and verification core security features.
    *   **Applicable**: General integration needs of most merchants.
    *   **Note**: Equivalent to `yop-java-sdk-apache`.

*   **`yop-java-sdk-apache` (Apache HttpClient Communication Module)**
    *   **Functionality**: Integrates Apache HttpClient as the HTTP communication component, with built-in encryption, decryption, signing, and verification core security features.
    *   **Applicable**: General integration needs of most merchants.

*   **`yop-java-sdk-okhttp` (OkHttp Communication Module)**
    *   **Functionality**: Provides HTTP communication implementation based on OkHttp.
    *   **Applicable**: Merchants with specific HTTP client preferences or projects that already extensively use OkHttp.

*   **`yop-java-sdk-base` (Basic Functionality Module)**
    *   **Functionality**: Encapsulates request objects (`YopRequest`), configuration (`YopRequestConfig`), and other non-encryption related core classes, abstracts message assembly and parsing logic, and provides basic utility classes.
    *   **Applicable**: Merchants who need deep customization of credential storage, encryptors, signers, and other advanced features.

*   **Cryptography-related Modules**:
    *   `yop-java-sdk-crypto-api`: Defines basic interfaces for encryptors, signers, and other cryptographic operations.
    *   `yop-java-sdk-crypto-gm-base`: Provides utility classes related to Chinese national cryptographic algorithms, simplifying development work when integrating with hardware security modules.
    *   `yop-java-sdk-crypto-gm`: Provides software implementation of Chinese national cryptographic algorithms (SM2/SM3/SM4), which can serve as a reference when integrating with hardware security modules.
    *   `yop-java-sdk-crypto-inter`: Provides software implementation of international common encryption algorithms (RSA/AES, etc.), mainly for overseas businesses or merchants with specific needs.

*   **`yop-java-sdk-test` (Testing and Example Module)**
    *   **Functionality**: Contains SDK's own functionality and performance test code, and more importantly, provides a large number of API call examples that merchants can reference.
    *   **Strong Recommendation**: Carefully review the example code in this module during integration.

### Multi-Merchant (Platform Merchant, Service Provider) Configuration Solution

For platform-type merchants who need to manage credentials for multiple downstream merchants, the SDK supports dynamically loading different merchants' `appKey` and private keys through custom credential providers (`YopCredentialsProvider`). You can extend `YopCachedCredentialsProvider` or `YopFixedCredentialsProvider` to implement your logic.

---

## 🛠️ Advanced Features and Customization

*   **Hardware Security Module (HSM) Integration**: The SDK design fully considers integration with hardware security modules. You can implement `com.yeepay.yop.sdk.security.encrypt.YopEncryptor` (encryption) and `com.yeepay.yop.sdk.auth.signer.process.YopSignProcessor` (signing), register them with `YopEncryptorFactory.registerEncryptor` and `YopSignProcessorFactory.registerSignProcessor`, and delegate encryption and signing to your HSM device. For detailed guidance, please refer to the official documentation: [SDK-based HSM Integration](https://open.yeepay.com/docs/open/platform-doc/sdk_guide-sm/encryptor-support).

*   **Custom HTTP Client**: If the default Apache HttpClient or optional OkHttp client does not meet your specific needs (e.g., requiring more detailed connection pool management, proxy configuration, etc.), you can implement the `com.yeepay.yop.sdk.http.YopHttpClient` interface and configure the SDK to use your custom implementation.

---

## 📚 Developer Resources

*   **Official Java SDK (RSA) Usage Guide**: [https://open.yeepay.com/docs/platform/sdk_guide/java-sdk-guide](https://open.yeepay.com/docs/platform/sdk_guide/java-sdk-guide)
*   **API Interface List and Documentation**: [https://open.yeepay.com/docs-v2](https://open.yeepay.com/docs/api-list)
*   **HSM Integration Guide**: [https://open.yeepay.com/docs/open/platform-doc/sdk_guide-sm/encryptor-support](https://open.yeepay.com/docs/open/platform-doc/sdk_guide-sm/encryptor-support)

---

## 📜 License

[![FOSSA Status](https://app.fossa.com/api/projects/git%2Bgithub.com%2Fyop-platform%2Fyop-java-sdk.svg?type=large)](https://app.fossa.com/projects/git%2Bgithub.com%2Fyop-platform%2Fyop-java-sdk?ref=badge_large)

This SDK follows the [Apache License 2.0](LICENSE) open source license agreement.

---

We are committed to providing an excellent developer experience. If you encounter any issues or have any suggestions during use, please feel free to contact us through official channels.
