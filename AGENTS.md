# AGENTS.md — Dino Sql Builder

面向 AI 编码代理与贡献者的工作指南。用户文档见 [README.md](README.md)。

## 1. 项目概览

- 零运行时依赖的 Java 17 SQL 构建库，坐标 `cn.dinodev:dino-sql-builder`，包根 `cn.dinodev.sql`。
- 只输出 **SQL 字符串 + 参数数组**（`?` 占位符），不执行 SQL、不持有连接。
- 下游：`dino-spring/dino-spring-data` 通过 `${dino-sql.version}` 依赖本库（`JdbcSelectExecutor#newSelect()` 等）。
  **修改公共 API 或 SQL 语义时，必须同步检查并适配 dino-spring。**

## 2. 常用命令（已验证）

```bash
mvn -B clean verify                          # 编译（-Xlint:all）+ 测试 + JaCoCo 门槛（整体行覆盖率 ≥ 90%）
mvn -B clean compile javadoc:javadoc         # Javadoc（doclint all,-missing，有错误即失败）
mvn test -Dtest=SelectSqlBuilderTest         # 单个测试类（含其 @Nested 内部类）
mvn test -Dtest='WhereConditionTest$Like'    # 单个 @Nested 分组
mvn -B clean install                         # 安装到本地仓库（含测试与覆盖率检查），供 dino-spring 联调
```

- CI：`.github/workflows/ci.yml` 在 push/PR 上以 JDK 17、21 运行 `verify` 与 javadoc。
- 发布：`.github/release-version.sh <ver>` 打 `RELEASE-<ver>` tag，由 `release.yml` 发布。**不要**自行发布或推送 tag。

## 3. 架构

```
cn.dinodev.sql
├── SqlBuilder              # build() → SqlFragment；getSql/getParams/getParamCount 由 build 派生
├── SqlFragment             # 不可变 (sql, params)
├── Oper, Range, NullsOrder, LockMode, LockWait, JsonType, JsonPath, MaterializationHint
├── builder/                # 全部构建器、子句 DSL 接口与内部状态（同一个包，便于隐藏内部状态）
├── dialect/                # Dialect + MySQL/MariaDB/PostgreSQL，JsonDialect + 三个实现（MariaDB 继承 MySQL）
├── naming/                 # NamingConversion + Camel/Snake/Nop
└── utils/                  # SqlBuilderUtils（转义、标识符、引用、占位符计数）、StringUtils
```

`builder` 包内的分层：

1. **渲染原语（包私有）**：`SqlBuffer`（SQL 与参数同步追加）、`SqlPart`（可渲染片段）、`PartList`、`ConditionList`
   （WHERE/HAVING）、`SetState`、`SelectState`、`LimitState`、`WithState`、`Returning`、`Conditions`（条件生成逻辑）。
2. **DSL 接口（公开）**：`WhereClause`、`SelectClause`、`FromClause`、`JoinClause`、`GroupByClause`、`HavingClause`、
   `OrderByClause`、`LimitClause`、`UnionClause`、`WithClause`、`SetClause`，均继承 `ClauseSupport<T>`（`self()`、
   `dialect()`、`when(...)`）。每个接口只声明一个返回包私有状态类型的访问器（如 `whereState()`），外部代码无法使用它。
3. **构建器（公开 final）**：`SelectSqlBuilder`、`InsertSqlBuilder`、`UpdateSqlBuilder`、`DeleteSqlBuilder`，持有状态并实现
   `build()`；`WhereGroup`、`CaseWhen`、`WindowSpec`、`JsonOperations` 为辅助类型。

新增功能的规则：

- 所有 SQL 都通过 `SqlPart` 写入：`SqlPart.of(expr, params...)` 会校验 `?` 数量与参数一致；子查询用
  `SqlPart.wrap(prefix, builder, suffix)`，在渲染时才求值。**不要**在 DSL 方法里调用 `build()`/`getSql()`。
- 只在 `build()` 中渲染，且只渲染一次：不要再分别实现 SQL 和参数的收集逻辑。
- 方言差异放在 `Dialect` 的能力/生成方法中，不要使用 `instanceof`。
- 新的状态类保持包私有；新的公开类型需要 Javadoc（doclint 会检查）。

## 4. 语义约定（修改相关代码时必须保持）

