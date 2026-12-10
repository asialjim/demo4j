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
package com.asialjim.demo4j.usercenter.config;

import com.asialjim.cache4j.EnableCache4j;
import com.asialjim.cache4j.spring.Cache4jNamespacePackage;
import com.asialjim.cache4j.strategy.CacheStrategyDataSource;
import com.asialjim.demo4j.usercenter.mapper.CacheStrategyMapper;
import com.asialjim.demo4j.usercenter.strategy.DatabaseCacheStrategyDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * cache4j 装配 —— 只做一件事：把策略仓库换成数据库实现。
 *
 * <h2>为什么要换</h2>
 *
 * <p>不提供 {@link CacheStrategyDataSource} 时用 {@code cache4j} 的默认实现，
 * 策略只能来自 {@code CacheBlock} 枚举里硬编码的 {@code LocalStrategy}。
 * 想调 TTL、对账间隔、热度阈值就得改代码重新发版。
 *
 * <p>换成 {@link DatabaseCacheStrategyDataSource} 后，改一行 SQL 就生效：
 * <pre>
 *   UPDATE cache_strategy SET central_ttl = 600 WHERE namespace = 'uc:user:detail';
 * </pre>
 *
 * <h2>{@code @EnableCache4j} 为什么在这里</h2>
 *
 * <p>与 {@code demo4j/cache4j-demo} 保持一致：注解和 {@code @Cache4jNamespacePackage}
 * 放在配置类上，而不是启动类。这样"缓存相关的东西"集中在一个文件里。
 */
@EnableCache4j
@Configuration
@Cache4jNamespacePackage("com.asialjim.demo4j.usercenter.cache")
public class Cache4jConfig {

    /**
     * 数据库策略仓库。
     *
     * <p>{@code @ConditionalOnMissingBean} 让使用方可以自己提供实现覆盖它。
     */
    @Bean
    @ConditionalOnMissingBean(CacheStrategyDataSource.class)
    public CacheStrategyDataSource cacheStrategyDataSource(CacheStrategyMapper mapper) {
        return new DatabaseCacheStrategyDataSource(mapper);
    }
}
