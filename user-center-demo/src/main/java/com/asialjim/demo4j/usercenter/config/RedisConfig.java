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

import com.asialjim.sensitive4j.encrypt.EncryptionContext;
import com.asialjim.sensitive4j.jackson.SensitiveModule;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.DeserializationFeature;

/**
 * 中央缓存的 {@code RedisTemplate} —— 沿用 cache4j 官方 demo 的写法，只加一处。
 *
 * <h2>为什么必须自定义（而不是用 Boot 自动配置）</h2>
 *
 * <p>Boot 自动配置给的是 {@code RedisTemplate<Object, Object>} 且用 JDK 序列化。
 * {@code cache4j} 需要的是 {@code RedisTemplate<String, Object>}——它的 key 布局本身就是
 * 字符串，用 JDK 序列化会在 {@code redis-cli} 里看到一堆不可读字节，排查问题基本没法做。
 *
 * <p>这个结论与 {@code demo4j/cache4j-demo} 的 {@code Cache4jDemoConfiguration} 一致：
 * <b>{@code cache4j-spring-starter-caffeine-redis} 不管 {@code RedisTemplate}</b>，
 * 它只装配本地缓存的 Provider；中央层由 {@code cache4j-spring-redis} 消费应用提供的
 * {@code RedisTemplate}。所以这个 Bean 是集成方必须写的，不是"重复造轮子"。
 *
 * <h2>序列化器</h2>
 *
 * <p>用 {@link GenericJacksonJsonRedisSerializer}：Spring Boot 4 / Spring Data 4 已切到
 * Jackson 3（{@code tools.jackson}），这个序列化器是配套的新实现。
 *
 * <p><b>类型信息不能省</b>：{@code cache4j} 的负副本是一个哨兵对象，
 * {@code @Cacheable} 的返回值也要还原成原类型。没有类型信息就读回 {@code LinkedHashMap}，
 * {@code instanceof} 判定失败，防穿透随之失效。
 *
 * <h2>本 demo 与官方 demo 的唯一差异</h2>
 *
 * <p>多挂了一个 {@link SensitiveModule}。这让中央缓存里 {@code @Sensitive} 字段
 * 存成 {@code _mask} 信封而不是明文——反序列化时自动解密还原。
 * 官方 demo 没有敏感数据需求，所以不需要。
 */
@Configuration
public class RedisConfig {

    /**
     * @param factory           连接工厂（Boot 自动配置提供）
     * @param encryptionContext {@code sensitive4j} 的加密上下文，注入给 Redis 序列化器
     */
    @Bean
    @ConditionalOnMissingBean(name = "redisTemplate")
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory,
                                                       EncryptionContext encryptionContext) {

        RedisSerializer<Object> valueSerializer = GenericJacksonJsonRedisSerializer.builder()
                // 与官方 demo 的唯一差异：挂上 SensitiveModule。
                // 写：@Sensitive 字段 → _mask 信封；读：信封 → 解密 → 明文。
                .customize(b -> b
                        .addModule(new SensitiveModule(encryptionContext))
                        // 实体加了字段后，旧缓存里没有该字段，忽略而不是反序列化失败
                        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES))
                // 必须开默认类型信息：否则读回来的是 LinkedHashMap，
                // @Cacheable 的返回值转型会抛 ClassCastException。
                // 负副本的哨兵对象同样依赖类型信息才能还原。
                //
                // 注意 enableUnsafeDefaultTyping() 不校验类型白名单。生产环境应改用
                // enableDefaultTyping(validator)，配一个只放行自家包的 PolymorphicTypeValidator。
                .enableUnsafeDefaultTyping()
                .build();

        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(StringRedisSerializer.UTF_8);
        template.setHashKeySerializer(StringRedisSerializer.UTF_8);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }
}
