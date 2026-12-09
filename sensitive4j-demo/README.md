# sensitive4j 完整示例

一条数据从数据库到浏览器再回到数据库，全程走完 sensitive4j 的每一层。

## 一条数据的旅程

```text
数据库 demo_user
  │  name = "_st:xxx"                 只有密文
  │  （StoreEncryptInterceptor 解密）
  ▼
实体 UserEntity
  │  name = "张三丰"                   明文
  │
  ├──→ 接口响应  _mask|MODERN|...|张*丰     （SensitiveModule 序列化）
  │      │
  │      ├──→ 浏览器：取第六段显示 张*丰
  │      └──→ 回传：原样回传整个信封
  │             │
  │             ▼ 反序列化解密
  │          实体 name = "张三丰"
  │
  └──→ 日志  _mask|MODERN|...|张*丰     （SensitiveLog）
         │
         └──→ 日志检索方按需解码（不持有密钥）
```

## 启动

```bash
# 1. 装 sensitive4j 到本地仓库
cd ../../sensitive4j
mvn -Dmaven.repo.local=<可写仓库> install -DskipTests

# 2. 打包并启动
cd ../demo4j/sensitive4j-demo
mvn -Dmaven.repo.local=<可写仓库> clean package -DskipTests
java -jar target/sensitive4j-demo-1.0.0-SNAPSHOT.jar
```

打开 <http://localhost:8080/>。

**不需要装任何数据库**——用 H2 内存库，起 JVM 就能跑，退出即清空。

换成 SQLite 也行：`schema.sql` 的 DDL 两者都支持，只需换 `driver-class-name` 与 `url`。

## 三个前端页面

同一份数据、同一个后端、三种环境：

| 页面 | 环境 | 方案 |
|---|---|---|
| `/vanilla.html` | 原生 JS | `maskedField` 绑定输入框 |
| `/vue.html` | Vue 3 | `SensitivePlugin` + `computed` |
| `/react.html` | React 18 | `useSensitive` + `useMemo` |

三个页面做的事完全一样：

1. 从 `/api/users` 拉数据
2. 敏感字段显示成 `138****5678`
3. 点保存时**没改的字段回传原始信封**，改过的回传新值
4. 保存后刷新，只有改过的字段变了

输入框背景变黄表示该字段被改过——这是三个页面共有的视觉提示。

三者的技术选择对比见 [sensitive4j-js 的文档](../../sensitive4j/sensitive4j-js/docs/)，表单处理的差异在这里：

| 环境 | 判断"改没改" |
|---|---|
| 原生 JS | `maskedField(input, envelope).value()` |
| Vue 3 | `computed(() => input === display ? original : input)` |
| React 18 | `useMemo(() => input === display ? original : input, [...])` |

## 看什么

### ① 接口返回的是信封

打开开发者工具 → Network → `/api/users`：

```json
{
  "name": "_mask|MODERN|bm9uY2U|Y2lwaGVy|bWFj|张*丰",
  "mobile": "_mask|MODERN|...|138****5678",
  "idCard": "_mask|MODERN|...|110101********1234",
  "nickname": "zhangsan"
}
```

`nickname` 没标 `@Sensitive`，所以是明文。

### ② 数据库里存的是 `_st:` 密文

访问 <http://localhost:8080/h2-console>：

```text
JDBC URL: jdbc:h2:mem:sensitive4j
User:     sa
密码:     留空

SELECT * FROM demo_user;
```

`name` / `mobile` / `id_card` / `bank_card` 都是 `_st:` 开头的密文。
`name_idx` / `bank_card_idx` 是盲索引 token（空格分隔的定长字符串）。

### ③ 日志里也是信封

后端控制台：

```text
创建用户: {"name":"_mask|MODERN|...|张*丰","mobile":"_mask|MODERN|...|138****5678",...}
```

用 `grep 13812345678` 搜不到明文——它从头到尾没进过日志。

### ④ 盲索引的必要性

这是最直观的一个演示：

```bash
curl -G --data-urlencode 'keyword=三丰' \
  http://localhost:8080/api/users/fuzzy-search
```

```json
{
  "keyword": "三丰",
  "tokens": [" O9w0EN9b "],
  "byPlainIds": [],        ← 用明文查：0 条
  "byIndexIds": [1]        ← 用盲索引 token 查：有结果
}
```

**同一个关键词，用明文查不到，用 token 查得到。** 因为 `name` 列存的是密文，`name_idx` 列存的是 token。

### ⑤ 信封能还原

```bash
# 取一条的信封
ENVELOPE=$(curl -s http://localhost:8080/api/users \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)[0]["mobile"])')

# 还原
curl -X POST http://localhost:8080/api/users/reveal \
  -H 'Content-Type: application/json' \
  -d "{\"envelope\":\"$ENVELOPE\"}"
```

```json
{
  "plaintext": "13812345678",
  "mask": "138****5678",
  "isEnvelope": "true"
}
```

这个接口只为演示。**实际业务里不该在接口层暴露解密能力**——它属于日志检索方，独立服务、独立权限。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/users` | 列表 |
| GET | `/api/users/{id}` | 详情 |
| POST | `/api/users` | 新增 |
| PUT | `/api/users/{id}` | 更新 |
| DELETE | `/api/users/{id}` | 删除 |
| GET | `/api/users/fuzzy-search?keyword=X` | 盲索引对照 |
| POST | `/api/users/reveal` | 演示信封还原 |
| GET | `/api/users/mask-demo?value=X&type=ChineseMobilePhone` | 在线脱敏 |

## 代码导读

```text
src/main/java/com/asialjim/demo4j/sensitive4j/
├── SensitiveDemoApplication.java   入口
├── po/UserEntity.java              两个注解各管一层
├── mapper/UserMapper.java          SQL 完全不感知加密
├── service/UserService.java        业务代码拿到的都是明文
├── web/UserController.java         REST 接口
└── MyBatisConfig.java              手工装配，把拦截器挂上
```

**`UserEntity` 是重点**：

```java
@Sensitive(SensitiveType.ChineseName)      // 接口层：_mask 信封
@StoreEncrypt(searchable = true)           // 数据库：_st: 密文 + 盲索引
private String name;
```

**`UserMapper` 里看不到任何加密代码**：

```java
@Insert("INSERT INTO demo_user (name, ...) VALUES (#{name}, ...)")
int insert(UserEntity user);
```

`#{name}` 拿到的是拦截器加密后的密文——业务代码写的是 `name`，落库的是 `_st:xxx`。

## 配置

```yaml
sensitive:
  encrypt:
    mode: MODERN
    keys:
      - mode: MODERN
        enc-key: c2Vuc2l0aXZlNGotZGVtby1lbmNyeXB0aW9uLWtleS0=
```

**这个密钥是硬编码的，只为让 demo 直接跑起来。** 生产环境必须从环境变量或密钥管理注入——整个体系的安全强度都取决于这一件事。

## 不用 Spring Boot 3 的 mybatis-spring-boot-starter

`mybatis-spring-boot-starter` 目前没有适配 Spring Boot 4 的版本，所以 `MyBatisConfig` 里手工装配 `SqlSessionFactory`。

代价是要自己把 `StoreEncryptInterceptor` 挂上：

```java
factory.setPlugins(interceptors);
```

用 starter 的话这一步是自动的。
