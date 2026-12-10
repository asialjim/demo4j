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
package com.asialjim.demo4j.usercenter.service;

import com.asialjim.demo4j.usercenter.cache.UserCache;
import com.asialjim.demo4j.usercenter.mapper.UserMapper;
import com.asialjim.demo4j.usercenter.po.UserEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户服务 —— 缓存的三个层次在这里交汇。
 *
 * <h2>{@code @Cacheable} 拿到的到底是什么</h2>
 *
 * <p>Service 层的方法返回值已经是<b>明文</b>——{@code StoreEncryptInterceptor} 在
 * MyBatis 的 {@code Executor} 层就把 {@code _st:} 密文解回明文了。
 *
 * <p>所以：
 * <ul>
 *   <li><b>本地缓存</b>（Caffeine）持有的是明文对象的引用——进程内，不经网络，安全</li>
 *   <li><b>中央缓存</b>（Redis）写入时要序列化，序列化器带 {@code SensitiveModule}，
 *       于是 {@code @Sensitive} 字段变成 {@code _mask} 信封</li>
 *   <li>下次读中央缓存，反序列化时信封被解密，还原成明文对象</li>
 * </ul>
 *
 * <p>业务代码全程只见明文。
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserMapper userMapper;

    public UserService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    /**
     * 按 id 查用户 —— 两级缓存的典型入口。
     *
     * <p>执行顺序：
     * <pre>
     *   本地命中  → 直接返回明文对象（最快，不走网络）
     *   中央命中  → Redis 取 _mask 信封 → 反序列化解密 → 明文对象 → 回填本地
     *   都未命中  → MyBatis 查库（_st: 密文 → 拦截器解密）→ 回填中央 + 本地
     * </pre>
     */
    /*
     * 两个注意点：
     *
     * ① unless = "#result == null"：cache4j 的 Lookup.Hit 不接受 null 值，
     *    查不到的用户不能写进缓存（否则下次命中会抛 NullPointerException）。
     *
     * ② 不能加 sync = true：Spring 的 CacheAspectSupport 明确禁止 sync 与 unless
     *    同时出现（"A sync=true operation does not support the unless attribute"）。
     *    想要请求合并又要排除 null，只能用 Optional 作为返回值——见 findOptional。
     */
    @Cacheable(cacheNames = UserCache.DETAIL, key = "#id", unless = "#result == null")
    public UserEntity findById(Long id) {
        log.debug("[user]-查询-id={}", id);
        return userMapper.findById(id);
    }

    /** 列表不进本地缓存（{@code LocalStrategy.NONE}），只走中央 */
    @Cacheable(cacheNames = UserCache.LIST, key = "'all'", unless = "#result == null")
    public List<UserEntity> findAll() {
        log.debug("[user]-查询-列表");
        return userMapper.findAll();
    }

    /**
     * 新增 —— 同时清掉列表缓存。
     *
     * <p>{@code allEntries = true} 让整个 namespace 失效：新增一条会影响列表内容。
     */
    @Transactional
    @CacheEvict(cacheNames = UserCache.LIST, allEntries = true)
    public Long create(UserEntity user) {
        userMapper.insert(user);
        log.debug("[user]-创建-id={}", user.getId());
        return user.getId();
    }

    /**
     * 更新 —— 清掉该用户的详情缓存。
     *
     * <p>这是"版本化副本"的入口：{@code @CacheEvict} 让本地和中央都失效，
     * 其他节点的本地副本在下次对账时也会被清掉。
     */
    @Transactional
    @CacheEvict(cacheNames = UserCache.DETAIL, key = "#user.id")
    public void update(UserEntity user) {
        userMapper.update(user);
        log.debug("[user]-更新-id={}", user.getId());
    }

    @Transactional
    @CacheEvict(cacheNames = {UserCache.DETAIL, UserCache.LIST}, allEntries = true)
    public void delete(Long id) {
        userMapper.deleteById(id);
        log.debug("[user]-删除-id={}", id);
    }

    /** 登录用：按用户名查（不走缓存，登录是低频操作，且要拿密码哈希比对） */
    public UserEntity findByUsername(String username) {
        return userMapper.findByUsername(username);
    }

    /**
     * 盲索引模糊查 —— 展示 {@code @StoreEncrypt(searchable = true)} 的效果。
     *
     * <p>{@code name} 列是密文，{@code LIKE} 查不了；
     * {@code name_idx} 列是分词加密后的 token，可以 {@code LIKE}。
     */
    public List<UserEntity> findByTokens(List<String> tokens) {
        if (tokens == null || tokens.isEmpty())
            return List.of();
        return userMapper.findByNameToken(tokens.get(0));
    }
}
