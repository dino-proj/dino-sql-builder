// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

import cn.dinodev.sql.LockMode;
import cn.dinodev.sql.LockWait;
import cn.dinodev.sql.NullsOrder;
import cn.dinodev.sql.naming.NamingConversion;

/**
 * 数据库方言：SQL 语法差异与能力标识。
 * <p>
 * 推荐通过 {@link #fromConnection(Connection)} 自动识别，或直接以主版本号构造 {@link MysqlDialect} /
 * {@link PostgreSQLDialect}。方言实例不可变、线程安全。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public interface Dialect {

  // ==================== 识别 ====================

  /**
   * 根据连接自动识别方言（MySQL、MariaDB、PostgreSQL），使用下划线命名转换。
   *
   * @param conn JDBC 连接
   * @return 方言
   * @throws SQLException 读取元数据失败
   * @throws UnsupportedOperationException 不支持的数据库
   */
  static Dialect fromConnection(final Connection conn) throws SQLException {
    return of(conn.getMetaData(), NamingConversion.ofSnake());
  }

  /**
   * 根据数据库元数据识别方言。
   *
   * @param metaData 元数据
   * @param naming 命名转换
   * @return 方言
   * @throws SQLException 读取元数据失败
   * @throws UnsupportedOperationException 不支持的数据库
   */
  static Dialect of(final DatabaseMetaData metaData, final NamingConversion naming) throws SQLException {
    final String productName = metaData.getDatabaseProductName();
    final String name = productName == null ? "" : productName.toLowerCase(Locale.ENGLISH);
    final String version = metaData.getDatabaseProductVersion();
    final int major = metaData.getDatabaseMajorVersion();
    if (name.contains("mariadb") || MariaDBDialect.isMariaDbVersion(version)) {
      final int[] parsed = MariaDBDialect.parseVersion(version);
      return parsed != null ? new MariaDBDialect(parsed[0], parsed[1], naming)
          : new MariaDBDialect(major, metaData.getDatabaseMinorVersion(), naming);
    }
    if (name.contains("mysql")) {
      return new MysqlDialect(major, naming);
    }
    if (name.contains("postgresql")) {
      return new PostgreSQLDialect(major, naming);
    }
    throw new UnsupportedOperationException("Couldn't determine DB dialect for " + name);
  }

  /**
   * @return 方言名称，如 {@code mysql}
   */
  String getDialectName();

  /**
   * @return 数据库主版本号，0 表示未知（按最新版本能力处理）
   */
  int getMajorVersion();

  /**
   * @return 命名转换（构建器不会自动应用，需调用方显式使用）
   */
  NamingConversion namingConversion();

  // ==================== 语法 ====================

  /**
   * 为标识符加引号：按点号分段、转义内嵌引号，{@code *} 与已加引号的部分保持不变。
   *
   * @param name 标识符，如 {@code schema.table}
   * @return 加引号后的标识符
   */
  String quoteIdentifier(String name);

  /**
   * @return 标识符引号字符，MySQL / MariaDB 为 {@code `}，PostgreSQL 为 {@code "}
   */
  char identifierQuote();

  /**
   * 生成 LIMIT / OFFSET 子句。
   *
   * @param limit 行数，{@code <= 0} 表示不限制
   * @param offset 偏移量，{@code <= 0} 表示不偏移
   * @return SQL 片段；两者都未设置时为空串
   */
  String limitOffset(int limit, long offset);

  /**
   * 生成排序项，默认 {@code column ASC [NULLS FIRST | NULLS LAST]}。
   *
   * @param column 列
   * @param ascending 是否升序
   * @param nulls NULL 位置
   * @return 排序项
   */
  default String makeOrderBy(final String column, final boolean ascending, final NullsOrder nulls) {
    final String base = column + (ascending ? " ASC" : " DESC");
    return nulls == NullsOrder.NONE ? base : base + " " + nulls.getSql();
  }

  /**
   * 类型转换，默认 {@code CAST(expr AS type)}。
   *
   * @param expression 表达式
   * @param type 目标类型
   * @return 类型转换表达式
   */
  default String typeCast(final String expression, final String type) {
    return "CAST(" + expression + " AS " + type + ")";
  }

  /**
   * @param column 列
   * @return 正则匹配表达式（含一个占位符）
   */
  String makeRegexpExpr(String column);

  /**
   * @param column 列
   * @return 正则不匹配表达式（含一个占位符）
   */
  String makeNotRegexpExpr(String column);

  /**
   * @param column 列
   * @return 文本追加表达式（含一个占位符）
   */
  String makeStringConcat(String column);

  /**
   * @param column 列
   * @return 文本前插表达式（含一个占位符）
   */
  String makeStringPrepend(String column);

  /**
   * @return 二进制参数占位表达式，默认 {@code ?}
   */
  default String makeBinaryTypeCast() {
    return "?";
  }

  /**
   * 行锁子句，默认 {@code FOR UPDATE | FOR SHARE [NOWAIT | SKIP LOCKED]}。
   *
   * @param mode 锁模式
   * @param wait 等待策略
   * @return 锁子句
   */
  default String makeLockClause(final LockMode mode, final LockWait wait) {
    final String base = mode == LockMode.FOR_SHARE ? "FOR SHARE" : "FOR UPDATE";
    return switch (wait == null ? LockWait.WAIT : wait) {
      case NOWAIT -> base + " NOWAIT";
      case SKIP_LOCKED -> base + " SKIP LOCKED";
      default -> base;
    };
  }

  /**
   * 生成 upsert 子句（追加在 VALUES / SELECT 之后）。
   *
   * @param insertColumns 插入的全部列
   * @param conflictColumns 冲突判定列
   * @param updateColumns 冲突时更新的列，为空表示什么都不做
   * @return upsert 子句
   */
  String makeUpsert(List<String> insertColumns, List<String> conflictColumns, List<String> updateColumns);

  // ==================== 函数与元数据 SQL ====================

  /**
   * @return UUID 生成函数表达式，如 {@code UUID()}
   */
  String getUuidFunction();

  /**
   * @return 查询一个 UUID 的 SQL
   */
  default String getSelectUuidSql() {
    return "SELECT " + getUuidFunction();
  }

  /**
   * @param sequenceName 序列名
   * @return 获取序列下一个值的 SQL
   * @throws UnsupportedOperationException 不支持序列时抛出
   */
  String getSequenceNextValSql(String sequenceName);

  /**
   * @return 查询当前 schema 的 SQL
   */
  String getCurrentSchemaSql();

  /**
   * @return JSON 方言
   */
  JsonDialect jsonDialect();

  // ==================== 能力 ====================

  /**
   * @return 单条语句允许的最大绑定参数数，超过时构建器会提前报错
   */
  default int maxBindParameters() {
    return 65535;
  }

  /**
   * @return 是否支持 UUID 生成函数
   */
  default boolean supportsUuid() {
    return true;
  }

  /**
   * @return 是否支持序列
   */
  boolean supportsSequence();

  /**
   * @return 是否支持 {@code FULL JOIN}
   */
  default boolean supportsFullJoin() {
    return true;
  }

  /**
   * @return 是否支持 {@code GROUP BY ALL}
   */
  default boolean supportsGroupByAll() {
    return false;
  }

  /**
   * @return 是否支持 CTE 物化提示
   */
  default boolean supportsMaterializedCTE() {
    return false;
  }

  /**
   * @return 是否支持 {@code WITH}（公共表表达式）
   */
  default boolean supportsCte() {
    return true;
  }

  /**
   * @return 是否支持 {@code ARRAY[...]} 数组值
   */
  default boolean supportsArray() {
    return false;
  }

  /**
   * @return 是否支持 {@code WITH ... INSERT}（否则只支持 {@code INSERT ... WITH ... SELECT}）
   */
  default boolean supportsLeadingWithInInsert() {
    return true;
  }

  /**
   * @return 是否支持 {@code RETURNING}
   */
  default boolean supportsReturning() {
    return false;
  }

  /**
   * @return 是否支持 {@code UPDATE t JOIN ...}
   */
  default boolean supportsUpdateJoin() {
    return false;
  }

  /**
   * @return 是否支持 {@code UPDATE t SET ... FROM ...}
   */
  default boolean supportsUpdateFrom() {
    return false;
  }

  /**
   * @return 是否支持单表 {@code UPDATE/DELETE ... LIMIT}
   */
  default boolean supportsUpdateDeleteLimit() {
    return false;
  }
}
