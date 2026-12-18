# 从 3.x 迁移到 4.0

4.0 重新设计了 API，与 3.x 不兼容。下表列出常见写法的对应关系。

## 构建与输出

| 3.x | 4.0 |
|---|---|
| `getSql()` + `getParams()` | `build()` 返回不可变 `SqlFragment(sql, params)`（`getSql/getParams` 仍可用，但每次调用都会重新生成） |
| `getCountSql()` + `getParams()` | `buildCount()`（参数与计数 SQL 一致） |
| 子查询在调用时求值（`in/exists/setSubQuery`）或生成时求值（`with/union/from`） | 一律在外层 `build()` 时求值 |

## 方言

| 3.x | 4.0 |
|---|---|
| `new MysqlDialect(metaData, naming)` / `new PostgreSQLDialect(metaData, naming)` | `new MysqlDialect(majorVersion, naming)`、`Dialect.of(metaData, naming)`、`Dialect.fromConnection(conn)` |
| MariaDB 使用 `MysqlDialect` | `new MariaDBDialect(major, minor, naming)`；`fromConnection` 自动识别 |
| `NamingConversition` / `CamelNamingConversition` / `SnakeNamingConversition` | `NamingConversion` / `CamelNamingConversion` / `SnakeNamingConversion` |
| `namingConversition()` | `namingConversion()` |
| `quoteTableName` / `quoteColumnName` | `quoteIdentifier`（逐段引用并转义内嵌引号） |
| `supportUUID()` / `getSelectUUIDSql()` / `supportSequence()` | `supportsUuid()` / `getSelectUuidSql()` / `supportsSequence()` |
| `isCompatible(metaData)` | 已移除，使用 `Dialect.of(...)` |

## WHERE

| 3.x | 4.0 |
|---|---|
| `xxxIf(boolean, ...)`（`eqIf`、`inIf`、`likeIf`、`whereIf`……） | `when(condition, b -> b.xxx(...))` |
| `eq(col, v, Logic.OR)` 等 `Logic` 重载；`Logic` 枚举；`or(...)` / `and(...)` 平铺连接 | 链式条件一律 AND；OR 写在分组里：`anyOf(g -> g.eq(a, 1).eq(b, 2))` 生成 `(a = ? OR b = ?)`，`allOf(...)` 生成 AND 分组，可嵌套；`Logic` 已不再公开 |
| `andGroup(...)` / `orGroup(...)` | `allOf(...)` / `anyOf(...)`（分组整体总是以 AND 连接到外层） |
| `likeIfNotNull` / `likeIfNotBlank` 等 | `like(...)` 本身忽略 null / 空白值 |
| `startWith` / `endWith` | `startsWith` / `endsWith` |
| `between(col, () -> array)` | `between(col, begin, end)` / `between(col, Range)` |
| `any(col, sub)` | `in(col, sub)` |
| `in(col, 空集合)` 被忽略（可能查询/删除全表） | 生成 `1 = 0`；可选过滤用 `inIfNotEmpty` |
| `eq(col, null)` 生成 `col = ?` | 生成 `col IS NULL` |
| 空白 LIKE 在 OR 模式下为 `1 = 1` | 一律忽略 |
| `where("a = ?")` 未传参数也能生成 | `?` 数量与参数不一致立即抛异常 |
| `where(expr, params)` / `and(expr, params)` / `or(expr, params)` | `whereRaw`；OR 写成 `anyOf(g -> g.whereRaw(...))` |
| `exists(String)` / `notExists(String)` | `existsRaw` / `notExistsRaw` |
| `scope(expr, params)` | `scopeRaw(expr, params)`；新增类型化 `scope(col, Oper, v)` |
| 列名参数原样拼接 | 所有列名按标识符校验，传表达式抛 `IllegalArgumentException` |

## SELECT

