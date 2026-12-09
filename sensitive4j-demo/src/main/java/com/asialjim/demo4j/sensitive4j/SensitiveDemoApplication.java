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
package com.asialjim.demo4j.sensitive4j;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * sensitive4j 的完整示例。
 *
 * <p>一条数据从数据库到浏览器再回到数据库，全程经过：
 *
 * <ol>
 *   <li>数据库：{@code _st:} 密文（MyBatis Interceptor 加解密）</li>
 *   <li>接口响应：{@code _mask} 信封（Jackson 序列化）</li>
 *   <li>日志：{@code _mask} 信封（可被检索方还原）</li>
 *   <li>浏览器：三种前端环境各自从信封里取掩码</li>
 *   <li>回传：原样回传信封 → 解密 → 重新加密写库</li>
 * </ol>
 *
 * <p>访问 {@code http://localhost:8080/} 可以看到三个页面入口。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@SpringBootApplication
public class SensitiveDemoApplication {

    /**
     * 入口。
     *
     * @param args 参数
     */
    public static void main(String[] args) {
        SpringApplication.run(SensitiveDemoApplication.class, args);
    }
}
