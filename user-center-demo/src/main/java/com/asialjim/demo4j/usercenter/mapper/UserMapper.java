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
package com.asialjim.demo4j.usercenter.mapper;

import com.asialjim.demo4j.usercenter.po.UserEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 用户 Mapper —— 完全不感知加密。
 *
 * <p>{@code #{name}} / {@code #{mobile}} 传给 JDBC 的是
 * {@code StoreEncryptInterceptor} 加密后的 {@code _st:} 密文，
 * 查询结果的密文也会被拦截器解回明文再填充到实体。
 *
 * <p>业务代码看到的一直是明文。
 */
@Mapper
public interface UserMapper {

    @Insert("""
            INSERT INTO uc_user
                (username, password, name, name_idx, mobile, id_card, email, nickname, roles, enabled, created_at, updated_at)
            VALUES
                (#{username}, #{password}, #{name}, #{nameIdx}, #{mobile}, #{idCard}, #{email}, #{nickname}, #{roles},
                 #{enabled}, NOW(), NOW())
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserEntity user);

    @Select("SELECT * FROM uc_user WHERE id = #{id}")
    UserEntity findById(@Param("id") Long id);

    @Select("SELECT * FROM uc_user WHERE username = #{username}")
    UserEntity findByUsername(@Param("username") String username);

    @Select("SELECT * FROM uc_user ORDER BY id")
    List<UserEntity> findAll();

    @Update("""
            UPDATE uc_user SET
                name = #{name}, name_idx = #{nameIdx}, mobile = #{mobile}, id_card = #{idCard},
                email = #{email}, nickname = #{nickname}, roles = #{roles},
                enabled = #{enabled}, updated_at = NOW()
            WHERE id = #{id}
            """)
    int update(UserEntity user);

    @Delete("DELETE FROM uc_user WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    /**
     * 盲索引模糊查：name 列存 {@code _st:} 密文无法 LIKE，
     * 改查 name_idx 列（分词后的 token，也是密文但可 LIKE）。
     */
    @Select("SELECT * FROM uc_user WHERE name_idx LIKE CONCAT('%', #{token}, '%')")
    List<UserEntity> findByNameToken(@Param("token") String token);
}
