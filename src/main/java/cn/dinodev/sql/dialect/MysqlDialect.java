// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import java.util.List;

import cn.dinodev.sql.LockMode;
import cn.dinodev.sql.LockWait;
import cn.dinodev.sql.NullsOrder;
import cn.dinodev.sql.naming.NamingConversion;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * MySQL 方言。主版本号为 0 时按 MySQL 8.0+ 能力处理。MariaDB 请使用 {@link MariaDBDialect}。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public class MysqlDialect implements Dialect {

  private final int majorVersion;
  private final NamingConversion naming;

  /**
   * 创建 MySQL 方言。
   *
   * @param majorVersion 主版本号，0 表示未知（按 8.0+ 处理）
   * @param naming 命名转换，null 时不转换
   */
  public MysqlDialect(final int majorVersion, final NamingConversion naming) {
    this.majorVersion = majorVersion;
    this.naming = naming == null ? NamingConversion.ofNop() : naming;
  }

  private boolean before8() {
    return majorVersion > 0 && majorVersion < 8;
  }

  /**
   * @param minimum 最低主版本号
   * @return 主版本号未知（0）或不低于 minimum 时返回 true
   */
  protected final boolean atLeast(final int minimum) {
    return majorVersion == 0 || majorVersion >= minimum;
  }

  @Override
  public String getDialectName() {
    return "mysql";
  }

  @Override
  public int getMajorVersion() {
    return majorVersion;
  }

  @Override
  public NamingConversion namingConversion() {
    return naming;
  }

  @Override
  public char identifierQuote() {
    return '`';
  }

  @Override
  public String quoteIdentifier(final String name) {
    return SqlBuilderUtils.quoteIdentifier(name, '`');
  }

  @Override
  public String limitOffset(final int limit, final long offset) {
    if (limit > 0) {
      return offset > 0 ? "LIMIT " + limit + " OFFSET " + offset : "LIMIT " + limit;
    }
    // MySQL 的 OFFSET 必须搭配 LIMIT，使用官方推荐的最大值表示“不限制”
    return offset > 0 ? "LIMIT 18446744073709551615 OFFSET " + offset : "";
  }

  /**
   * MySQL 不支持 {@code NULLS FIRST/LAST}，以 {@code column IS NULL} 排序模拟。
   */
  @Override
  public String makeOrderBy(final String column, final boolean ascending, final NullsOrder nulls) {
    final String base = column + (ascending ? " ASC" : " DESC");
    return switch (nulls) {
      case NULLS_FIRST -> column + " IS NULL DESC, " + base;
      case NULLS_LAST -> column + " IS NULL ASC, " + base;
      default -> base;
    };
  }

  @Override
  public String makeRegexpExpr(final String column) {
    return column + " REGEXP ?";
  }

  @Override
  public String makeNotRegexpExpr(final String column) {
    return column + " NOT REGEXP ?";
  }

  @Override
  public String makeStringConcat(final String column) {
    return "CONCAT(" + column + ", ?)";
  }

  @Override
  public String makeStringPrepend(final String column) {
    return "CONCAT(?, " + column + ")";
  }

  @Override
  public String makeLockClause(final LockMode mode, final LockWait wait) {
    if (before8()) {
      if (wait != null && wait != LockWait.WAIT) {
        throw new UnsupportedOperationException("NOWAIT / SKIP LOCKED requires MySQL 8.0+");
      }
      return mode == LockMode.FOR_SHARE ? "LOCK IN SHARE MODE" : "FOR UPDATE";
    }
    return Dialect.super.makeLockClause(mode, wait);
  }

  /**
   * {@code ON DUPLICATE KEY UPDATE col = VALUES(col)}；冲突列由表的唯一键决定，conflictColumns 被忽略。
   * 冲突时不更新则生成 {@code 第一列 = 第一列}（无副作用，且不会像 {@code INSERT IGNORE} 吞掉其他错误）。
   */
  @Override
  public String makeUpsert(final List<String> insertColumns, final List<String> conflictColumns,
      final List<String> updateColumns) {
    final StringBuilder sb = new StringBuilder("ON DUPLICATE KEY UPDATE ");
    if (updateColumns == null || updateColumns.isEmpty()) {
      final String first = insertColumns.get(0);
      return sb.append(first).append(" = ").append(first).toString();
    }
    for (int i = 0; i < updateColumns.size(); i++) {
      final String col = updateColumns.get(i);
      sb.append(i > 0 ? ", " : "").append(col).append(" = VALUES(").append(col).append(')');
    }
    return sb.toString();
  }

  @Override
  public String getUuidFunction() {
    return "UUID()";
  }

  @Override
  public String getSequenceNextValSql(final String sequenceName) {
    throw new UnsupportedOperationException("MySQL does not support sequences");
  }

  @Override
  public String getCurrentSchemaSql() {
    return "SELECT DATABASE()";
  }

  @Override
  public JsonDialect jsonDialect() {
    return MysqlJsonDialect.getInstance();
  }

  @Override
  public boolean supportsSequence() {
    return false;
  }

  @Override
  public boolean supportsFullJoin() {
    return false;
  }

  @Override
  public boolean supportsCte() {
    return atLeast(8);
  }

  @Override
  public boolean supportsLeadingWithInInsert() {
    return false;
  }

  @Override
  public boolean supportsUpdateJoin() {
    return true;
  }

  @Override
  public boolean supportsUpdateDeleteLimit() {
    return true;
  }
}
