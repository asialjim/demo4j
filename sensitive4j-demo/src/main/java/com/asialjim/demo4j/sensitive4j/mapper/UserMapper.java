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
package com.asialjim.demo4j.sensitive4j.mapper;

import com.asialjim.demo4j.sensitive4j.po.UserEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 用户数据访问。
 *
 * <p><b>这里的 SQL 完全不感知加密</b>——加解密由 {@code StoreEncryptInterceptor}
 * 在 Executor 层完成。{@code password} 名字的字段会被当成密文写进库，读出来是明文。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@Mapper
public interface UserMapper {

    /**
     * 插入。
     *
     * @param user 用户
     * @return 影响行数
     */
    @Insert("""
            INSERT INTO demo_user (name, name_idx, mobile, id_card, bank_card, bank_card_idx, nickname)
            VALUES (#{name}, #{nameIdx}, #{mobile}, #{idCard}, #{bankCard}, #{bankCardIdx}, #{nickname})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserEntity user);

    /**
     * 按主键查询。
     *
     * @param id 主键
     * @return 用户；不存在返回 {@code null}
     */
    @Select("SELECT * FROM demo_user WHERE id = #{id}")
    UserEntity findById(@Param("id") Long id);

    /**
     * 查询全部。
     *
     * @return 用户列表
     */
    @Select("SELECT * FROM demo_user ORDER BY id")
    List<UserEntity> findAll();

    /**
     * 更新。
     *
     * @param user 用户
     * @return 影响行数
     */
    @Update("""
            UPDATE demo_user
               SET name = #{name}, name_idx = #{nameIdx},
                   mobile = #{mobile}, id_card = #{idCard},
                   bank_card = #{bankCard}, bank_card_idx = #{bankCardIdx},
                   nickname = #{nickname}
             WHERE id = #{id}
            """)
    int update(UserEntity user);

    /**
     * 按主键删除。
     *
     * @param id 主键
     * @return 影响行数
     */
    @Delete("DELETE FROM demo_user WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    /**
     * 按盲索引模糊查询姓名。
     *
     * @param token 盲索引 token，由 {@code StoreCipher.queryTokens} 生成
     * @return 用户列表
     */
    @Select("SELECT * FROM demo_user WHERE name_idx LIKE '%' || #{token} || '%'")
    List<UserEntity> findByNameToken(@Param("token") String token);

    /**
     * 用明文直接查姓名——会查不到，因为这个列存的是密文。
     *
     * <p>这个方法存在的意义是<b>演示盲索引的必要性</b>：同样的查询条件，
     * 用明文查是 0 条，用 token 查才有结果。
     *
     * @param name 明文姓名
     * @return 用户列表
     */
    @Select("SELECT * FROM demo_user WHERE name = #{name}")
    List<UserEntity> findByNamePlain(@Param("name") String name);
}
