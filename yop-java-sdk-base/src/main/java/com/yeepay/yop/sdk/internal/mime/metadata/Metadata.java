/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.yeepay.yop.sdk.internal.mime.metadata;

import java.util.HashMap;
import java.util.Map;

/**
 * 魔数识别用到的元数据容器。只保留文件头识别会读到的键，来自 Apache Tika 1.18 的 Metadata。
 */
public class Metadata {

    public static final String RESOURCE_NAME_KEY = "resourceName";

    public static final String CONTENT_TYPE = "Content-Type";

    private final Map<String, String> values = new HashMap<String, String>();

    public String get(String name) {
        return values.get(name);
    }

    public void set(String name, String value) {
        if (value == null) {
            values.remove(name);
            return;
        }
        values.put(name, value);
    }
}
