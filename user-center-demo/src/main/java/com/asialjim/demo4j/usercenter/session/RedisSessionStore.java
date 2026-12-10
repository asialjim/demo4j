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
package com.asialjim.demo4j.usercenter.session;

import com.asialjim.cache4j.strategy.CacheStrategyReader;
import com.asialjim.demo4j.usercenter.cache.UserCache;
import com.asialjim.web4j.session.SessionStore;
import com.asialjim.web4j.session.Web4jSession;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * {@link SessionStore} 的实现 —— 借用 {@code cache4j}，不直接操作 Redis。
 *
 * <p>{@code web4j} 只定义契约，不提供实现——会话存哪是部署决策：
 * Redis（多实例共享）、数据库（审计要求）、本地 Map（单机开发）、两级（高频读）。
 * 这个 demo 走 {@code cache4j}，于是会话自动获得两层缓存、版本对账、
 * 以及<b>可配置的 TTL</b>（改 {@code cache_strategy} 表即可，不用发版）。
 *
 * <h2>为什么用 {@code @Cacheable} / {@code @CachePut} / {@code @CacheEvict}</h2>
 *
 * <p>项目已经有 {@code cache4j}，再注入 {@code RedisTemplate} 手写 {@code opsForValue()}
 * 等于把它白写了——key 编码、TTL 抖动、本地副本、版本对账全要自己重来一遍。
 * 用 Spring Cache 注解之后，这些都由 {@code cache4j} 负责。
 *
 * <h2>两个 namespace</h2>
 *
 * <p>声明在 {@link UserCache}：
 * <pre>
 *   uc:user:session       sessionId → Web4jSession
 *   uc:user:session-key   userid    → Set&lt;sessionId&gt;
 * </pre>
 *
 * <h2>第二个 namespace 只做索引，不负责销毁会话</h2>
 *
 * <p>{@code uc:user:session-key} 回答的问题是"这个用户当前有哪些会话"，
 * 仅此而已。它<b>不是</b>"一键把某人踢下线"的能力。
 *
 * <p><b>为什么</b>：销毁"某用户的全部会话"是用户本人的自主权利，不是运维、
 * 不是管理员、更不是任何持有该接口调用权的人的权利。一个能被后台脚本直接调用的
 * {@code removeUserSessions}，一旦具备销毁全部会话的能力，就等于把
 * "随时让任何人掉线"的权限发给了每一个能触及它的人。
 *
 * <p>所以 {@link #removeUserSessions} 的语义严格限定为<b>清理索引</b>。
 * 真要实现"登出所有设备"，由业务层编排，且中间必须夹着用户确认：
 * <pre>
 *   ① getUserSessions(userid)     拿到会话列表
 *   ② 展示给用户，等待确认           ← 这一步存储层表达不了，所以不能一步到位
 *   ③ 用户确认后逐个 remove(id)
 *   ④ removeUserSessions(userid)  清理索引
 * </pre>
 *
 * <p>把 ③ 交给调用方，是为了让"销毁会话"这件事始终带着一个显式的、由用户发起的
 * 决策点——而不是某个管理接口里的一个顺手调用。
 *
 * <h2>Redis 里的真实布局</h2>
 *
 * <p>不是"一个 namespace 一个 HASH"。{@code cache4j} 给<b>每个 cache key</b>
 * 建一个独立的 Redis String key，外加一个 {@code __rev} HASH 存版本：
 * <pre>
 *   C4J-L2:uc:user:session:#{00EC9}:JPCkj32YYYghBglAc5vWdmxUAI31qEwc   string
 *   C4J-L2:uc:user:session:#{00EC9}:__rev                              hash
 *   C4J-L2:uc:user:session-key:#{017AB}:1                              string
 *   C4J-L2:uc:user:session-key:#{017AB}:__rev                          hash
 * </pre>
 *
 * <p>所以别指望 {@code redis-cli GET uc:sess:xxx} 能找到会话——要看
 * {@code C4J-L2:} 前缀 + {@code #{...}} 哈希标签（哈希标签是为了 Cluster 模式下
 * 同一 namespace 的 key 落在同一个 slot）。
 *
 * <p>索引的值是序列化后的 {@code Set<String>}，不是 Redis 的 Set 结构：
 * <pre>
 *   "["java.util.HashSet",["JPCkj32YYYghBglAc5vWdmxUAI31qEwc"]]"
 * </pre>
 *
 * <h2>TTL</h2>
 *
 * <p>{@link #ttl()} 读 {@code cache_strategy} 表里 {@code uc:user:session} 的
 * {@code central_ttl}（默认 7200 秒）。{@code Web4jAuthenticator} 用它校验令牌时效——
 * 所以<b>令牌有效期也由这张表控制</b>，不再是硬编码的 30 分钟。
 */
@Component
public class RedisSessionStore implements SessionStore<Web4jSession> {

    private static final String SESSION_KEY = UserCache.SESSION_KEY_STR;
    private static final String USER_SESSIONS_KEY = UserCache.USER_SESSIONS_KEY_STR;
    private final CacheStrategyReader cacheStrategyReader;

    public RedisSessionStore(CacheStrategyReader cacheStrategyReader) {
        this.cacheStrategyReader = cacheStrategyReader;
    }

    @Override
    public Duration ttl() {
        return Duration.ofSeconds(this.cacheStrategyReader.namespaceOf(SESSION_KEY).centralTtl().get());
    }

    @Override
    @CachePut(value = SESSION_KEY, key = "#session.id")
    public Web4jSession put(Web4jSession session) {
        return session;
    }

    @Override
    @Cacheable(value = SESSION_KEY, key = "#sessionId")
    public Web4jSession get(String sessionId) {
        return null;
    }

    @Override
    @CacheEvict(value = SESSION_KEY, key = "#sessionId")
    public void remove(String sessionId) {
    }

    @Override
    @CachePut(value = USER_SESSIONS_KEY, key = "#userid")
    public Set<String> putUserSessions(String userid, Set<String> sessionIds) {
        if (Objects.nonNull(sessionIds))
            return new HashSet<>(sessionIds);
        return new HashSet<>();
    }

    @Override
    @Cacheable(value = USER_SESSIONS_KEY, key = "#userid")
    public Set<String> getUserSessions(String userid) {
        return new HashSet<>();
    }

    /**
     * 清理会话索引。
     *
     * <p><b>只清索引，不销毁会话本体</b>——见类注释「第二个 namespace 只做索引」一节。
     * 真要让某用户的其它设备掉线，调用方必须先 {@link #getUserSessions} 拿到列表、
     * 经用户确认后逐个 {@link #remove}。
     *
     * <p>不用 {@code cacheManager.getCache(...).evict(...)} 顺带清掉会话，
     * 是因为那样一来这个方法就变成了"一键踢人"，而踢人需要用户授权，
     * 不该由存储层替业务做决定。
     */
    @Override
    @CacheEvict(value = USER_SESSIONS_KEY, key = "#userid")
    public void removeUserSessions(String userid) {
    }
}
