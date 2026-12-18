// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import cn.dinodev.sql.JsonPath;
import cn.dinodev.sql.JsonType;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.dialect.JsonDialect;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * JSON / JSONB 列的链式更新操作，见 {@code UpdateSqlBuilder#json} / {@code UpdateSqlBuilder#jsonb}。
 * <p>
 * 每个操作以前一步的结果为输入；路径与键名一律参数绑定。回调返回后操作即被应用，之后再调用任何方法都会抛出
 * {@link IllegalStateException}。
 * <pre>{@code
 * update.jsonb("profile", ops -> ops.merge("{\"vip\":true}").removeKey("tmp"));
 * }</pre>
 *
 * @author Cody Lu
 * @since 2024-12-04
 */
public final class JsonOperations {

  private static final String SENTINEL = "\u0000JSON_EXPR\u0000";

  private final JsonDialect dialect;
  private final JsonType jsonType;
  private final String column;
  private final List<Function<String, SqlFragment>> operations = new ArrayList<>();
  private Object replaceValue;
  private boolean replaced;
  private boolean applied;

  JsonOperations(final JsonDialect dialect, final JsonType jsonType, final String column) {
    this.dialect = dialect;
    this.jsonType = jsonType;
    this.column = column;
  }

  private JsonOperations add(final Function<String, SqlFragment> op) {
    if (applied) {
      throw new IllegalStateException("JSON operations have already been applied");
    }
    operations.add(op);
    return this;
  }

  /**
   * 整体替换为新的 JSON 值，丢弃之前的所有操作。
   *
   * @param json JSON 文本
   * @return 当前对象
   */
  public JsonOperations set(final Object json) {
    if (applied) {
      throw new IllegalStateException("JSON operations have already been applied");
    }
    operations.clear();
    replaceValue = json;
    replaced = true;
    return this;
  }

  /**
   * 合并 JSON 对象（MySQL {@code JSON_MERGE_PATCH}，PostgreSQL {@code ||}）。
   *
   * @param json JSON 文本
   * @return 当前对象
   */
  public JsonOperations merge(final Object json) {
    return add(in -> dialect.jsonMerge(jsonType, in, json));
  }

  /**
   * 设置路径的值，路径不存在时创建。
   *
   * @param path 路径
   * @param json JSON 文本值
   * @return 当前对象
   */
  public JsonOperations setPath(final JsonPath path, final Object json) {
    return setPath(path, json, true);
  }

  /**
   * 设置路径的值。
   *
   * @param path 路径
   * @param json JSON 文本值
   * @param createMissing 路径不存在时是否创建
   * @return 当前对象
   */
  public JsonOperations setPath(final JsonPath path, final Object json, final boolean createMissing) {
    final JsonPath copy = path.copy();
    return add(in -> dialect.jsonSetPath(jsonType, in, copy, json, createMissing));
  }

  /**
   * 删除顶层键。
   *
   * @param keys 键名
   * @return 当前对象
   */
  public JsonOperations removeKey(final String... keys) {
    final String[] copy = keys.clone();
    return add(in -> dialect.jsonRemoveKeys(jsonType, in, copy));
  }

  /**
   * 删除路径。
   *
   * @param path 路径
   * @return 当前对象
   */
  public JsonOperations removePath(final JsonPath path) {
    final JsonPath copy = path.copy();
    return add(in -> dialect.jsonRemovePath(jsonType, in, copy));
  }

  /**
   * 在数组末尾追加元素。
   *
   * @param json JSON 文本值
   * @return 当前对象
   */
  public JsonOperations appendArray(final Object json) {
    return add(in -> dialect.jsonArrayAppend(jsonType, in, json));
  }

  /**
   * 在数组开头插入元素。
   *
   * @param json JSON 文本值
   * @return 当前对象
   */
  public JsonOperations prependArray(final Object json) {
    return add(in -> dialect.jsonArrayPrepend(jsonType, in, json));
  }

  /**
   * 设置数组元素。
   *
   * @param index 下标
   * @param json JSON 文本值
   * @return 当前对象
   */
  public JsonOperations setArrayElement(final int index, final Object json) {
    return setPath(JsonPath.of().index(index), json, true);
  }

  /**
   * 删除数组元素。
   *
   * @param index 下标
   * @return 当前对象
   */
  public JsonOperations removeArrayElement(final int index) {
    return removePath(JsonPath.of().index(index));
  }

  /**
   * 移除值为 null 的字段（PostgreSQL）。
   *
   * @return 当前对象
   */
  public JsonOperations stripNulls() {
    return add(in -> SqlFragment.of(dialect.makeJsonStripNulls(jsonType, in)));
  }

  /**
   * 生成最终赋值表达式并标记为已应用。没有任何操作时返回 null。
   */
  SqlPart apply() {
    applied = true;
    if (!replaced && operations.isEmpty()) {
      return null;
    }
    String expr = column;
    List<Object> params = new ArrayList<>();
    if (replaced) {
      expr = dialect.makeTypeCast(jsonType);
      params.add(replaceValue);
    }
    for (Function<String, SqlFragment> op : operations) {
      final SqlFragment fragment = op.apply(SENTINEL);
      final String template = fragment.sql();
      final int pos = template.indexOf(SENTINEL);
      final int before = SqlBuilderUtils.countPlaceholders(template.substring(0, pos));
      final List<Object> merged = new ArrayList<>(fragment.params().subList(0, before));
      merged.addAll(params);
      merged.addAll(fragment.params().subList(before, fragment.params().size()));
      params = merged;
      expr = template.replace(SENTINEL, isAtomic(expr) ? expr : "(" + expr + ")");
    }
    return SqlPart.of(expr, params.toArray());
  }

  private boolean isAtomic(final String expr) {
    if (expr.equals(column) || expr.indexOf(' ') < 0) {
      return true;
    }
    final int open = expr.indexOf('(');
    if (open <= 0 || !expr.endsWith(")") || !SqlBuilderUtils.isSimpleIdentifier(expr.substring(0, open))) {
      return false;
    }
    int depth = 0;
    boolean inLiteral = false;
    for (int i = open; i < expr.length(); i++) {
      final char c = expr.charAt(i);
      if (c == '\'') {
        inLiteral = !inLiteral;
      } else if (!inLiteral && c == '(') {
        depth++;
      } else if (!inLiteral && c == ')' && --depth == 0) {
        return i == expr.length() - 1;
      }
    }
    return false;
  }
}
