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

import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

/**
 * 缓存策略表的数据访问。
 *
 * <p>返回 {@code Map} 而不是 42 字段的实体类：列名与 {@code CacheStrategyProperty} 的字段
 * 一一对应（驼峰转下划线），用 Map 可以省掉一个巨大的 POJO 和一套 resultMap。
 * 代价是失去编译期检查——所以 {@link ColumnMapping} 里把映射集中在一处。
 */
@Mapper
public interface CacheStrategyMapper {

    @Select("SELECT * FROM cache_strategy WHERE namespace = #{namespace}")
    Map<String, Object> findByNamespace(@Param("namespace") String namespace);

    @Select("""
            <script>
            SELECT * FROM cache_strategy
            <where>
              <if test="namespace != null and namespace != ''">
                AND namespace LIKE CONCAT('%', #{namespace}, '%')
              </if>
              <if test="description != null and description != ''">
                AND description LIKE CONCAT('%', #{description}, '%')
              </if>
            </where>
            ORDER BY namespace
            LIMIT #{offset}, #{size}
            </script>
            """)
    List<Map<String, Object>> page(@Param("namespace") String namespace,
                                   @Param("description") String description,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*) FROM cache_strategy
            <where>
              <if test="namespace != null and namespace != ''">
                AND namespace LIKE CONCAT('%', #{namespace}, '%')
              </if>
              <if test="description != null and description != ''">
                AND description LIKE CONCAT('%', #{description}, '%')
              </if>
            </where>
            </script>
            """)
    int count(@Param("namespace") String namespace, @Param("description") String description);

    @Insert("""
            INSERT INTO cache_strategy
                (namespace, description, version, local_strategy, local_max_size, local_ttl,
                 local_null_ttl_divisor, version_check_interval, version_jitter, version_retry_backoff,
                 reconcile_batch_size, reconcile_partitions, hot_threshold_qps, cool_qps, hot_window,
                 hot_window_slices, max_hot_keys, hot_sync_interval, hot_cooldown, coordination,
                 sketch_width_bits, sketch_depth, hot_report_partitions, hot_report_batch_max,
                 candidate_capacity, global_window, global_hot_qps, global_cool_qps,
                 global_demote_windows, global_stale_windows, global_client_estimate,
                 central_ttl, central_null_ttl, central_ttl_jitter, fail_open, allow_no_expiry,
                 enabled, updated_at)
            VALUES
                (#{namespace}, #{description}, #{version}, #{localStrategy}, #{localMaxSize}, #{localTtl},
                 #{localNullTtlDivisor}, #{versionCheckInterval}, #{versionJitter}, #{versionRetryBackoff},
                 #{reconcileBatchSize}, #{reconcilePartitions}, #{hotThresholdQps}, #{coolQps}, #{hotWindow},
                 #{hotWindowSlices}, #{maxHotKeys}, #{hotSyncInterval}, #{hotCooldown}, #{coordination},
                 #{sketchWidthBits}, #{sketchDepth}, #{hotReportPartitions}, #{hotReportBatchMax},
                 #{candidateCapacity}, #{globalWindow}, #{globalHotQps}, #{globalCoolQps},
                 #{globalDemoteWindows}, #{globalStaleWindows}, #{globalClientEstimate},
                 #{centralTtl}, #{centralNullTtl}, #{centralTtlJitter}, #{failOpen}, #{allowNoExpiry},
                 1, NOW())
            """)
    int insert(Map<String, Object> row);

    @Update("""
            UPDATE cache_strategy SET
                description = #{description}, version = #{version}, local_strategy = #{localStrategy},
                local_max_size = #{localMaxSize}, local_ttl = #{localTtl},
                local_null_ttl_divisor = #{localNullTtlDivisor},
                version_check_interval = #{versionCheckInterval}, version_jitter = #{versionJitter},
                version_retry_backoff = #{versionRetryBackoff},
                reconcile_batch_size = #{reconcileBatchSize}, reconcile_partitions = #{reconcilePartitions},
                hot_threshold_qps = #{hotThresholdQps}, cool_qps = #{coolQps}, hot_window = #{hotWindow},
                hot_window_slices = #{hotWindowSlices}, max_hot_keys = #{maxHotKeys},
                hot_sync_interval = #{hotSyncInterval}, hot_cooldown = #{hotCooldown},
                coordination = #{coordination}, sketch_width_bits = #{sketchWidthBits},
                sketch_depth = #{sketchDepth}, hot_report_partitions = #{hotReportPartitions},
                hot_report_batch_max = #{hotReportBatchMax}, candidate_capacity = #{candidateCapacity},
                global_window = #{globalWindow}, global_hot_qps = #{globalHotQps},
                global_cool_qps = #{globalCoolQps}, global_demote_windows = #{globalDemoteWindows},
                global_stale_windows = #{globalStaleWindows}, global_client_estimate = #{globalClientEstimate},
                central_ttl = #{centralTtl}, central_null_ttl = #{centralNullTtl},
                central_ttl_jitter = #{centralTtlJitter}, fail_open = #{failOpen},
                allow_no_expiry = #{allowNoExpiry}, updated_at = NOW()
            WHERE namespace = #{namespace}
            """)
    int update(Map<String, Object> row);
}
