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

import com.asialjim.sensitive4j.mybatis.StoreEncryptInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * MyBatis 手工装配。
 *
 * <p>不用 {@code mybatis-spring-boot-starter}：它还没有适配 Spring Boot 4 的版本。
 * 代价是要自己把 {@link StoreEncryptInterceptor} 挂上——漏了这一步加密完全不生效，
 * 而且不会报错，数据会以明文入库。
 */
@Configuration
@MapperScan({
        "com.asialjim.demo4j.usercenter.mapper"
})
public class MyBatisConfig {

    @Bean
    public SqlSessionFactory sqlSessionFactory(DataSource dataSource,
                                               StoreEncryptInterceptor storeEncryptInterceptor) throws Exception {
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);

        org.apache.ibatis.session.Configuration conf = new org.apache.ibatis.session.Configuration();
        // 下划线列名 → 驼峰字段（id_card → idCard）
        conf.setMapUnderscoreToCamelCase(true);
        factory.setConfiguration(conf);

        // 关键：把存储加密拦截器挂进 Executor 链。
        // 没有这一行，@StoreEncrypt 注解形同虚设。
        factory.setPlugins(storeEncryptInterceptor);

        return factory.getObject();
    }
}
