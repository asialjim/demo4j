# demo4j 的组织方式

## 定位

`demo4j` 不是库，是**可运行示例集**。

它存在的理由：库的 README 里贴代码片段，读者能看懂但不能跑。示例仓库提供"`java -jar` 之后能在浏览器里看到效果"的完整体验。

## 为什么单独一个仓库

示例依赖的东西和库本身的依赖不同：

| | 库 | 示例 |
|---|---|---|
| 依赖 | 只依赖必要的（`standard4j` 零依赖、`util4j` 少量） | MySQL、Redis、MyBatis、前端 CDN |
| 构建 | `mvn test` 几秒 | 需要中间件就绪 |
| 发布 | 有 artifact | 不发布 |

如果把示例放进库的仓库：

- 库的 CI 要起 Redis 和 MySQL
- `mvn install` 会构建一堆用不到的模块
- 库的 `pom.xml` 要为示例引入测试范围的依赖

分开后，库保持轻量，示例想怎么依赖就怎么依赖。

## 目录结构

```text
demo4j/                          packaging=pom，四个 demo 的父工程
├── pom.xml
├── user-center-demo/            三库整合（cache4j + sensitive4j + web4j）
├── cache4j-demo/
│   └── cache4j-spring-starter-caffeine-redis-demo/     Spring Boot 应用
├── web4j-demo/
│   ├── web4j-demo-common/         共用 DTO 与工具
│   ├── web4j-mvc-demo/            只引 web4j-spring-mvc-starter
│   ├── web4j-security-demo/       只引 web4j-spring-security-starter
│   └── web4j-shiro-demo/          只引 web4j-spring-shiro-starter
└── sensitive4j-demo/
    └── src/main/
        ├── java/.../sensitive4j/  应用代码
        └── resources/static/      三个前端页面 + 库文件
```

`demo4j/` 是**聚合工程**：根 `pom.xml` 继承 `spring-boot-starter-parent`，四个 demo 以它为 parent。

```text
demo4j/                          packaging=pom
├── pom.xml                      统一 Java 版本、Boot 版本、各库 SNAPSHOT 版本
├── cache4j-demo/                parent=demo4j
├── web4j-demo/                  parent=demo4j
├── sensitive4j-demo/            parent=demo4j
└── user-center-demo/            parent=demo4j
```

根 pom 里统一的东西：

```xml
<java.version>17</java.version>
<cache4j.version>1.0.0-SNAPSHOT</cache4j.version>
<standard4j.version>1.0.0-SNAPSHOT</standard4j.version>
```

### 为什么做聚合

**① 一次构建全部。** 不用挨个目录 `cd` 进去跑：

```bash
cd demo4j && mvn install -DskipTests
```

**② 版本只改一处。** 四个 demo 引的 `cache4j` / `sensitive4j` / `web4j` SNAPSHOT 版本写在根 pom 的 `<properties>` 里，升级时不用逐个改。

**③ 构建顺序由 Maven 排。** `web4j-demo-common` 被三个应用依赖，聚合工程里 Maven 自己保证先构建它。

### 代价

聚合意味着**共享 Spring Boot 版本**——某个 demo 想单独用别的版本就做不到。

当前四个 demo 都跑在 Boot 4.2.0 上，没有这个需求；真出现了再拆分（把它的 `<parent>` 换回 `spring-boot-starter-parent` 即可，其他 demo 不受影响）。

另一个代价：`mvn install` 会构建全部 demo。`-DskipTests` 只跳过测试，**不跳过编译**——但四个 demo 都只是 Spring Boot 应用，编译不需要 MySQL / Redis 就绪。

## 四个示例

### 都是 Spring Boot 应用

即使 `cache4j` 和 `web4j` 都有"不用 Spring"的用法，示例统一用 Boot——因为大多数使用者会用 Boot，示例应该贴近主流场景。

不用 Spring 的用法见各库的文档。

### 都自带可观测的入口

