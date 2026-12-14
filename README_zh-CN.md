# 易宝开放平台 Java SDK (yop-java-sdk)

[![Maven Central](https://img.shields.io/maven-central/v/com.yeepay.yop.sdk/yop-java-sdk.svg)](https://search.maven.org/artifact/com.yeepay.yop.sdk/yop-java-sdk)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

[Read this document in English](README.md)

**赋能商户，安全高效接入易宝支付全方位服务。**

本 SDK 旨在为 Java 开发者提供一套便捷、安全、可靠的工具集，以快速集成易宝开放平台（YOP）的各项 API 服务。无论您是初次接触还是资深开发者，都能通过本 SDK 轻松实现与易宝支付系统的无缝对接。

---

## ✨ 核心优势

*   **🚀 快速集成**: 简洁的 API 设计与清晰的文档指引，助您数小时内完成支付、账户、营销等多种能力的集成。
*   **🛡️ 安全可靠**: 内置完善的签名、验签、加密、解密机制，全面支持国密算法（SM2/SM3/SM4）与国际标准加密算法（RSA/AES），保障交易数据的机密性与完整性。
*   **🧩 灵活扩展**: 模块化设计，支持多种 HTTP 客户端（Apache HttpClient, OkHttp），并提供丰富的接口供商户自定义凭证管理、加密机对接等高级功能。
*   **🇨🇳 国密合规**: 深度集成国密算法支持，满足金融安全合规要求，为您的业务保驾护航。
*   **🌍 国际视野**: 同时支持国际通用的加密标准，助力业务全球化拓展。
*   **📄 详尽示例**: 提供丰富的调用示例与测试代码，降低学习成本，加速开发进程。

---

## 🏁 快速上手

### 1. 环境要求
*   JDK 8 或更高版本（已验证 JDK 8 / 11 / 17 / 21 / 25）
*   Maven 3.x 或 Gradle

### 2. 添加依赖

`yop-java-sdk` 本身不带加解密实现，请按密钥类型再引入 `yop-java-sdk-crypto-inter`（RSA）或 `yop-java-sdk-crypto-gm`（SM2），两种都用就都引入。

**Maven 用户:**
```xml
<dependency>
  <groupId>com.yeepay.yop.sdk</groupId>
  <artifactId>yop-java-sdk</artifactId>
  <version>5.0.0</version> <!-- 请替换为最新的稳定版本 -->
</dependency>
<!-- 国际算法(RSA) -->
<dependency>
  <groupId>com.yeepay.yop.sdk</groupId>
  <artifactId>yop-java-sdk-crypto-inter</artifactId>
  <version>5.0.0</version>
</dependency>
<!-- 国密算法(SM2/SM3/SM4) -->
<dependency>
  <groupId>com.yeepay.yop.sdk</groupId>
  <artifactId>yop-java-sdk-crypto-gm</artifactId>
  <version>5.0.0</version>
</dependency>
```

**Gradle 用户:**
```groovy
implementation 'com.yeepay.yop.sdk:yop-java-sdk:5.0.0' // 请替换为最新的稳定版本
implementation 'com.yeepay.yop.sdk:yop-java-sdk-crypto-inter:5.0.0' // RSA
implementation 'com.yeepay.yop.sdk:yop-java-sdk-crypto-gm:5.0.0'    // SM2
```

**从 4.x 升级到 5.0.0：** SDK 依赖 `bcprov-jdk18on` / `bcpkix-jdk18on` 1.87。如果工程里（或 hutool、iText 等依赖）还带着 `bcprov-jdk15on` / `bcpkix-jdk15on`，请排除，避免 classpath 上同时出现两套 BouncyCastle。业务代码不需要修改。

### 3. 配置商户凭证

SDK 默认从 classpath 下的 `config/yop_sdk_config_default.json` 读取配置。单应用商户只需在项目的 `src/main/resources/config/` 下放一份同名文件，填写 `app_key` 和 `isv_private_key`，其余配置使用 SDK 内置默认值即可。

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
  // 如需代理，增加：
  // ,"proxy": { "host": "代理服务器ip", "port": 8080 }
}
```

说明：

*   `isv_private_key` 是数组，可同时配置 RSA 和 SM2 两把私钥；`store_type` 为 `string` 表示密钥文本（`file_p12` 表示 p12 文件，需配 `password`），`cert_type` 取值 `RSA2048` 或 `SM2`。三个字段都必填，缺少时私钥加载失败。
*   文件支持 `//` 注释。
*   一般不需要配置域名、超时、熔断等参数。内置默认值：普通接口 `preferred_server_roots` 为 `https://openapi-a.yeepay.com/yop-center`、`https://openapi-h.yeepay.com/yop-center`；文件上传下载 `yos_server_root` 为 `https://yos.yeepay.com/yop-center`；连接超时 3000ms、读超时 30000ms。确需覆盖时只写要改的字段，完整说明见[官方文档](https://open.yeepay.com/docs-v3/platform/201.md)附录。

**自定义配置文件路径:** 通过 JVM 参数 `-Dyop.sdk.config.file` 指定：
*   **Mac/Linux:** `-Dyop.sdk.config.file=file:///path/to/yop_sdk_config_yours.json`
*   **Windows:** `-Dyop.sdk.config.file=file:///D:/path/to/yop_sdk_config_yours.json`

**多应用商户：** 实现 `YopCredentialsProvider`（或继承 `YopFixedCredentialsProvider`），从数据库等位置按 appKey 加载密钥，并在创建 client 之前调用一次 `YopCredentialsProviderRegistry.registerProvider(...)`。

### 4. 发起 API 调用

`YopClient` 线程安全，请单例复用，不要每次请求都新建。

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

    // 线程安全，全局复用一个实例
    private static final YopClient YOP_CLIENT = YopClientBuilder.builder().build();

    private static final String APP_KEY = "替换为你的appKey";

    public static void main(String[] args) throws Exception {
        // 1. GET 请求，form 参数
        YopRequest getRequest = new YopRequest("/rest/v1.0/trade/order/query", "GET");
        getRequest.getRequestConfig().setAppKey(APP_KEY); // 不设置时使用配置文件中的 app_key
        getRequest.addParameter("parentMerchantNo", "替换为你的商户编号");
        getRequest.addParameter("merchantNo", "替换为你的商户编号");
        getRequest.addParameter("orderId", "替换为你的商户订单号");
        call(getRequest);

        // 2. POST 请求，form 参数；敏感字段用 addEncryptParameter 加密
        YopRequest formRequest = new YopRequest("替换为接口地址，如/rest/v1.0/xxx", "POST");
        formRequest.getRequestConfig().setAppKey(APP_KEY);
        formRequest.addParameter("orderId", "替换为你的商户订单号");
        formRequest.addEncryptParameter("bankCardNo", "替换为敏感字段值");
        call(formRequest);

        // 3. POST 请求，json 参数（setContent 后按 json 发送；需整体加密用 setEncryptContent）
        YopRequest jsonRequest = new YopRequest("替换为接口地址，如/rest/v1.0/xxx", "POST");
        jsonRequest.getRequestConfig().setAppKey(APP_KEY);
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", "替换为你的商户订单号");
        jsonRequest.setContent(JsonUtils.toJsonString(body));
        call(jsonRequest);

        // 4. 文件上传：File 用原文件名；InputStream 可指定扩展名，不指定时按文件头识别
        YopRequest uploadRequest = new YopRequest("替换为上传接口地址，如/yos/v1.0/xxx", "POST");
        uploadRequest.getRequestConfig().setAppKey(APP_KEY);
        uploadRequest.addMutiPartFile("merQual", new File("替换为本地文件路径"));
        YosUploadResponse uploadResponse = YOP_CLIENT.upload(uploadRequest);
        System.out.println("上传结果: " + uploadResponse.getStringResult());

        // 5. 文件下载：用完必须关闭流，避免连接泄漏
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
            // 非下载接口的业务结果已解析为 Map，原始 JSON 字符串用 getStringResult()
            System.out.println("requestId=" + response.getMetadata().getYopRequestId()
                    + ", result=" + response.getStringResult());
        } catch (YopClientException e) {
            // 网关业务错误、参数错误等；交易类接口超时请先查单，避免重复交易
            System.err.println("调用失败: " + e.getMessage());
        } catch (RuntimeException e) {
            // 5.0.0 起可统一读取错误码和请求号，便于排查
            YopTracedException traced = YopTracedException.find(e);
            System.err.println("调用异常, errorCode=" + (traced == null ? null : traced.getErrorCode())
                    + ", requestId=" + (traced == null ? null : traced.getRequestId()));
        }
    }
}
```

**说明：**
*   上面的接口地址和参数只是示意，请以[易宝开放平台 API 文档](https://open.yeepay.com/docs-v2)为准。
*   签名算法按配置的私钥自动选择，一般不需要调用 `setSecurityReq`。
*   不想放配置文件时，可在请求上直接指定密钥：`request.getRequestConfig().setCredentials(new YopPKICredentials(appKey, new PKICredentialsItem(privateKey, CertTypeEnum.RSA2048)))`。
*   不引入 SDK、直接用 HTTP 对接的完整示例见 `yop-java-sdk-test` 中的 `YopRsaEncryptExample`（RSA）和 `YopSM2EncryptExample`（SM2），覆盖 GET/POST form、POST json、上传、下载、敏感字段加密、响应验签与解密。

---

## 📖 深入了解

### SDK 模块化概览

本 SDK 采用 Maven 构建，并进行了精心的模块化设计，以满足不同商户的定制化需求：

*   **`yop-java-sdk` (核心集成包 - 推荐)**
    *   **功能**: 商户首选依赖。默认集成 Apache HttpClient 作为 HTTP 通信组件，内置加解密、签名验签等核心安全功能。
    *   **适用**: 大多数商户的通用集成需求。
    *   **提示**: 等同于 `yop-java-sdk-apache`。

*   **`yop-java-sdk-apache` (Apache HttpClient 通信模块)**
    *   **功能**: 集成 Apache HttpClient 作为 HTTP 通信组件，内置加解密、签名验签等核心安全功能。
    *   **适用**: 大多数商户的通用集成需求。

*   **`yop-java-sdk-okhttp` (OkHttp 通信模块)**
    *   **功能**: 提供基于 OkHttp 的 HTTP 通信实现。
    *   **适用**: 对 HTTP 客户端有特定偏好或项目中已广泛使用 OkHttp 的商户。

*   **`yop-java-sdk-base` (基础功能模块)**
    *   **功能**: 封装了请求对象（`YopRequest`）、配置（`YopRequestConfig`）等非加解密相关的核心类，抽象了报文组装与解析逻辑，并提供了基础工具。
    *   **适用**: 需要深度定制凭证存储、加密器、签名器等高级功能的商户。

*   **密码学相关模块**:
    *   `yop-java-sdk-crypto-api`: 定义了加密器、签名器等密码学操作的基础接口。
    *   `yop-java-sdk-crypto-gm-base`: 提供国密算法相关的辅助工具类，简化对接加密机时的开发工作。
    *   `yop-java-sdk-crypto-gm`: 提供国密算法（SM2/SM3/SM4）的软件实现，可作为对接加密机时的参考。
    *   `yop-java-sdk-crypto-inter`: 提供国际通用加密算法（RSA/AES等）的软件实现，主要供海外业务或有特定需求的商户使用。

*   **`yop-java-sdk-test` (测试与示例模块)**
    *   **功能**: 包含 SDK 自身的功能与性能测试代码，更重要的是，提供了大量可供商户参考的 API 调用示例。
    *   **强烈建议**: 在集成过程中，仔细查阅此模块下的示例代码。

### 多商户（平台商、服务商）配置方案

对于需要管理多个下游商户凭证的平台型商户，SDK 支持通过自定义凭证提供方（`YopCredentialsProvider`）来动态加载不同商户的 `appKey` 和私钥。您可以继承 `YopCachedCredentialsProvider` 或 `YopFixedCredentialsProvider` 来实现您的逻辑。

---

## 🛠️ 高级特性与定制

*   **对接硬件加密机 (HSM)**: SDK 设计充分考虑了与硬件加密机的集成。您可以实现 `com.yeepay.yop.sdk.security.encrypt.YopEncryptor`（加解密）和 `com.yeepay.yop.sdk.auth.signer.process.YopSignProcessor`（签名验签）接口，并通过 `YopEncryptorFactory.registerEncryptor`、`YopSignProcessorFactory.registerSignProcessor` 注册，将加密和签名操作代理到您的 HSM 设备。详细指引请参考官方文档：[基于SDK对接加密机](https://open.yeepay.com/docs/open/platform-doc/sdk_guide-sm/encryptor-support)。

*   **自定义 HTTP 客户端**: 如果默认的 Apache HttpClient 或可选的 OkHttp 客户端不满足您的特定需求（例如，需要更细致的连接池管理、代理配置等），您可以实现 `com.yeepay.yop.sdk.http.YopHttpClient` 接口，并配置 SDK 使用您的自定义实现。

---

## 📚 开发者资源

*   **官方Java SDK(RSA)使用指南**: [https://open.yeepay.com/docs/platform/sdk_guide/java-sdk-guide](https://open.yeepay.com/docs/platform/sdk_guide/java-sdk-guide)
*   **API接口列表与文档**: [https://open.yeepay.com/docs-v2](https://open.yeepay.com/docs/api-list)
*   **加密机对接指南**: [https://open.yeepay.com/docs/open/platform-doc/sdk_guide-sm/encryptor-support](https://open.yeepay.com/docs/open/platform-doc/sdk_guide-sm/encryptor-support)

---

## 📜 License

[![FOSSA Status](https://app.fossa.com/api/projects/git%2Bgithub.com%2Fyop-platform%2Fyop-java-sdk.svg?type=large)](https://app.fossa.com/projects/git%2Bgithub.com%2Fyop-platform%2Fyop-java-sdk?ref=badge_large)

本 SDK 遵循 [Apache License 2.0](LICENSE) 开源许可协议。

---

我们致力于提供卓越的开发者体验。如果您在使用过程中遇到任何问题或有任何建议，欢迎通过官方渠道与我们联系。
