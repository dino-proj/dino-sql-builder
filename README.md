<div align="center">
  <div><img src="./.assets/intro.svg" style="max-height:300px"  /></div>
</div>

## 🦖 Dino Sql Builder

Dino Sql Builder 是一个轻量级、类型安全的 Java SQL 构建工具，专为提升开发效率而设计。通过流畅的链式 API 和智能的方言系统，让 SQL 构建变得优雅而简单。

[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](./LICENSE)
[![Java](https://img.shields.io/badge/Java-17%2B-orange.svg)](https://www.oracle.com/java/)

---

## ✨ 核心特性

- **⛓️ 链式调用** - Fluent API，`build()` 一次生成不可变的 SQL 与参数
- **🔒 安全默认值** - 值一律参数绑定；`?` 与参数数量不一致立即报错；空 `IN` 不会变成全表；无 WHERE 的 UPDATE/DELETE 默认拒绝；LIKE 自动转义；排序字段校验；JSON 路径参数化
- **🎯 功能完整** - SELECT / INSERT / UPDATE / DELETE、子查询、CTE、UNION、窗口函数、CASE WHEN、行锁、Upsert、RETURNING
- **🌐 多数据库** - 内置 MySQL、MariaDB、PostgreSQL 方言，按数据库版本适配语法
- **🪶 零依赖** - 纯 Java 17，无第三方运行时依赖

---

## 📦 安装

### Maven

```xml
<dependency>
  <groupId>cn.dinodev</groupId>
  <artifactId>dino-sql-builder</artifactId>
  <version>4.0</version>
</dependency>
```

### Gradle

```gradle
implementation 'cn.dinodev:dino-sql-builder:4.0'
```

从 3.x 升级请阅读 [MIGRATION.md](./MIGRATION.md)。

---

## 🚀 快速开始

```java
// 方言：从连接自动识别（MySQL、MariaDB、PostgreSQL），或以版本号直接创建
Dialect dialect = Dialect.fromConnection(connection);
Dialect mysql = new MysqlDialect(8, NamingConversion.ofSnake());
Dialect pg = new PostgreSQLDialect(16, NamingConversion.ofSnake());
Dialect maria = new MariaDBDialect(10, 6, NamingConversion.ofSnake());

SqlFragment query = SelectSqlBuilder.create(dialect, "users")
    .columns("id", "name", "email")
    .eq("status", 1)
    .gt("age", 18)
    .orderByDesc("created_at")
    .limit(10)
    .build();

query.sql();     // SELECT id, name, email FROM users WHERE status = ? AND age > ? ORDER BY created_at DESC LIMIT 10
query.params();  // [1, 18]

jdbcTemplate.query(query.sql(), rowMapper, query.params().toArray());
```

`build()` 返回不可变的 `SqlFragment`，可缓存、可跨线程传递；构建器本身可变且非线程安全。
`getSql()` / `getParams()` 是 `build()` 的便捷方法，每次调用都会重新生成。

---

## 📖 使用示例

### SELECT

#### JOIN、分组与聚合

```java
SelectSqlBuilder.create(dialect, "orders", "o")
    .column("o.user_id")
    .columnRawAs("COUNT(*)", "order_count")                          // 表达式列只能用 xxxRaw
    .columnRawAs("SUM(o.amount)", "total")
    .leftJoin("users", "u", "u.id", "o.user_id")                     // ON u.id = o.user_id（列名校验）
    .leftJoinRaw("levels", "l", "l.id = u.level_id AND l.status = ?", 1)  // 复杂 ON：原样拼接，值用 ? 绑定
    .eq("o.status", "completed")
    .groupBy("o.user_id")
    .havingCount(Oper.GT, 5)              // HAVING COUNT(*) > ?
    .havingSum("o.amount", Oper.GTE, 1000)
    .orderByDesc("total")
    .page(2, 20);                         // LIMIT 20 OFFSET 20
```

#### 子查询（生成时才求值）

```java
SelectSqlBuilder paid = SelectSqlBuilder.create(dialect, "orders").column("user_id").eq("status", "paid");

SelectSqlBuilder.create(dialect, "users")
    .in("id", paid)                       // id IN (SELECT user_id FROM orders WHERE status = ?)
    .exists(SelectSqlBuilder.create(dialect, "logins").columnRaw("1").whereRaw("logins.uid = users.id"));

SelectSqlBuilder.create(paid, "p").eq("p.user_id", 1);            // FROM 子查询
SelectSqlBuilder.create(dialect, "users", "u")
    .leftJoin(paid, "p", "p.user_id", "u.id");                    // JOIN 子查询
```

所有子查询（`in/exists/from/join/with/union/column/setQuery/select`）都在外层 `build()` 时才生成，
因此之后对子查询的修改会生效；集合参数则在调用时复制。

#### UNION 与 CTE

```java
SelectSqlBuilder admins = SelectSqlBuilder.create(dialect, "users").columns("name").eq("type", "admin");
SelectSqlBuilder top = SelectSqlBuilder.create(dialect, "customers").columns("name").orderByDesc("score").limit(10);
admins.unionAll(top);
// SELECT name FROM users WHERE type = ? UNION ALL (SELECT name FROM customers ORDER BY score DESC LIMIT 10)

SelectSqlBuilder.create(dialect, "user_orders")
    .with("user_orders", SelectSqlBuilder.create(dialect, "orders")
        .column("user_id").columnRawAs("COUNT(*)", "cnt").groupBy("user_id"))
    .gt("cnt", 10);
```

#### CASE WHEN 与窗口函数

```java
SelectSqlBuilder.create(dialect, "employees")
    .columns("id", "name")
    .column(CaseWhen.create()
        .when("salary", Oper.GTE, 50000).then("high")
        .when("salary", Oper.GTE, 20000).then("mid")
        .orElse("low"), "level")
    .columnOverRaw("ROW_NUMBER()", WindowSpec.over().partitionBy("dept_id").orderByDesc("salary"), "rn");
// SELECT id, name, (CASE WHEN salary >= ? THEN ? WHEN salary >= ? THEN ? ELSE ? END) AS level,
//        ROW_NUMBER() OVER (PARTITION BY dept_id ORDER BY salary DESC) AS rn FROM employees
```

#### 排序

```java
builder.orderBy(sortField, ascending)            // 列名必须是简单标识符（如 t.create_at，或方言引号段 `order` / "order"），可直接使用前端传入的字段
    .orderByDesc("created_at", "id")
    .orderBy("score", false, NullsOrder.NULLS_LAST)  // MySQL 自动以 score IS NULL 排序模拟
    .orderByRaw("FIELD(status, 'A', 'B')");       // 原始表达式，原样拼接，只能传入可信字符串
```

#### 行锁

```java
SelectSqlBuilder.create(dialect, "jobs").eq("status", "pending").limit(10).forUpdateSkipLocked();
// ... LIMIT 10 FOR UPDATE SKIP LOCKED
// 另有 forUpdate()、forUpdateNoWait()、forShare()；MySQL 5.x 共享锁为 LOCK IN SHARE MODE
```

#### 分页计数

```java
SelectSqlBuilder query = SelectSqlBuilder.create(dialect, "users").columns("id", "name").eq("status", 1)
    .orderByDesc("id").limit(20, 40);

SqlFragment count = query.buildCount();   // SELECT count(1) AS cnt FROM users WHERE status = ?   [1]
```

计数 SQL 去掉 ORDER BY、LIMIT 与行锁；含 `DISTINCT`、`GROUP BY`、`UNION` 或表达式列时自动包装为子查询。

### WHERE 条件

```java
builder
    .eq("status", 1)                          // status = ?
    .eq("deleted_at", null)                   // deleted_at IS NULL
    .ne("type", 0)                            // type <> ?
    .gte("score", 60).lt("price", 100)
    .in("category_id", List.of(1, 2, 3))      // category_id IN (?, ?, ?)
    .notIn("status", List.of(0, -1))
    .between("age", 18, 65)                   // age BETWEEN ? AND ?（任一端为 null 时退化为 >= / <=）
    .notBetween("price", 0, 10)
    .like("name", "张")                        // name LIKE ?            参数 %张%
    .startsWith("code", "A_")                 // code LIKE ? ESCAPE '!' 参数 A!_%
    .isNotNull("email")
    .whereRaw("DATE(created_at) = ?", "2024-01-01");   // 任意表达式只能用 xxxRaw
```

#### 空值、空集合与可选条件

| 调用 | 结果 |
|---|---|
| `eq(col, null)` / `ne(col, null)` | `col IS NULL` / `col IS NOT NULL` |
| `gt/gte/lt/lte(col, null)` | 抛出 `IllegalArgumentException`，可选条件用 `gtIfNotNull` 等 |
| `in(col, 空集合或 null)` | `1 = 0`（恒假，不会查询/删除全表） |
| `inIfNotEmpty(col, 空集合)` | 忽略 |
| `notIn(col, 空集合)` | 忽略 |
| `like/startsWith/endsWith/regexp(col, null 或空白)` | 忽略 |
| 原始表达式 `?` 数量与参数不一致 | 立即抛出 `IllegalArgumentException` |

```java
builder
    .eqIfNotNull("name", name)                 // name 为 null 时不添加
    .eqIfNotBlank("code", code)
    .like("email", keyword)                    // keyword 为空白时不添加
    .when(onlyVip, b -> b.eq("level", "VIP").orderByDesc("score"));   // 任意条件块
```

#### AND / OR：anyOf / allOf 分组

链式条件一律以 AND 连接；OR 只能写在分组里，连接符属于分组而不是单个条件，因此不存在 AND / OR 混排的优先级问题：

```java
builder.eq("status", 1)
    .anyOf(g -> g.eq("type", "A")
                 .allOf(h -> h.eq("vip", true).gt("score", 90)));
// WHERE status = ? AND (type = ? OR (vip = ? AND score > ?))

builder.anyOf(g -> g.like("name", kw).like("code", kw));   // kw 为空白时整个分组被忽略
// WHERE (name LIKE ? OR code LIKE ?)

builder.scopeEq("tenant_id", tenantId).scope("status", Oper.NE, "deleted").anyOf(g -> g.eq("a", 1).eq("b", 2));
// WHERE tenant_id = ? AND status <> ? AND (a = ? OR b = ?)
```

- `anyOf` 生成 `(c1 OR c2 ...)`，`allOf` 生成 `(c1 AND c2 ...)`，可任意嵌套；组内可用所有条件方法（含 `like`、`xxxIfNotNull`、`when`、`whereRaw`）。
- 被跳过的条件不参与分组；分组为空时忽略，只有一个条件时不加括号。
- 多个条件中，原始表达式（`whereRaw`）自动加括号，避免优先级错误。
- `scope` / `scopeEq` / `scopeRaw` 始终 AND 在最前，分组内的 OR 无法绕过，适用于租户隔离、逻辑删除；分组内不允许使用 scope。
- HAVING 同理：`havingCount/havingSum/...` 以 AND 连接，OR 写在 `havingAnyOf(h -> h.sum("amount", Oper.GTE, 1000).count(Oper.GT, 20))` 里。

### INSERT

```java
InsertSqlBuilder.create(dialect, "users")
    .set("name", "张三")
    .setRaw("status", "UPPER(?)", "active")    // 列名校验，表达式原样拼接
    .setNow("created_at")                      // CURRENT_TIMESTAMP
    .setIfNotNull("nickname", nickname)
    .setIfNotBlank("email", email);

InsertSqlBuilder.create(dialect, "users")      // 批量
    .columns("name", "age")
    .values("张三", 25)
    .values("李四", 30);
// INSERT INTO users (name, age) VALUES (?, ?), (?, ?)

InsertSqlBuilder.create(dialect, "archive")    // INSERT ... SELECT
    .columns("id", "name")
    .select(SelectSqlBuilder.create(dialect, "users").columns("id", "name").lt("last_login", cutoff));

InsertSqlBuilder.create(pg, "users")           // Upsert + RETURNING
    .set("id", 1).set("name", "张三")
    .onConflictDoUpdate(List.of("id"))         // 默认更新除冲突列外的所有列
    .returning("id");
// PostgreSQL: ... ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name RETURNING id
// MySQL:      ... ON DUPLICATE KEY UPDATE name = VALUES(name)（MySQL 不支持 RETURNING）
```

### UPDATE

```java
UpdateSqlBuilder.create(dialect, "products")
    .set("name", "新名称")                     // name = ?
    .setIfNotNull("price", price)
    .increment("view_count")                   // view_count = view_count + ?
    .multiply("score", new BigDecimal("0.9"))  // 数值一律参数绑定；同一列只能赋值一次
    .increment("version")                      // version = version + ?
    .eq("id", 100);

UpdateSqlBuilder.create(mysql, "orders", "o")  // MySQL：JOIN 更新
    .innerJoin("users", "u", "o.user_id", "u.id")
    .set("o.status", "vip")
    .eq("u.level", "VIP");

UpdateSqlBuilder.create(pg, "orders", "o")     // PostgreSQL：FROM 更新 + RETURNING
    .set("status", "vip")
    .from("users", "u")
    .whereRaw("o.user_id = u.id")
    .eq("u.level", "VIP")
    .returning("o.id");

UpdateSqlBuilder.create(pg, "users")           // JSON：路径与键一律参数绑定
    .jsonb("profile", ops -> ops
        .merge("{\"vip\": true}")
        .setPath(JsonPath.of("address", "city"), "\"上海\"")
        .removeKey("temp"))
    .eq("id", 1);
```

### DELETE

```java
DeleteSqlBuilder.create(dialect, "logs").lt("created_at", cutoff).limit(1000);   // LIMIT 仅 MySQL
DeleteSqlBuilder.create(pg, "sessions").eq("user_id", 1).returning("id");
```

### 安全护栏：禁止误更新/误删全表

没有 WHERE 条件时（`scope` 不计入），`UpdateSqlBuilder` 与 `DeleteSqlBuilder` 的 `build()` 抛出
`IllegalStateException`。确需操作全表时显式调用 `allowFullTable()`：

```java
DeleteSqlBuilder.create(dialect, "tmp_import").allowFullTable();
```

### 标识符校验与 xxxRaw

所有接收表名、别名、列名的方法（`from`、`xxxJoin`、`column/columns`、`eq/in/like/...`、`scope`、`groupBy`、`orderBy`、
`set`、`returning`、`onConflictDoUpdate`、`WindowSpec.partitionBy` 等）都按标识符校验：只接受 `name`、`t.name`、
方言引号段（MySQL `` `order` ``、PostgreSQL `"order"`），SELECT/RETURNING 另允许 `*` 与 `t.*`；不合法时抛出
`IllegalArgumentException`。因此这些参数即使来自外部输入也不会造成注入。

需要函数、运算、复杂 ON 条件等任意 SQL 时，只能使用名称以 `Raw` 结尾的方法，它们原样拼接，**只能传入可信字符串**：

| 用途 | Raw 方法 |
|---|---|
| WHERE / 作用域 | `whereRaw`、`existsRaw`、`notExistsRaw`、`scopeRaw` |
| SELECT 列 | `columnRaw`、`columnRawAs`、`columnOverRaw` |
| JOIN ON | `innerJoinRaw`、`leftJoinRaw`、`rightJoinRaw`、`fullJoinRaw` |
| GROUP BY / HAVING / ORDER BY | `groupByRaw`、`havingRaw`、`HavingGroup.raw`、`orderByRaw` |
| 赋值 | `setRaw(column, expr, params...)`（列名仍校验） |
| CASE / 窗口 | `CaseWhen.whenRaw/thenRaw/orElseRaw`、`WindowSpec.partitionByRaw/orderByRaw/frameRaw` |

值永远参数绑定（包括 Raw 表达式中的 `?`），LIKE 值自动转义，JSON 路径与键参数绑定。

单条语句的绑定参数超过方言上限（默认 65535）时，`build()` 会提前抛出异常。PostgreSQL 的 `?` 运算符（如 jsonb 键存在）请写成 `??`。

---

## 🎨 方言

| 能力 | MySQL | MariaDB | PostgreSQL |
|---|---|---|---|
| 分页 | `LIMIT n OFFSET m`（只有 OFFSET 时使用最大 LIMIT） | 同 MySQL | `LIMIT n OFFSET m` / `OFFSET m` |
| `typeCast(expr, type)` | `CAST(expr AS type)` | 同 MySQL | `expr::type` |
| 正则 | `REGEXP` | `REGEXP` | `~` |
| `NULLS FIRST/LAST` | 以 `col IS NULL` 排序模拟 | 同 MySQL | 原生 |
| WITH（CTE） | 8.0+ | 10.2+ | ✅ |
| FULL JOIN | ❌ | ❌ | ✅ |
| 多表更新 | `UPDATE ... JOIN` | `UPDATE ... JOIN` | `UPDATE ... FROM` |
| Upsert | `ON DUPLICATE KEY UPDATE` | 同 MySQL | `ON CONFLICT ... DO UPDATE / DO NOTHING` |
| INSERT 中的 WITH | `INSERT INTO t (...) WITH ... SELECT` | 同 MySQL | `WITH ... INSERT` |
| ARRAY 值 `setArray` | ❌ | ❌ | ✅ |
| RETURNING | ❌ | ❌（仅 INSERT/DELETE 支持，统一不启用） | ✅ |
| UPDATE/DELETE LIMIT | ✅ | ✅ | ❌ |
| 行锁 | `FOR UPDATE`；8.0+ `NOWAIT` / `SKIP LOCKED` / `FOR SHARE` | 共享锁 `LOCK IN SHARE MODE`；10.3+ `NOWAIT`，10.6+ `SKIP LOCKED` | 全部支持 |
| JSON 写入值 | `CAST(? AS JSON)` | `JSON_EXTRACT(?, '$')` | `?::jsonb` |
| 序列 | ❌ | 10.3+ `NEXTVAL(seq)` | `nextval('seq')` |
| 版本特性 | — | — | 12+ CTE 物化提示，13+ `gen_random_uuid()`，18+ `uuidv7()`，19+ `GROUP BY ALL` |

`Dialect.fromConnection` 能识别通过 MySQL 驱动连接的 MariaDB（版本串形如 `5.5.5-10.6.12-MariaDB`）。

标识符引用：`dialect.quoteIdentifier("t.user")` → `` `t`.`user` `` / `"t"."user"`，会转义内嵌引号。

### 命名转换

构建器**不会**自动转换列名（列参数可能是任意表达式），需要时显式调用：

```java
NamingConversion naming = dialect.namingConversion();
builder.eq(naming.convertColumnName("userName"), "张三");   // Snake: user_name = ?
```

| 实现 | 示例 |
|---|---|
| `NamingConversion.ofSnake()` | `userName` → `user_name` |
| `NamingConversion.ofCamel()` | `user_name` → `userName` |
| `NamingConversion.ofNop()` | 不转换 |

---

## 🧪 测试

```bash
mvn -B clean verify                       # 测试 + JaCoCo（整体行覆盖率 ≥ 90%）
mvn test -Dtest=SelectSqlBuilderTest      # 单个测试类
```

---

## 🤝 贡献指南

欢迎提交 [Issue](https://github.com/dino-proj/dino-sql-builder/issues) 与 Pull Request。开发约定见 [AGENTS.md](./AGENTS.md)。

---

## 📝 更新日志

### v4.0

全新的 API 与实现，与 3.x 不兼容，升级说明见 [MIGRATION.md](./MIGRATION.md)。

- **一致性**：`build()` 返回不可变 `SqlFragment`，SQL 与参数同一次渲染生成；子查询统一延迟求值
- **安全**：空 `IN` 为 `1 = 0`；`eq(null)` 为 `IS NULL`；无 WHERE 的 UPDATE/DELETE 默认拒绝；原始表达式校验占位符数量；
  LIKE 自动转义；按列名排序的方法校验标识符；JSON 路径参数化；标识符引用转义；绑定参数上限检查；内部状态不再公开
- **新功能**：MariaDB 方言、JOIN ON 参数绑定、批量 `values`、`INSERT ... SELECT`、Upsert、`RETURNING`、UPDATE/DELETE `LIMIT`、行锁、`CaseWhen`、
  `WindowSpec`、子查询 JOIN、`anyOf/allOf`、`scope/scopeEq`、`when(...)`、`notBetween`、`buildCount()`
- **修复**：只有 OFFSET 时被忽略、`USING` / `NATURAL JOIN` 语法错误、MySQL 不支持 `NULLS FIRST/LAST`、
  HAVING / 原始表达式优先级、JSON 链式参数错位、数值以 `double.toString` 拼接、命名缓存非线程安全等
- **工程化**：插件版本固定、`Automatic-Module-Name: cn.dinodev.sql`、doclint、PR CI（JDK 17 / 21）

### v3.1

- `between` 支持 Supplier 提供的数组

### v3.0

- 基于 clause 接口的全新构建器实现

---

## 🔗 相关链接

- [官方文档](https://dinodev.cn/dino-sql-builder/)
- [GitHub 仓库](https://github.com/dino-proj/dino-sql-builder)
- [问题反馈](https://github.com/dino-proj/dino-sql-builder/issues)

---

## 📄 许可证

本项目采用 [Apache-2.0](./LICENSE) 开源许可证。

---

## 🫶 引用

如果本项目对您的研究或工作有帮助，请考虑引用：

```bibtex
@misc{Dino-Sql-Builder,
  author = {Cody Lu},
  title = {Dino-Sql-Builder: A Type-Safe SQL Builder for Java},
  year = {2024},
  publisher = {GitHub},
  journal = {GitHub Repository},
  howpublished = {\url{https://github.com/dino-proj/dino-sql-builder}}
}