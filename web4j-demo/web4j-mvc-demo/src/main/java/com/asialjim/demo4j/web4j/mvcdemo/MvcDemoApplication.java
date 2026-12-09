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
package com.asialjim.demo4j.web4j.mvcdemo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 只引 {@code web4j-spring-mvc-starter} 的应用。
 *
 * <p>没有 Spring Security、没有 Shiro——认证由 web4j 自己的
 * {@code Web4jAuthFilter} 完成。这是验证"只引一个 starter 就能有基础认证"
 * 这个设计目标的场景。
 *
 * <pre>
 * curl http://localhost:8081/demo/public/hello          → 200，直接返回
 * curl http://localhost:8081/demo/me                    → 401
 * POST /demo/auth/login 拿到 token 后再请求 /demo/me      → 200
 * </pre>
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@SpringBootApplication(scanBasePackages = {
        "com.asialjim.demo4j.web4j.common",
        "com.asialjim.demo4j.web4j.mvcdemo"
})
public class MvcDemoApplication {

    /**
     * 入口。
     *
     * @param args 参数
     */
    public static void main(String[] args) {
        SpringApplication.run(MvcDemoApplication.class, args);
    }
}