| 示例 | 入口 |
|---|---|
| `cache4j-demo` | Web 页面，点按钮看缓存行为 |
| `web4j-demo` | REST 接口 + `curl` 脚本 |
| `sensitive4j-demo` | 三个前端页面 + API |

不是"跑起来没报错就算成功"——每个示例都有明确的验证方式。

### 都用最小的中间件

| 示例 | 中间件 | 理由 |
|---|---|---|
| `user-center-demo` | Redis + MySQL | 三个库整合，`cache4j` 和 `web4j` 都要 Redis，脱敏要 MySQL |
| `cache4j-demo` | Redis + MySQL | 缓存库必须有 Redis；MySQL 演示真实的读库场景 |
| `web4j-demo` | Redis | `SessionStore` 的 Redis 实现，演示真实的多实例场景 |
| `sensitive4j-demo` | 无（SQLite 文件） | 库文件能直接用客户端打开看密文，比内存库更有说服力 |

`web4j` 的 `SessionStore` 在示例里用 Redis 实现——三个应用共享会话，能演示"在 A 应用登录、B 应用认出来"这类真实场景。

## 依赖管理

四个示例依赖的库 SNAPSHOT（版本统一在根 pom 的 `<properties>` 里）：

```text
cache4j-demo      →  cache4j 1.0.0-SNAPSHOT
web4j-demo        →  web4j 1.0.0-SNAPSHOT
sensitive4j-demo  →  sensitive4j 1.0.0-SNAPSHOT
user-center-demo  →  cache4j + sensitive4j + web4j 三者都用
```

`user-center-demo` 是唯一同时依赖三个库的示例——它要验证的正是「三者交界处」。

**必须先 `mvn install` 对应的库**，否则示例构建失败（找不到 SNAPSHOT）。

如果改了库的代码，示例侧要 `mvn -U` 强制更新 SNAPSHOT——否则 Maven 会用本地仓库里的旧 jar，表现为"改了没生效"。

## 技术选型

| 决策 | 选择 | 理由 |
|---|---|---|
| Spring Boot 版本 | 各示例独立决定 | 库的兼容性要求不同 |
| 数据访问 | MyBatis（`cache4j-demo`）/ MyBatis + 手工装配（`sensitive4j-demo`） | 演示拦截器、加密等能力 |
| 数据库 | MySQL（`cache4j-demo`）/ SQLite（`sensitive4j-demo`） | 前者演示真实场景，后者可离线 |
| 前端 | 原生 ES 模块，零构建 | 演示库的"零依赖"特性 |
| 视图 | 静态 HTML | 不需要模板引擎 |

### 为什么 `sensitive4j-demo` 手工装配 MyBatis

`mybatis-spring-boot-starter` 还没有适配 Spring Boot 4 的版本。示例用 `MyBatisConfig` 手工装配 `SqlSessionFactory`。

代价是要自己把 `StoreEncryptInterceptor` 挂上：

```java
factory.setPlugins(interceptors);
```

漏了这一步加密完全不生效，而且**不会报错**——数据以明文入库。示例里显式做了这件事，也把这个坑写进了注释。

### 为什么前端不用构建工具

`sensitive4j-js` 是零依赖的 ES 模块，可以直接被浏览器加载：

```html
<script type="module">
  import { maskedField } from '/lib/sensitive4j/index.js';
</script>
```

引入 webpack / vite 会让示例多一层构建步骤，且掩盖了"这个库不需要构建"这个事实。

Vue 和 React 走 CDN + importmap，同样不需要 `npm install`。

**一个例外**：Vue 必须用**完整版**（含模板编译器），不能用 runtime-only。`esm.sh/vue` 默认给的是 runtime-only，用它会导致页面白屏。示例里把完整版下载到了 `static/lib/` 本地，不走 CDN。

## 相关文档

- [cache4j 文档](../../cache4j/docs/) — 两层缓存的设计
- [web4j 文档](../../web4j/docs/) — MVC / Security / Shiro
- [sensitive4j 文档](../../sensitive4j/docs/) — 脱敏与加密
