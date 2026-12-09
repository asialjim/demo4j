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
package com.asialjim.demo4j.sensitive4j.service;

import com.asialjim.demo4j.sensitive4j.mapper.UserMapper;
import com.asialjim.demo4j.sensitive4j.po.UserEntity;
import com.asialjim.sensitive4j.encrypt.store.StoreCipher;
import com.asialjim.sensitive4j.log.SensitiveLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户服务。
 *
 * <p>方法里的 {@code user.getName()} 拿到的都是<b>明文</b>——
 * 加解密由 MyBatis 拦截器在 Executor 层完成，业务代码完全不感知。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserMapper userMapper;

    private final StoreCipher storeCipher;

    /**
     * @param userMapper  数据访问
     * @param storeCipher 存储加密门面，用于演示盲索引查询
     */
    public UserService(UserMapper userMapper, StoreCipher storeCipher) {
        this.userMapper = userMapper;
        this.storeCipher = storeCipher;
    }

    /**
     * 新增。
     *
     * @param user 用户
     * @return 主键
     */
    @Transactional
    public Long create(UserEntity user) {
        // 日志里打印的是 _mask 信封，不是明文
        log.info(SensitiveLog.fmt("创建用户: {}", user));

        this.userMapper.insert(user);
        return user.getId();
    }

    /**
     * 更新。
     *
     * @param user 用户
     * @return 影响行数
     */
    @Transactional
    public int update(UserEntity user) {
        log.info(SensitiveLog.fmt("更新用户: {}", user));
        return this.userMapper.update(user);
    }

    /**
     * 按主键查询。
     *
     * @param id 主键
     * @return 用户；不存在返回 {@code null}
     */
    public UserEntity findById(Long id) {
        return this.userMapper.findById(id);
    }

    /**
     * 查询全部。
     *
     * @return 用户列表
     */
    public List<UserEntity> findAll() {
        return this.userMapper.findAll();
    }

    /**
     * 删除。
     *
     * @param id 主键
     * @return 影响行数
     */
    @Transactional
    public int delete(Long id) {
        return this.userMapper.deleteById(id);
    }

    /**
     * 按姓名模糊查询。
     *
     * <p>演示盲索引的必要性：
     *
     * <ul>
     *   <li>用明文查 → 0 条，因为库里存的是密文</li>
     *   <li>用盲索引 token 查 → 有结果</li>
     * </ul>
     *
     * @param keyword 关键词
     * @return 一组对照结果
     */
    public FuzzySearchResult fuzzySearch(String keyword) {
        List<String> tokens = this.storeCipher.queryTokens(keyword);

        List<UserEntity> byPlain = this.userMapper.findByNamePlain(keyword);

        List<UserEntity> byIndex = new ArrayList<>();
        if (!tokens.isEmpty())
            byIndex.addAll(this.userMapper.findByNameToken(tokens.get(0).trim()));

        return new FuzzySearchResult(keyword, tokens,
                byPlain.stream().map(UserEntity::getId).toList(),
                byIndex.stream().map(UserEntity::getId).toList());
    }

    /**
     * 模糊查询的对照结果。
     *
     * @param keyword     查询词
     * @param tokens      生成的盲索引 token
     * @param byPlainIds  用明文查到的 ID
     * @param byIndexIds  用盲索引查到的 ID
     */
    public record FuzzySearchResult(String keyword,
                                    List<String> tokens,
                                    List<Long> byPlainIds,
                                    List<Long> byIndexIds) {
    }
}
