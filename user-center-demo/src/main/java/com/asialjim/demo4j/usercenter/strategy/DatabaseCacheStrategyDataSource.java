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
package com.asialjim.demo4j.usercenter.strategy;

import com.asialjim.cache4j.strategy.CacheBlockTranslator;
import com.asialjim.cache4j.strategy.CacheStrategyDataSource;
import com.asialjim.cache4j.strategy.CacheStrategyPageView;
import com.asialjim.cache4j.strategy.CacheStrategyProperty;
import com.asialjim.demo4j.usercenter.mapper.CacheStrategyMapper;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 从数据库读缓存策略 —— 让"调缓存参数"不需要发版。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>不提供 {@code CacheStrategyDataSource} 时，{@code cache4j} 会用
 * {@code CacheStrategyDataSource.Default}，日志里能看到：
 * <pre>
 *   WARN [Cache4jSpring装配]-缓存策略注册-未提供缓存策略仓库数据源
 * </pre>
 * 这时策略只能来自 {@code CacheBlock} 枚举里硬编码的 {@code LocalStrategy}，
 * 想调 TTL、对账间隔、热度阈值就得改代码重新发版。
 *
 * <h2>与默认策略的关系</h2>
 *
 * <p>库里只落业务关心的调优字段。读取时先取 {@link CacheBlockTranslator} 翻译出的
 * 默认策略，再用库里<b>非 null</b> 的值覆盖——所以：
 * <ul>
 *   <li>表里没有这个 namespace → 完全用默认</li>
 *   <li>{@code enabled = 0} → 完全用默认</li>
 *   <li>某列是 NULL → 该字段用默认</li>
 * </ul>
 *
 * <p>这样加新列时不需要回填历史数据。
 */
@Slf4j
public class DatabaseCacheStrategyDataSource implements CacheStrategyDataSource {

    private final CacheStrategyMapper mapper;

