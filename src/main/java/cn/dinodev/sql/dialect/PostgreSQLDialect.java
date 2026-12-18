// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import java.util.List;

import cn.dinodev.sql.naming.NamingConversion;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * PostgreSQL 方言。主版本号为 0 时版本相关能力（GROUP BY ALL、CTE 物化等）按“不支持”处理。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public class PostgreSQLDialect implements Dialect {

  private final int majorVersion;
  private final NamingConversion naming;

  /**
   * 创建 PostgreSQL 方言。
   *
   * @param majorVersion 主版本号，0 表示未知
   * @param naming 命名转换，null 时不转换
   */
  public PostgreSQLDialect(final int majorVersion, final NamingConversion naming) {
    this.majorVersion = majorVersion;
    this.naming = naming == null ? NamingConversion.ofNop() : naming;
  }

  @Override
  public String getDialectName() {
    return "postgresql";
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
    return '"';
  }

  @Override
  public String quoteIdentifier(final String name) {
    return SqlBuilderUtils.quoteIdentifier(name, '"');
  }

  @Override
  public String limitOffset(final int limit, final long offset) {
    if (limit > 0) {
      return offset > 0 ? "LIMIT " + limit + " OFFSET " + offset : "LIMIT " + limit;
    }
    return offset > 0 ? "OFFSET " + offset : "";
  }

  @Override
  public String typeCast(final String expression, final String type) {
    return expression + "::" + type;
  }

  @Override
  public String makeRegexpExpr(final String column) {
    return column + " ~ ?";
  }

  @Override
  public String makeNotRegexpExpr(final String column) {
    return column + " !~ ?";
  }

  @Override
  public String makeStringConcat(final String column) {
    return column + " || ?";
  }

  @Override
  public String makeStringPrepend(final String column) {
    return "? || " + column;
  }

  @Override
  public String makeBinaryTypeCast() {
    return "?::bytea";
  }

  /**
   * {@code ON CONFLICT (cols) DO UPDATE SET col = EXCLUDED.col} 或 {@code DO NOTHING}。
   */
  @Override
  public String makeUpsert(final List<String> insertColumns, final List<String> conflictColumns,
      final List<String> updateColumns) {
    final boolean doNothing = updateColumns == null || updateColumns.isEmpty();
    if (!doNothing && (conflictColumns == null || conflictColumns.isEmpty())) {
      throw new IllegalArgumentException("PostgreSQL ON CONFLICT DO UPDATE requires conflict columns");
    }
    final StringBuilder sb = new StringBuilder("ON CONFLICT");
    if (conflictColumns != null && !conflictColumns.isEmpty()) {
      sb.append(" (").append(String.join(", ", conflictColumns)).append(')');
    }
    if (doNothing) {
      return sb.append(" DO NOTHING").toString();
    }
    sb.append(" DO UPDATE SET ");
    for (int i = 0; i < updateColumns.size(); i++) {
      final String col = updateColumns.get(i);
      sb.append(i > 0 ? ", " : "").append(col).append(" = EXCLUDED.").append(col);
    }
    return sb.toString();
  }

  /**
   * 18+ {@code uuidv7()}，13+ {@code gen_random_uuid()}，更早版本 {@code uuid_generate_v4()}（需 uuid-ossp）。
   */
  @Override
  public String getUuidFunction() {
    if (majorVersion >= 18) {
      return "uuidv7()";
    }
    if (majorVersion >= 13) {
      return "gen_random_uuid()";
    }
    return "uuid_generate_v4()";
  }

  @Override
  public String getSequenceNextValSql(final String sequenceName) {
    return "SELECT nextval('" + SqlBuilderUtils.escapeStringLiteral(sequenceName) + "')";
  }

  @Override
  public String getCurrentSchemaSql() {
    return "SELECT current_schema()";
  }

  @Override
  public JsonDialect jsonDialect() {
    return PostgreSQLJsonDialect.getInstance();
  }

  @Override
  public boolean supportsSequence() {
    return true;
  }

  @Override
  public boolean supportsGroupByAll() {
    return majorVersion >= 19;
  }

  @Override
  public boolean supportsMaterializedCTE() {
    return majorVersion >= 12;
  }

  @Override
  public boolean supportsArray() {
    return true;
  }

  @Override
  public boolean supportsReturning() {
    return true;
  }

  @Override
  public boolean supportsUpdateFrom() {
    return true;
  }
}
