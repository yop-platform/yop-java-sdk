/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * title: 本地模拟网关<br>
 * description: 按设定的状态码和报文应答，用于兼容回归，不依赖外网<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class LocalGateway implements AutoCloseable {

    private final HttpServer server;

    private volatile int status = 200;

    private volatile String body = "";

    private volatile String requestId = "local-request-id";

    private volatile long delayMillis = 0;

    private final AtomicInteger hits = new AtomicInteger();

    private volatile String lastRequestId;

    private volatile byte[] lastBody = new byte[0];

    public LocalGateway() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            lastRequestId = exchange.getRequestHeaders().getFirst("x-yop-request-id");
            lastBody = readAll(exchange.getRequestBody());
            try {
                if (delayMillis > 0) {
                    Thread.sleep(delayMillis);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
            exchange.getResponseHeaders().add("x-yop-request-id", null == requestId ? lastRequestId : requestId);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
            exchange.close();
        });
        server.start();
    }

    public LocalGateway respond(int status, String body) {
        this.status = status;
        this.body = body == null ? "" : body;
        return this;
    }

    public LocalGateway delay(long delayMillis) {
        this.delayMillis = delayMillis;
        return this;
    }

    public String serverRoot() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/yop-center";
    }

    /**
     * 应答头的 x-yop-request-id 默认为固定值；设为 null 时回显请求头里的请求号
     */
    public LocalGateway echoRequestId() {
        this.requestId = null;
        return this;
    }

    public String lastBody() {
        return new String(lastBody, StandardCharsets.ISO_8859_1);
    }

    private static byte[] readAll(java.io.InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int n; (n = in.read(buffer)) != -1; ) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public String lastRequestId() {
        return lastRequestId;
    }

    public int hits() {
        return hits.get();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
