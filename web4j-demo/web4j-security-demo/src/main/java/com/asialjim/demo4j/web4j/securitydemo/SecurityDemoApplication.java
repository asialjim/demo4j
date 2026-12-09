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
package com.asialjim.demo4j.web4j.securitydemo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 引 {@code web4j-spring-security-starter} 的应用。
 *
 * <p>认证交给 Spring Security 的过滤链，web4j 只提供凭证解析与
 * {@code Authentication} 的实现——授权规则（哪些路径要登录）仍然来自
 * {@code web4j.access.permit-all}，与另两个 demo 共用同一份配置语义。
 *
 * <pre>
 * curl http://localhost:8082/demo/public/hello          → 200
 * curl http://localhost:8082/demo/me                    → 401
 * POST /demo/auth/login 拿到 token 后再请求 /demo/me      → 200
 * </pre>
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@SpringBootApplication(scanBasePackages = {
        "com.asialjim.demo4j.web4j.common",
        "com.asialjim.demo4j.web4j.securitydemo"
})
public class SecurityDemoApplication {

    /**
     * 入口。
     *
     * @param args 参数
     */
    public static void main(String[] args) {
        SpringApplication.run(SecurityDemoApplication.class, args);
    }
}
