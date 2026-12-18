// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import java.util.regex.Pattern;

import cn.dinodev.sql.JsonPath;
import cn.dinodev.sql.JsonType;
import cn.dinodev.sql.SqlFragment;

/**
 * MySQL JSON 方言实现。
 * <p>
 * MySQL 不区分 JSON 与 JSONB。路径以参数绑定，写入的值通过 {@code CAST(? AS JSON)} 按 JSON 文本解析。
 *
 * @author Cody Lu
 * @since 2024-12-04
 */
public class MysqlJsonDialect implements JsonDialect {

  private static final MysqlJsonDialect INSTANCE = new MysqlJsonDialect();
  private static final Pattern SIMPLE_KEY = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
  /**
   * 子类构造函数。
   */
  protected MysqlJsonDialect() {
  }

  /**
   * 写入值的占位表达式：把参数按 JSON 文本解析。
   *
   * @return 含一个占位符的表达式，MySQL 为 {@code CAST(? AS JSON)}
   */
  protected String jsonValue() {
    return "CAST(? AS JSON)";
  }

  /**
   * @return 单例
   */
  public static MysqlJsonDialect getInstance() {
    return INSTANCE;
  }

  @Override
  public String getDialectName() {
    return "mysql";
  }

  @Override
  public String makeTypeCast(JsonType type) {
    return "?";
  }

  @Override
  public String formatPath(JsonPath path) {
    final StringBuilder sb = new StringBuilder("$");
    for (Object segment : path.getSegments()) {
      if (segment instanceof Integer) {
        sb.append('[').append(segment).append(']');
      } else {
        appendKey(sb, (String) segment);
      }
    }
    return sb.toString();
  }

  private static void appendKey(final StringBuilder sb, final String key) {
    sb.append('.');
    if (SIMPLE_KEY.matcher(key).matches()) {
      sb.append(key);
    } else {
      sb.append('"').append(key.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
    }
  }

  @Override
  public SqlFragment jsonMerge(JsonType type, String column, Object value) {
    return SqlFragment.of("JSON_MERGE_PATCH(" + column + ", ?)", value);
  }

  @Override
  public SqlFragment jsonSetPath(JsonType type, String column, JsonPath path, Object value, boolean createMissing) {
    final String fn = createMissing ? "JSON_SET" : "JSON_REPLACE";
    return SqlFragment.of(fn + "(" + column + ", ?, " + jsonValue() + ")", formatPath(path), value);
  }

  @Override
  public SqlFragment jsonRemoveKeys(JsonType type, String column, String... keys) {
    requireKeys(keys);
    final StringBuilder sql = new StringBuilder("JSON_REMOVE(").append(column);
    final Object[] params = new Object[keys.length];
    for (int i = 0; i < keys.length; i++) {
      sql.append(", ?");
      params[i] = formatPath(JsonPath.of().key(keys[i]));
    }
    return SqlFragment.of(sql.append(')').toString(), params);
  }

  @Override
  public SqlFragment jsonRemovePath(JsonType type, String column, JsonPath path) {
    return SqlFragment.of("JSON_REMOVE(" + column + ", ?)", formatPath(path));
  }

  @Override
  public SqlFragment jsonArrayAppend(JsonType type, String column, Object value) {
    return SqlFragment.of("JSON_ARRAY_APPEND(" + column + ", '$', " + jsonValue() + ")", value);
  }

  @Override
  public SqlFragment jsonArrayPrepend(JsonType type, String column, Object value) {
    return SqlFragment.of("JSON_ARRAY_INSERT(" + column + ", '$[0]', " + jsonValue() + ")", value);
  }

  @Override
  public String makeJsonStripNulls(JsonType type, String column) {
    throw new UnsupportedOperationException(
        "MySQL does not support JSON strip nulls operation natively, " +
            "you need to implement a custom function or handle it in application layer");
  }

  static void requireKeys(String... keys) {
    if (keys == null || keys.length == 0) {
      throw new IllegalArgumentException("JSON keys cannot be empty");
    }
    for (String key : keys) {
      if (key == null || key.isEmpty()) {
        throw new IllegalArgumentException("JSON key cannot be null or empty");
      }
    }
  }
}
