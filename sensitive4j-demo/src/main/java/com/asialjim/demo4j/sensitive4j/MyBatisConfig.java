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

import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import javax.sql.DataSource;

/**
 * MyBatis 配置。
 *
 * <p>不用 {@code mybatis-spring-boot-starter}——它目前没有适配 Spring Boot 4 的版本。
 * 这里直接用 {@code mybatis-spring} 手工装配，少一层自动配置的版本兼容风险。
 *
 * <p><b>拦截器会自动挂上</b>：{@code sensitive4j-spring} 声明的
 * {@code StoreEncryptInterceptor} 是 {@code Interceptor} 类型的 Bean，
 * 这里显式取出来交给 {@code SqlSessionFactoryBean}。
 *
 * <p>如果用 starter 的话这一步是自动的，手工装配就得自己接。
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 */
@Configuration
@MapperScan("com.asialjim.demo4j.sensitive4j.mapper")
public class MyBatisConfig {

    /**
     * SQL 会话工厂。
     *
     * @param dataSource   数据源
     * @param interceptors sensitive4j 的存储加解密拦截器
     * @return 工厂
     * @throws Exception 初始化失败
     */
    @Bean
    public SqlSessionFactory sqlSessionFactory(DataSource dataSource,
                                               org.apache.ibatis.plugin.Interceptor[] interceptors)
            throws Exception {

        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPlugins(interceptors);

        // 下划线转驼峰：name_idx → nameIdx
        org.apache.ibatis.session.Configuration configuration =
                new org.apache.ibatis.session.Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        factory.setConfiguration(configuration);

        ClassPathResource schema = new ClassPathResource("db/schema.sql");
        if (schema.exists())
            factory.setDatabaseIdProvider(null);

        return factory.getObject();
    }

    /**
     * 会话模板。
     *
     * @param factory 工厂
     * @return 模板
     */
    @Bean
    public SqlSessionTemplate sqlSessionTemplate(SqlSessionFactory factory) {
        return new SqlSessionTemplate(factory);
    }
}
