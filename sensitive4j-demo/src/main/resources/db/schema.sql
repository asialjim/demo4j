-- 演示用表（SQLite 方言）。
--
-- 观察点：name / mobile / id_card / bank_card 存的是 _st: 开头的密文，
-- 而 name_idx / bank_card_idx 存的是盲索引 token。
--
-- 用任何 SQLite 客户端打开 sensitive4j-demo.db 就能看到真实存储：
--   sqlite3 sensitive4j-demo.db "SELECT * FROM demo_user;"
--
-- 注意 AUTOINCREMENT 在 SQLite 里必须搭配 INTEGER PRIMARY KEY 使用，
-- 不能写成 MySQL 那种 BIGINT AUTO_INCREMENT。
CREATE TABLE IF NOT EXISTS demo_user (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    name          VARCHAR(512) NOT NULL,
    name_idx      VARCHAR(512),
    mobile        VARCHAR(512) NOT NULL,
    id_card       VARCHAR(512) NOT NULL,
    bank_card     VARCHAR(512) NOT NULL,
    bank_card_idx VARCHAR(512),
    nickname      VARCHAR(64)
);