    public DatabaseCacheStrategyDataSource(CacheStrategyMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public CacheStrategyProperty propertyOf(String namespace) {
        Map<String, Object> row = mapper.findByNamespace(namespace);

        if (row == null || Boolean.FALSE.equals(asBool(row.get("enabled")))) {
            log.debug("[策略仓库]-读取-回落默认 namespace={}", namespace);
            return CacheBlockTranslator.INSTANCE.translate(namespace);
        }

        return mergeWithDefault(namespace, row);
    }

    @Override
    public void registerIfAbsent(CacheStrategyProperty property) {
        String namespace = property.getNamespace();

        if (mapper.findByNamespace(namespace) != null) {
            log.debug("[策略仓库]-注册-已存在跳过 namespace={}", namespace);
            return;
        }

        mapper.insert(toRow(property));
        log.debug("[策略仓库]-注册-已写入 namespace={}", namespace);
    }

    @Override
    public CacheStrategyPageView pageOf(int page, int size, String namespace, String description) {
        int offset = Math.max(0, (page - 1) * size);
        List<Map<String, Object>> rows = mapper.page(namespace, description, offset, size);
        int total = mapper.count(namespace, description);
        int pages = size <= 0 ? 0 : (total + size - 1) / size;

        List<CacheStrategyProperty> values = rows.stream()
                .map(r -> mergeWithDefault(String.valueOf(r.get("namespace")), r))
                .toList();

        return new CacheStrategyPageView(page, size, total, pages, values);
    }

    @Override
    public CacheStrategyProperty modify(CacheStrategyProperty property) {
        mapper.update(toRow(property));
        log.debug("[策略仓库]-修改-namespace={} version={}",
                property.getNamespace(), property.getVersion());
        // 返回库里合并后的结果，调用方拿到的就是"改完实际生效"的策略
        return propertyOf(property.getNamespace());
    }

    // ------------------------------------------------------------------ 合并

    /**
     * 用库里非 null 的值覆盖默认策略。
     *
     * <p>手写 42 个 if 而不是反射：字段名改动时编译器会立刻报错，
     * 反射要等到运行期才发现。
     */
    private CacheStrategyProperty mergeWithDefault(String namespace, Map<String, Object> row) {
        CacheStrategyProperty d = CacheBlockTranslator.INSTANCE.translate(
                namespace,
                asString(row.get("description")),
                asString(row.get("local_strategy")));

        if (nonNull(row, "version")) d.setVersion(asInt(row.get("version")));
        if (nonNull(row, "local_max_size")) d.setLocalMaxSize(asLong(row.get("local_max_size")));
        if (nonNull(row, "local_ttl")) d.setLocalTtl(asLong(row.get("local_ttl")));
        if (nonNull(row, "local_null_ttl_divisor"))
            d.setLocalNullTtlDivisor(asInt(row.get("local_null_ttl_divisor")));

        if (nonNull(row, "version_check_interval"))
            d.setVersionCheckInterval(asLong(row.get("version_check_interval")));
        if (nonNull(row, "version_jitter")) d.setVersionJitter(asLong(row.get("version_jitter")));
        if (nonNull(row, "version_retry_backoff"))
            d.setVersionRetryBackoff(asLong(row.get("version_retry_backoff")));
        if (nonNull(row, "reconcile_batch_size"))
            d.setReconcileBatchSize(asInt(row.get("reconcile_batch_size")));
        if (nonNull(row, "reconcile_partitions"))
            d.setReconcilePartitions(asInt(row.get("reconcile_partitions")));

        if (nonNull(row, "hot_threshold_qps")) d.setHotThresholdQps(asLong(row.get("hot_threshold_qps")));
        if (nonNull(row, "cool_qps")) d.setCoolQps(asLong(row.get("cool_qps")));
        if (nonNull(row, "hot_window")) d.setHotWindow(asLong(row.get("hot_window")));
        if (nonNull(row, "hot_window_slices")) d.setHotWindowSlices(asInt(row.get("hot_window_slices")));
        if (nonNull(row, "max_hot_keys")) d.setMaxHotKeys(asInt(row.get("max_hot_keys")));
        if (nonNull(row, "hot_sync_interval")) d.setHotSyncInterval(asLong(row.get("hot_sync_interval")));
        if (nonNull(row, "hot_cooldown")) d.setHotCooldown(asLong(row.get("hot_cooldown")));
        if (nonNull(row, "coordination")) d.setCoordination(asString(row.get("coordination")));
        if (nonNull(row, "sketch_width_bits")) d.setSketchWidthBits(asInt(row.get("sketch_width_bits")));
        if (nonNull(row, "sketch_depth")) d.setSketchDepth(asInt(row.get("sketch_depth")));
        if (nonNull(row, "hot_report_partitions"))
            d.setHotReportPartitions(asInt(row.get("hot_report_partitions")));
        if (nonNull(row, "hot_report_batch_max"))
            d.setHotReportBatchMax(asInt(row.get("hot_report_batch_max")));
        if (nonNull(row, "candidate_capacity")) d.setCandidateCapacity(asInt(row.get("candidate_capacity")));

        if (nonNull(row, "global_window")) d.setGlobalWindow(asLong(row.get("global_window")));
        if (nonNull(row, "global_hot_qps")) d.setGlobalHotQps(asLong(row.get("global_hot_qps")));
        if (nonNull(row, "global_cool_qps")) d.setGlobalCoolQps(asLong(row.get("global_cool_qps")));
        if (nonNull(row, "global_demote_windows"))
            d.setGlobalDemoteWindows(asInt(row.get("global_demote_windows")));
        if (nonNull(row, "global_stale_windows"))
            d.setGlobalStaleWindows(asInt(row.get("global_stale_windows")));
        if (nonNull(row, "global_client_estimate"))
            d.setGlobalClientEstimate(asInt(row.get("global_client_estimate")));

        if (nonNull(row, "central_ttl")) d.setCentralTtl(asLong(row.get("central_ttl")));
        if (nonNull(row, "central_null_ttl")) d.setCentralNullTtl(asLong(row.get("central_null_ttl")));
        if (nonNull(row, "central_ttl_jitter")) d.setCentralTtlJitter(asDouble(row.get("central_ttl_jitter")));
        if (nonNull(row, "fail_open")) d.setFailOpen(asBool(row.get("fail_open")));
        if (nonNull(row, "allow_no_expiry")) d.setAllowNoExpiry(asBool(row.get("allow_no_expiry")));

        return d;
    }

    // ------------------------------------------------------------------ 转换

    /** Property → 表的行（MyBatis 的 {@code #{}} 从 Map 取 key） */
    private static Map<String, Object> toRow(CacheStrategyProperty p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("namespace", p.getNamespace());
        m.put("description", p.getDescription());
        m.put("version", p.getVersion());
        m.put("localStrategy", p.getLocalStrategy());
        m.put("localMaxSize", p.getLocalMaxSize());
        m.put("localTtl", p.getLocalTtl());
        m.put("localNullTtlDivisor", p.getLocalNullTtlDivisor());
        m.put("versionCheckInterval", p.getVersionCheckInterval());
        m.put("versionJitter", p.getVersionJitter());
        m.put("versionRetryBackoff", p.getVersionRetryBackoff());
        m.put("reconcileBatchSize", p.getReconcileBatchSize());
        m.put("reconcilePartitions", p.getReconcilePartitions());
        m.put("hotThresholdQps", p.getHotThresholdQps());
        m.put("coolQps", p.getCoolQps());
        m.put("hotWindow", p.getHotWindow());
        m.put("hotWindowSlices", p.getHotWindowSlices());
        m.put("maxHotKeys", p.getMaxHotKeys());
        m.put("hotSyncInterval", p.getHotSyncInterval());
        m.put("hotCooldown", p.getHotCooldown());
        m.put("coordination", p.getCoordination());
        m.put("sketchWidthBits", p.getSketchWidthBits());
        m.put("sketchDepth", p.getSketchDepth());
        m.put("hotReportPartitions", p.getHotReportPartitions());
        m.put("hotReportBatchMax", p.getHotReportBatchMax());
        m.put("candidateCapacity", p.getCandidateCapacity());
        m.put("globalWindow", p.getGlobalWindow());
        m.put("globalHotQps", p.getGlobalHotQps());
        m.put("globalCoolQps", p.getGlobalCoolQps());
        m.put("globalDemoteWindows", p.getGlobalDemoteWindows());
        m.put("globalStaleWindows", p.getGlobalStaleWindows());
        m.put("globalClientEstimate", p.getGlobalClientEstimate());
        m.put("centralTtl", p.getCentralTtl());
        m.put("centralNullTtl", p.getCentralNullTtl());
        m.put("centralTtlJitter", p.getCentralTtlJitter());
        m.put("failOpen", p.getFailOpen());
        m.put("allowNoExpiry", p.getAllowNoExpiry());
        return m;
    }

    // ------------------------------------------------------------------ 类型收窄

    private static boolean nonNull(Map<String, Object> row, String column) {
        return Objects.nonNull(row.get(column));
    }

    private static String asString(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static Integer asInt(Object v) {
        return v == null ? null : ((Number) v).intValue();
    }

    private static Long asLong(Object v) {
        return v == null ? null : ((Number) v).longValue();
    }

    private static Double asDouble(Object v) {
        return v == null ? null : ((Number) v).doubleValue();
    }

    /** MySQL 的 TINYINT(1) 可能映射成 Boolean，也可能映射成 Number */
    private static Boolean asBool(Object v) {
        if (v == null) return null;
        if (v instanceof Boolean b) return b;
        return ((Number) v).intValue() != 0;
    }
}
