// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import java.util.List;
import java.util.regex.Pattern;

import cn.dinodev.sql.JsonPath;
import cn.dinodev.sql.JsonType;
import cn.dinodev.sql.SqlFragment;

/**
 * PostgreSQL JSON/JSONB 方言实现。
 * <p>
 * 路径以 {@code ?::text[]} 参数绑定；除 {@link #makeJsonStripNulls} 外，修改类操作仅支持 JSONB。
 *
 * @author Cody Lu
 * @since 2024-12-04
 */
public class PostgreSQLJsonDialect implements JsonDialect {

  private static final PostgreSQLJsonDialect INSTANCE = new PostgreSQLJsonDialect();
  private static final Pattern SIMPLE_ELEMENT = Pattern.compile("[A-Za-z0-9_]+");

  private PostgreSQLJsonDialect() {
  }

  /**
   * @return 单例
   */
  public static PostgreSQLJsonDialect getInstance() {
    return INSTANCE;
  }

  @Override
  public String getDialectName() {
    return "postgresql";
  }

  @Override
  public String makeTypeCast(JsonType type) {
    return switch (type) {
      case JSON -> "?::json";
      case JSONB -> "?::jsonb";
    };
  }

  @Override
  public String formatPath(JsonPath path) {
    return toTextArray(path.getSegments());
  }

  private static String toTextArray(final List<?> elements) {
    final StringBuilder sb = new StringBuilder("{");
    for (int i = 0; i < elements.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      final String e = String.valueOf(elements.get(i));
      // 未加引号的 NULL（不区分大小写）在数组字面量中表示空元素，必须加引号
      if (SIMPLE_ELEMENT.matcher(e).matches() && !"null".equalsIgnoreCase(e)) {
        sb.append(e);
      } else {
        sb.append('"').append(e.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
      }
    }
    return sb.append('}').toString();
  }

  private static void requireJsonb(final JsonType type, final String operation) {
    if (type == JsonType.JSON) {
      throw new UnsupportedOperationException(
          "PostgreSQL JSON type does not support " + operation + ", use JSONB instead");
    }
  }

  @Override
  public SqlFragment jsonMerge(JsonType type, String column, Object value) {
    requireJsonb(type, "|| operator");
    return SqlFragment.of(column + " || ?::jsonb", value);
  }

  @Override
  public SqlFragment jsonSetPath(JsonType type, String column, JsonPath path, Object value, boolean createMissing) {
    requireJsonb(type, "path operations");
    return SqlFragment.of("jsonb_set(" + column + ", ?::text[], ?::jsonb, " + createMissing + ")",
        formatPath(path), value);
  }

  @Override
  public SqlFragment jsonRemoveKeys(JsonType type, String column, String... keys) {
    requireJsonb(type, "key removal");
    MysqlJsonDialect.requireKeys(keys);
    if (keys.length == 1) {
      return SqlFragment.of(column + " - ?::text", keys[0]);
    }
    return SqlFragment.of(column + " - ?::text[]", toTextArray(List.of((Object[]) keys)));
  }

  @Override
  public SqlFragment jsonRemovePath(JsonType type, String column, JsonPath path) {
    requireJsonb(type, "path operations");
    return SqlFragment.of(column + " #- ?::text[]", formatPath(path));
  }

  @Override
  public SqlFragment jsonArrayAppend(JsonType type, String column, Object value) {
    requireJsonb(type, "|| operator");
    return SqlFragment.of(column + " || ?::jsonb", value);
  }

  @Override
  public SqlFragment jsonArrayPrepend(JsonType type, String column, Object value) {
    requireJsonb(type, "|| operator");
    return SqlFragment.of("?::jsonb || " + column, value);
  }

  @Override
  public String makeJsonStripNulls(JsonType type, String column) {
    return switch (type) {
      case JSON -> "json_strip_nulls(" + column + ")";
      case JSONB -> "jsonb_strip_nulls(" + column + ")";
    };
  }
}
