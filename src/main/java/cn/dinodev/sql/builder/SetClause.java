// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.lang.reflect.Array;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import cn.dinodev.sql.JsonType;
import cn.dinodev.sql.SqlBuilder;

/**
 * INSERT / UPDATE 共用的列赋值 DSL。同一列只能赋值一次。列名按标识符校验；{@code setRaw} 的表达式原样拼接，只能传入可信字符串。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-04
 */
public interface SetClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return 赋值状态
   */
  SetState setState();

  /**
   * 已赋值的列（按调用顺序，原样返回调用方传入的列名），供上层做审计或安全检查。
   *
   * @return 列名列表（不可变）
   */
  default java.util.List<String> assignedColumns() {
    return java.util.Collections.unmodifiableList(setState().columns());
  }

  /**
   * 列赋值（参数绑定，null 绑定为 SQL NULL）。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T set(final String column, final Object value) {
    setState().add(Conditions.column(dialect(), column), SqlPart.of("?", value));
    return self();
  }

  /**
   * 值不为 null 时赋值。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T setIfNotNull(final String column, final Object value) {
    return value == null ? self() : set(column, value);
  }

  /**
   * 值不为 null 且不为空白时赋值。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T setIfNotBlank(final String column, final CharSequence value) {
    return value == null || value.toString().isBlank() ? self() : set(column, value);
  }

  /**
   * 以 SQL 表达式赋值，如 {@code setRaw("name", "UPPER(?)", "abc")}、{@code setRaw("created_at", "NOW()")}。
   *
   * @param column 列名
   * @param expression 表达式（原样拼接），{@code ?} 数量须与参数一致
   * @param params 参数
   * @return 构建器本身
   */
  default T setRaw(final String column, final String expression, final Object... params) {
    setState().add(Conditions.column(dialect(), column),
        SqlPart.of(Conditions.requireText(expression, "expression"), params));
    return self();
  }

  /**
   * 以带参数的表达式（{@code CaseWhen}、标量子查询）赋值：{@code column = (expr)}，生成时才求值。
   *
   * @param column 列名
   * @param expression 表达式构建器
   * @return 构建器本身
   */
  default T setQuery(final String column, final SqlBuilder expression) {
    setState().add(Conditions.column(dialect(), column), SqlPart.wrap("(", expression, ")"));
    return self();
  }

  /**
   * {@code column = NULL}
   *
   * @param column 列名
   * @return 构建器本身
   */
  default T setNull(final String column) {
    return setRaw(column, "NULL");
  }

  /**
   * {@code column = DEFAULT}
   *
   * @param column 列名
   * @return 构建器本身
   */
  default T setDefault(final String column) {
    return setRaw(column, "DEFAULT");
  }

  /**
   * {@code column = CURRENT_TIMESTAMP}
   *
   * @param column 列名
   * @return 构建器本身
   */
  default T setNow(final String column) {
    return setRaw(column, "CURRENT_TIMESTAMP");
  }

  /**
   * 以数据库函数生成 UUID（由方言决定，如 {@code UUID()}、{@code gen_random_uuid()}）。
   *
   * @param column 列名
   * @return 构建器本身
   */
  default T setGenUuid(final String column) {
    return setRaw(column, dialect().getUuidFunction());
  }

  /**
   * JSON 文本赋值（PostgreSQL 为 {@code ?::json}）。
   *
   * @param column 列名
   * @param json JSON 文本
   * @return 构建器本身
   */
  default T setJson(final String column, final Object json) {
    return setRaw(column, dialect().jsonDialect().makeTypeCast(JsonType.JSON), json);
  }

  /**
   * JSONB 文本赋值（PostgreSQL 为 {@code ?::jsonb}，MySQL 同 JSON）。
   *
   * @param column 列名
   * @param json JSON 文本
   * @return 构建器本身
   */
  default T setJsonb(final String column, final Object json) {
    return setRaw(column, dialect().jsonDialect().makeTypeCast(JsonType.JSONB), json);
  }

  /**
   * 数组赋值：{@code ARRAY[?, ?, ...]}（PostgreSQL），元素逐个绑定；空集合为 {@code '{}'}。
   *
   * @param column 列名
   * @param values 数组（含基本类型数组）或集合
   * @return 构建器本身
   */
  default T setArray(final String column, final Object values) {
    final List<Object> elements;
    if (values instanceof Collection<?> c) {
      elements = List.copyOf(c);
    } else if (values != null && values.getClass().isArray()) {
      final int len = Array.getLength(values);
      final Object[] arr = new Object[len];
      for (int i = 0; i < len; i++) {
        arr[i] = Array.get(values, i);
      }
      elements = java.util.Arrays.asList(arr);
    } else {
      throw new IllegalArgumentException("Value must be an array or Collection, got: "
          + (values == null ? "null" : values.getClass()));
    }
    if (!dialect().supportsArray()) {
      throw new UnsupportedOperationException(dialect().getDialectName() + " does not support ARRAY values");
    }
    if (elements.isEmpty()) {
      return setRaw(column, "'{}'");
    }
    return setRaw(column, "ARRAY[" + String.join(", ", Collections.nCopies(elements.size(), "?")) + "]",
        elements.toArray());
  }

  /**
   * 二进制赋值（PostgreSQL 为 {@code ?::bytea}）。
   *
   * @param column 列名
   * @param bytes 二进制值
   * @return 构建器本身
   */
  default T setBytea(final String column, final Object bytes) {
    return setRaw(column, dialect().makeBinaryTypeCast(), bytes);
  }

  /**
   * 批量赋值（按 Map 迭代顺序），null 值绑定为 SQL NULL。
   *
   * @param values 列值
   * @return 构建器本身
   */
  default T setMap(final Map<String, ?> values) {
    values.forEach(this::set);
    return self();
  }

  /**
   * 批量赋值，跳过 null 值。
   *
   * @param values 列值
   * @return 构建器本身
   */
  default T setMapIfNotNull(final Map<String, ?> values) {
    values.forEach(this::setIfNotNull);
    return self();
  }
}
