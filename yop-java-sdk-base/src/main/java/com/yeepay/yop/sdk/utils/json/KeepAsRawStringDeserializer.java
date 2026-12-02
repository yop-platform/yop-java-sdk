package com.yeepay.yop.sdk.utils.json;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.io.StringWriter;

/**
 * title: 保留Json对象为raw string的形式，不尝试解析它<br>
 * description: 描述<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wenkang.zhang
 * @version 1.0.0
 * @since 17/10/19 下午8:36
 */
public class KeepAsRawStringDeserializer extends JsonDeserializer<String> {

    /**
     * 原始报文透传属性，由调用方设置，见{@code JsonUtils#load(String, Object)}
     */
    public static final String ATTR_RAW_JSON = "yop.sdk.raw.json";

    private static final JsonFactory JSON_FACTORY = new JsonFactory();

    @Override
    public String deserialize(JsonParser jp, DeserializationContext context) throws IOException {
        if (jp.isExpectedStartObjectToken() || jp.isExpectedStartArrayToken()) {
            final String rawJson = resolveRawJson(jp, context);
            // 拿不到原始报文时，用解析器重建等价报文，不可返回null
            if (null == rawJson) {
                return rebuildJson(jp);
            }
            final int startLocation = (int) jp.getCurrentLocation().getCharOffset();
            jp.skipChildren();
            final int endLocation = (int) jp.getCurrentLocation().getCharOffset();
            if (startLocation < 1 || startLocation > endLocation || endLocation > rawJson.length()) {
                throw new JsonParseException(jp, "raw json location illegal, start:" + startLocation
                        + ", end:" + endLocation + ", rawJsonLength:" + rawJson.length());
            }
            return rawJson.substring(startLocation - 1, endLocation);
        } else if (jp.getCurrentToken() == JsonToken.VALUE_STRING) {
            return "\"" + jp.getText() + "\"";
        } else {
            return jp.getText();
        }
    }

    /**
     * 获取原始报文，取不到时返回null
     *
     * @param jp      解析器
     * @param context 上下文
     * @return 原始报文
     */
    private String resolveRawJson(JsonParser jp, DeserializationContext context) {
        // 调用方透传的原始报文，与JDK、jackson版本无关，优先使用
        final Object rawJsonAttr = context.getAttribute(ATTR_RAW_JSON);
        if (rawJsonAttr instanceof String) {
            return (String) rawJsonAttr;
        }

        // 未透传时(如外部直接使用ObjectMapper)，退化为从解析器的源对象获取
        // json长度超过0x8000时，jackson会把源包装为StringReader，不再反射读取其私有字段(JDK16+不开放，JDK24+已无该字段)，直接重建
        final Object sourceRef = jp.getCurrentLocation().getSourceRef();
        if (sourceRef instanceof String) {
            return (String) sourceRef;
        }
        return null;
    }

    /**
     * 用解析器重建等价的json文本，数字保留原始字面量，避免精度、末尾零丢失
     *
     * @param jp 解析器，当前token为START_OBJECT或START_ARRAY
     * @return 重建后的json文本
     */
    private String rebuildJson(JsonParser jp) throws IOException {
        final StringWriter writer = new StringWriter();
        final JsonGenerator generator = JSON_FACTORY.createGenerator(writer);
        try {
            int depth = 0;
            while (true) {
                final JsonToken token = jp.getCurrentToken();
                if (JsonToken.START_OBJECT == token || JsonToken.START_ARRAY == token) {
                    depth++;
                } else if (JsonToken.END_OBJECT == token || JsonToken.END_ARRAY == token) {
                    depth--;
                }
                if (JsonToken.VALUE_NUMBER_INT == token || JsonToken.VALUE_NUMBER_FLOAT == token) {
                    generator.writeNumber(jp.getText());
                } else {
                    generator.copyCurrentEvent(jp);
                }
                if (depth <= 0) {
                    break;
                }
                jp.nextToken();
            }
        } finally {
            generator.close();
        }
        return writer.toString();
    }
}