| 3.x | 4.0 |
|---|---|
| `columns(CharSequence...)`、`columnAs(expr, alias)` | `columns(String...)`、`column(col, alias)`（标识符）；表达式用 `columnRaw(expr)` / `columnRawAs(expr, alias)` |
| `columnCount/columnSum/columnAvg/...` | `columnRawAs("SUM(x)", "total")` |
| `fromSubQuery(sub, alias)` | `from(sub, alias)` |
| `join(table, on)` | `innerJoin(table, alias, leftCol, rightCol)`（alias 可为 null）或 `innerJoinRaw(table, alias, on, params...)` |
| ON 条件只能拼接值 | `leftJoinRaw(table, alias, "a.id = b.id AND b.s = ?", value)` |
| `crossJoin(table)` | `crossJoin(table, alias)` |
| `groupBy(expr)` | `groupBy(col...)`（标识符）或 `groupByRaw(expr...)` |
| `columnOver(fn, window, alias)` | `columnOverRaw(fn, window, alias)` |
| `WindowSpec.orderBy(expr)` / `frame(expr)` | `WindowSpec.orderByRaw` / `frameRaw`；`partitionBy`、`orderByAsc/Desc` 校验标识符 |
| `CaseWhen.when(expr, params)` / `thenExpr` / `orElseExpr` | `when(col, Oper, v)` 或 `whenRaw(expr, params)`；`thenRaw` / `orElseRaw`；新增 `thenColumn` / `orElseColumn` |
| MySQL 5.x / MariaDB < 10.2 使用 `with(...)` 生成无效 SQL | 抛出 `UnsupportedOperationException` |
| `havingCountGt(n)`、`havingSumGt(...)` 等 | `havingCount(Oper.GT, n)`、`havingSum/Avg/Max/Min(col, Oper, v)`、`having(col, Oper, v)`；表达式用 `havingRaw`；OR 用 `havingAnyOf(h -> h.sum(...).count(...))`，AND 分组用 `havingAllOf` |
| `andHaving` | `having` |
| `orderBy(String...)`（原样拼接） | `orderByRaw(String...)`；`orderBy/orderByAsc/orderByDesc` 现在只接受标识符 |
| `orderByColumn(col, asc)` | `orderBy(col, asc)` |
| `orderByWithNullsOrder` / `orderByAscWithNullsOrder` | `orderBy(col, asc, NullsOrder)` |
| `orderByWithCollate` | `orderByCollate` |
| `orderBy(SqlBuilder, asc)` | 不变：`orderBy(SqlBuilder, asc)` |
| `limitPage(page, size)`、`limitPageZeroBased`、`limitTop`、`limitFirst`、`skip` | `page(page, size)`、`limit(n)`、`limit(n, offset)`、`offset(n)` |

## INSERT / UPDATE / DELETE

| 3.x | 4.0 |
|---|---|
| `set(col, expr, value)`、`setExpression(col, expr)` | `setRaw(col, expr, params...)`（列名校验，表达式原样拼接） |
| `setSubQuery(col, sub)` | `setQuery(col, sub)` |
| UPDATE `set("a = a + 1")`、`set(expr, value)`（按是否含 `?` 猜测） | `setRaw("a", "a + ?", 1)` / `increment("a")`；`set(col, value)` 永远是 `col = ?`；不再支持整条赋值语句的原始表达式 |
| `setNow` → `NOW()` | `setNow` → `CURRENT_TIMESTAMP` |
| `increment(col, n)` / `multiply(col, double)` 拼接字面量 | 参数绑定：`col = col + ?` |
| `stringConcat` / `stringPrepend` | `appendText` / `prependText` |
| `json(col, Consumer<JsonOperations<T>>)` | `json(col, Consumer<JsonOperations>)`；回调结束后再使用会抛异常 |
| `createMultiTable` / `addTable` | 使用 `innerJoin`（MySQL）或 `from`（PostgreSQL） |
| `onConflictDoUpdate(String[], ...)` | `onConflictDoUpdate(List<String>, ...)` |
| 无 WHERE 的 UPDATE/DELETE 正常生成 | 抛异常，需 `allowFullTable()`；`scope` 条件不计入 |
| 同一列可重复赋值 | 抛异常 |

## 包结构

`cn.dinodev.sql.builder.clause` 与 `cn.dinodev.sql.builder.clause.wheres` 已合并到 `cn.dinodev.sql.builder`；
`Inner*Holder`、`appendWhere` 等内部方法不再公开。