| 场景 | 约定 |
|---|---|
| `eq/ne(col, null)` | `IS NULL / IS NOT NULL`；其他比较与 `some()` 遇 null 抛 `IllegalArgumentException` |
| `in(col, 空/null)` | `1 = 0`；`notIn` 空集合忽略；单值退化为 `=`/`<>` 且不转 `IS NULL`；可选过滤用 `inIfNotEmpty` |
| LIKE / 正则 | null 或空白值忽略；`like/startsWith/endsWith/someLike` 用 `!` 转义并追加 `ESCAPE '!'`；`likePattern` 不转义 |
| 原始表达式 | `?` 数量与参数不一致立即抛异常（`'?'` 字面量与 `??` 不计）；空白表达式抛异常 |
| AND / OR | 链式条件一律 AND；OR 只存在于 `anyOf`（WHERE）/ `havingAnyOf`、`HavingGroup.anyOf`（HAVING）分组中，连接符属于分组；不要再增加平铺的 `or(...)` |
| WHERE / HAVING 括号 | 原子条件不加括号；原始表达式在多条件时加括号；多条件分组整体加括号，单条件分组不加；空分组忽略；`scope` 在最前且不能出现在分组内 |
| 求值时机 | 子查询（含 CaseWhen）在外层 `build()` 时求值；集合/数组参数在调用时复制 |
| UPDATE / DELETE | 没有普通条件（`scope` 不计入）时 `build()` 抛 `IllegalStateException`，需 `allowFullTable()` |
| SET | 同一列只能赋值一次；`set(col, v)` 永远是 `col = ?`；数值运算参数绑定 |
| 标识符 | 所有表名/别名/列名参数经 `Conditions.ident/column/alias/table/selectColumn` 按方言引号校验（SELECT/RETURNING 允许 `*`、`t.*`）；**任意 SQL 只能通过名称以 `Raw` 结尾的方法传入**，新增 API 必须遵守 |
| ORDER BY | `orderBy/orderByAsc/orderByDesc/orderByCollate` 校验标识符；只有 `orderByRaw` 原样拼接 |
| JOIN ON | `xxxJoin(table, alias, left, right)` 生成 `ON left = right`；`xxxJoinRaw` 接受 ON 参数，`?` 数量须一致 |
| CTE | 方言 `supportsCte()` 为 false（MySQL < 8、MariaDB < 10.2）时 `with/withRecursive` 抛异常 |
| UNION | 成员带 ORDER BY / LIMIT / 锁时加括号 |
| 计数 | `buildCount()`：DISTINCT / GROUP BY / UNION / 表达式列时包装子查询 |
| 参数上限 | 超过 `Dialect#maxBindParameters()`（默认 65535）时 `build()` 抛异常 |
| `toString()` | 不抛异常，无效状态返回 `<invalid: 原因>` |
| 命名转换 | 构建器不自动转换列名，调用方显式使用 `dialect.namingConversion()` |

## 5. 代码约定

- 文件头：`// Copyright 2024 dinosdev.cn.` + `// SPDX-License-Identifier: Apache-2.0`；2 空格缩进。
- 公开类型/方法写中文 Javadoc；**禁止引入运行时依赖**，测试只依赖 JUnit 5。
- 可选条件统一用 `when(cond, b -> ...)`，不要再新增 `xxxIf(boolean, ...)` 方法；值可选的场景使用 `xxxIfNotNull`。
- 原始表达式方法统一命名为 `xxxRaw`，不要再让同名方法同时接受“列名”和“表达式”。
- `Logic`、`ConditionList`、`SqlPart` 等为包内实现细节，不要公开。

## 6. 测试约定

- 目录按行为组织：`builder/`、`where/`、`dialect/`、`json/`、`naming/`、`utils/`；类名 `*Test`，`@Nested` + 中文 `@DisplayName`。
- 断言统一用 `testutil.SqlAssert.assertSql(builder, sql, params...)` / `assertFragment(fragment, ...)`，它会校验占位符数量与参数数量一致。
- 方言使用 `testutil.Dialects`：`mysql()`（8）、`mysql(5)`、`postgres()`（16）、`postgres(19)`、`metaData(name, "版本串")`、`connection(name, ver)`；MariaDB 直接 `new MariaDBDialect(major, minor, null)`。
- 修复缺陷先写会失败的测试；不要为凑覆盖率测试常量或语言特性。

## 7. 后续路线

- 新方言（SQLite、H2、SQL Server、Oracle、达梦、人大金仓）暂不扩展；需要时补 `Dialect` 能力方法并在 `Dialect.of` 中识别。
- MySQL 8.0.19+ 的 upsert 可改用行别名替代已废弃的 `VALUES(col)`（需要次版本号）。
- UPDATE / DELETE 的 `ORDER BY`（MySQL）。

## 8. 代理工作守则

- 改动最小且聚焦；不要顺手大规模格式化或重命名公共 API。
- 结束前运行 `mvn -B clean verify` 与 javadoc 并确认通过；涉及公共 API 时还要在 dino-spring 中编译验证。
- 不要提交 `target/`、IDE 文件或凭据；不要运行发布脚本。
