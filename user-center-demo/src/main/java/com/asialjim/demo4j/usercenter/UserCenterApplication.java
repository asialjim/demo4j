/*
 * Copyright 2014-2026 <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.asialjim.demo4j.usercenter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 用户中心 —— cache4j + sensitive4j + web4j 三库整合示例。
 *
 * <p>请求链路：
 * <pre>
 *   HTTP
 *     │
 *     ▼  web4j  Web4jAuthenticationFilter（SessionToken 验签 → SessionStore 加载会话）
 *     ▼  web4j  Controller
 *     ▼  cache4j @Cacheable
 *     │     ├─ 本地缓存命中 → 明文对象（进程内，不经网络）
 *     │     ├─ 中央缓存命中 → Redis 里是 _mask 信封 → Jackson 反序列化（解密）→ 明文
 *     │     └─ 都未命中 → MyBatis（_st: 密文 → 拦截器解密 → 明文）→ 回填两级缓存
 *     ▼  sensitive4j  Jackson 序列化（明文 → _mask 信封）
 *     ▼  web4j  ResponseAdvice（包成 Result）
 *     ▼  HTTP
 * </pre>
 */
@SpringBootApplication
public class UserCenterApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserCenterApplication.class, args);
    }
}
