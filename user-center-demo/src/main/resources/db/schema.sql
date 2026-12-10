-- 用户中心表（MySQL 8）
--
-- 观察点：name / mobile / id_card / email 存的是 _st: 开头的密文，
-- 而 name 额外有一列 name_idx 存盲索引 token（支持按姓名模糊查）。
--
-- 只建表，不插数据、不 TRUNCATE。
-- 初始账号（root / root123）由 RootUserInitializer 在启动时幂等创建：
--   root 已存在 → 跳过；不存在 → 通过 UserService.create 走完整加密链路创建。
--
-- 想彻底重来：
--   mysql -h127.0.0.1 -utest -ppassword test -e "DROP TABLE uc_user, cache_strategy;"
--   然后重启应用。
--
-- 用 redis-cli 和 mysql 客户端都能直接看到真实存储：
--   mysql -h127.0.0.1 -utest -ppassword test -e "SELECT * FROM uc_user\G"
--   redis-cli GET 'uc:user:detail::1'

CREATE TABLE IF NOT EXISTS uc_user (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    username   VARCHAR(64)  NOT NULL,
    password   VARCHAR(128) NOT NULL,
    -- 加密列要留足长度：_st: + Base64(明文 + IV + 标签)
    name       VARCHAR(512) NOT NULL,
    name_idx   VARCHAR(1024)         DEFAULT NULL,
    mobile     VARCHAR(512) NOT NULL,
    id_card    VARCHAR(512) NOT NULL,
    email      VARCHAR(512) NOT NULL,
    nickname   VARCHAR(64)           DEFAULT NULL,
    roles      VARCHAR(256)          DEFAULT NULL,
    enabled    TINYINT(1)   NOT NULL DEFAULT 1,
    created_at DATETIME     NOT NULL,
    updated_at DATETIME     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '用户中心';



-- ============================================================
-- 缓存策略表：列与 CacheStrategyProperty 的字段一一对应（驼峰转下划线）
-- ============================================================
--
-- 这张表让"改缓存策略"不需要发版：
--   UPDATE cache_strategy SET central_ttl = 600 WHERE namespace = 'uc:user:detail';
--
-- 下次该 namespace 的策略读取会拿到新值。改 version 会触发本地存储重建。
--
-- 缺失的列（或旧数据里的 NULL）由 CacheBlockTranslator 的默认策略补齐，
-- 所以加新列不需要回填历史数据。
CREATE TABLE IF NOT EXISTS cache_strategy
(
    namespace              VARCHAR(128) NOT NULL PRIMARY KEY COMMENT '命名空间',
    description            VARCHAR(256)          DEFAULT NULL COMMENT '用途说明',
    version                INT                   DEFAULT NULL COMMENT '策略版本号；改了会触发本地存储重建',
    local_strategy         VARCHAR(16)           DEFAULT NULL COMMENT 'NONE / STATIC / DYNAMIC',

    local_max_size         BIGINT                DEFAULT NULL COMMENT '本地最大条目数',
    local_ttl              BIGINT                DEFAULT NULL COMMENT '本地条目存活时长（秒）',
    local_null_ttl_divisor INT                   DEFAULT NULL COMMENT '本地负副本 TTL 倍率',

    version_check_interval BIGINT                DEFAULT NULL COMMENT '对账间隔（秒）',
    version_jitter         BIGINT                DEFAULT NULL COMMENT '对账抖动（秒）',
    version_retry_backoff  BIGINT                DEFAULT NULL COMMENT '对账失败重试退避（秒）',
    reconcile_batch_size   INT                   DEFAULT NULL COMMENT '对账每批 key 数',
    reconcile_partitions   INT                   DEFAULT NULL COMMENT '对账分区数',

    hot_threshold_qps      BIGINT                DEFAULT NULL COMMENT '升热阈值（QPS）',
    cool_qps               BIGINT                DEFAULT NULL COMMENT '降温阈值（QPS）',
    hot_window             BIGINT                DEFAULT NULL COMMENT '热度统计窗口（秒）',
    hot_window_slices      INT                   DEFAULT NULL COMMENT '窗口切片数',
    max_hot_keys           INT                   DEFAULT NULL COMMENT '热 key 上限',
    hot_sync_interval      BIGINT                DEFAULT NULL COMMENT '热度同步间隔（秒）',
    hot_cooldown           BIGINT                DEFAULT NULL COMMENT '冷却时长（秒）',
    coordination           VARCHAR(16)           DEFAULT NULL COMMENT 'LOCAL / GLOBAL',
    sketch_width_bits      INT                   DEFAULT NULL COMMENT '热度草图宽度（比特）',
    sketch_depth           INT                   DEFAULT NULL COMMENT '热度草图层数',
    hot_report_partitions  INT                   DEFAULT NULL COMMENT '热度上报分区数',
    hot_report_batch_max   INT                   DEFAULT NULL COMMENT '热度上报单批上限',
    candidate_capacity     INT                   DEFAULT NULL COMMENT '热 key 候选队列容量',

    global_window          BIGINT                DEFAULT NULL COMMENT '全局热度窗口（秒）',
    global_hot_qps         BIGINT                DEFAULT NULL COMMENT '全局升热阈值（QPS）',
    global_cool_qps        BIGINT                DEFAULT NULL COMMENT '全局降温阈值（QPS）',
    global_demote_windows  INT                   DEFAULT NULL COMMENT '全局降温需连续命中的窗口数',
    global_stale_windows   INT                   DEFAULT NULL COMMENT '全局过期需连续未更新的窗口数',
    global_client_estimate INT                   DEFAULT NULL COMMENT '客户端数量估算',

    central_ttl            BIGINT                DEFAULT NULL COMMENT '中央值存活时长（秒）',
    central_null_ttl       BIGINT                DEFAULT NULL COMMENT '中央负副本存活时长（秒）',
    central_ttl_jitter     DOUBLE                DEFAULT NULL COMMENT '中央 TTL 抖动比例（0~0.5）',
    fail_open              TINYINT(1)            DEFAULT NULL COMMENT '中央不可用时是否降级放行',
    allow_no_expiry        TINYINT(1)            DEFAULT NULL COMMENT '是否允许无过期',

    enabled                TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '关掉后回落到默认策略',
    updated_at             DATETIME              DEFAULT NULL COMMENT '最后修改时间'
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '缓存策略';
