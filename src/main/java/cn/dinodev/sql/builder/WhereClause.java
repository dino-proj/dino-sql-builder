// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.Arrays;
import java.util.Collection;
import java.util.function.Consumer;

import cn.dinodev.sql.Oper;
import cn.dinodev.sql.Range;
import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.utils.StringUtils;

/**
 * WHERE 条件 DSL。
 * <p>
 * <b>语义约定</b>
 * <ul>
 *   <li>链式调用的条件一律以 AND 连接；OR 只能写在分组里：{@link #anyOf(Consumer)} 生成 {@code (c1 OR c2 ...)}，
 *       {@link #allOf(Consumer)} 生成 {@code (c1 AND c2 ...)}，可任意嵌套。连接符属于分组而不是单个条件，
 *       因此不存在 AND / OR 混排的优先级问题。</li>
 *   <li>被跳过的条件（如 {@code xxxIfNotNull}、空白 LIKE）不参与分组；分组为空时忽略，只有一个条件时不加括号。</li>
 *   <li>{@code eq/ne(col, null)} 生成 {@code IS NULL / IS NOT NULL}；其他比较遇 null 抛出异常，可选条件请用
 *       {@code xxxIfNotNull}。</li>
 *   <li>{@code in(col, 空集合)} 生成恒假条件 {@code 1 = 0}；{@code notIn(col, 空集合)} 被忽略。</li>
 *   <li>LIKE / 正则系列的值为 null 或空白时忽略；{@code like/startsWith/endsWith} 按字面匹配并自动转义。</li>
 *   <li>子查询在外层 {@code build()} 时才生成；集合参数在调用时复制。</li>
 * </ul>
 * <p>
 * <b>安全约定</b>：所有 {@code column} 参数都会按标识符校验（{@code name}、{@code t.name} 或方言引号形式），
 * 非法时抛出 {@link IllegalArgumentException}；值一律参数绑定。需要任意 SQL 表达式时只能使用名称以
 * {@code Raw} 结尾的方法（{@link #whereRaw}、{@link #existsRaw}、{@link #scopeRaw}），
 * 这些方法的表达式会原样拼接，只能传入可信字符串，{@code ?} 数量必须与参数数量一致。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-11-23
 */
public interface WhereClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return WHERE 条件列表
   */
  ConditionList whereState();

  private T addCondition(final SqlPart part) {
    Conditions.add(whereState(), part);
    return self();
  }

  private String col(final String column) {
    return Conditions.column(dialect(), column);
  }

  // ==================== 通用比较 ====================

  /**
   * 添加 {@code column op value}（AND）。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值（IN 为集合/数组，BETWEEN 为 Range/2 个元素）
   * @return 构建器本身
   */
  default T where(final String column, final Oper op, final Object value) {
    return addCondition(Conditions.compare(dialect(), col(column), op, value));
  }

  // ==================== 原始表达式 ====================

  /**
   * 添加原始 SQL 表达式（AND）。表达式原样拼接，只能传入可信字符串。
   *
   * @param expr 表达式，{@code ?} 数量须与参数一致
   * @param params 参数
   * @return 构建器本身
   */
  default T whereRaw(final String expr, final Object... params) {
    Conditions.raw(whereState(), expr, params);
    return self();
  }

  // ==================== 比较 ====================

  /**
   * {@code column = value}；value 为 null 时生成 {@code IS NULL}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T eq(final String column, final Object value) {
    return where(column, Oper.EQ, value);
  }

  /**
   * value 非 null 时添加 {@code column = value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T eqIfNotNull(final String column, final Object value) {
    return value == null ? self() : eq(column, value);
  }

  /**
   * value 非空白时添加 {@code column = value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T eqIfNotBlank(final String column, final String value) {
    return StringUtils.isBlank(value) ? self() : eq(column, value);
  }

  /**
   * {@code column <> value}；value 为 null 时生成 {@code IS NOT NULL}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T ne(final String column, final Object value) {
    return where(column, Oper.NE, value);
  }

  /**
   * value 非 null 时添加 {@code column <> value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T neIfNotNull(final String column, final Object value) {
    return value == null ? self() : ne(column, value);
  }

  /**
   * {@code column > value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T gt(final String column, final Object value) {
    return where(column, Oper.GT, value);
  }

  /**
   * value 非 null 时添加 {@code column > value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T gtIfNotNull(final String column, final Object value) {
    return value == null ? self() : gt(column, value);
  }

  /**
   * {@code column >= value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T gte(final String column, final Object value) {
    return where(column, Oper.GTE, value);
  }

  /**
   * value 非 null 时添加 {@code column >= value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T gteIfNotNull(final String column, final Object value) {
    return value == null ? self() : gte(column, value);
  }

  /**
   * {@code column < value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T lt(final String column, final Object value) {
    return where(column, Oper.LT, value);
  }

  /**
   * value 非 null 时添加 {@code column < value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T ltIfNotNull(final String column, final Object value) {
    return value == null ? self() : lt(column, value);
  }

  /**
   * {@code column <= value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T lte(final String column, final Object value) {
    return where(column, Oper.LTE, value);
  }

  /**
   * value 非 null 时添加 {@code column <= value}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   */
  default T lteIfNotNull(final String column, final Object value) {
    return value == null ? self() : lte(column, value);
  }

  /**
   * {@code column IS NULL}。
   *
   * @param column 列名
   * @return 构建器本身
   */
  default T isNull(final String column) {
    return where(column, Oper.IS_NULL, null);
  }

  /**
   * {@code column IS NOT NULL}。
   *
   * @param column 列名
   * @return 构建器本身
   */
  default T isNotNull(final String column) {
    return where(column, Oper.IS_NOT_NULL, null);
  }

  // ==================== IN / BETWEEN ====================

  /**
   * {@code column IN (...)}；空集合生成 {@code 1 = 0}。
   *
   * @param column 列名
   * @param values 值集合
   * @return 构建器本身
   */
  default T in(final String column, final Collection<?> values) {
    return addCondition(Conditions.in(col(column), values, false));
  }

  /**
   * {@code column IN (...)}；空数组生成 {@code 1 = 0}。
   *
   * @param column 列名
   * @param values 值数组
   * @return 构建器本身
   */
  default T in(final String column, final Object[] values) {
    return in(column, values == null ? null : Arrays.asList(values));
  }

  /**
   * {@code column IN (子查询)}。
   *
   * @param column 列名
   * @param subQuery 子查询
   * @return 构建器本身
   */
  default T in(final String column, final SqlBuilder subQuery) {
    Conditions.subQuery(whereState(), col(column) + " IN (", subQuery);
    return self();
  }

  /**
   * 集合非空时添加 {@code column IN (...)}。
   *
   * @param column 列名
   * @param values 值集合
   * @return 构建器本身
   */
  default T inIfNotEmpty(final String column, final Collection<?> values) {
    return values == null || values.isEmpty() ? self() : in(column, values);
  }

  /**
   * 数组非空时添加 {@code column IN (...)}。
   *
   * @param column 列名
   * @param values 值数组
   * @return 构建器本身
   */
  default T inIfNotEmpty(final String column, final Object[] values) {
    return values == null || values.length == 0 ? self() : in(column, values);
  }

  /**
   * {@code column NOT IN (...)}；空集合时忽略。
   *
   * @param column 列名
   * @param values 值集合
   * @return 构建器本身
   */
  default T notIn(final String column, final Collection<?> values) {
    return addCondition(Conditions.in(col(column), values, true));
  }

  /**
   * {@code column NOT IN (...)}；空数组时忽略。
   *
   * @param column 列名
   * @param values 值数组
   * @return 构建器本身
   */
  default T notIn(final String column, final Object[] values) {
    return notIn(column, values == null ? null : Arrays.asList(values));
  }

  /**
   * {@code column NOT IN (子查询)}。
   *
   * @param column 列名
   * @param subQuery 子查询
   * @return 构建器本身
   */
  default T notIn(final String column, final SqlBuilder subQuery) {
    Conditions.subQuery(whereState(), col(column) + " NOT IN (", subQuery);
    return self();
  }

  /**
   * {@code column BETWEEN begin AND end}；只有一端非 null 时退化为 {@code >=} / {@code <=}，两端都为 null 时忽略。
   *
   * @param <V> 值类型
   * @param column 列名
   * @param begin 起始值
   * @param end 结束值
   * @return 构建器本身
   */
  default <V extends Comparable<? super V>> T between(final String column, final V begin, final V end) {
    return addCondition(Conditions.between(col(column), Oper.BETWEEN, Arrays.asList(begin, end)));
  }

  /**
   * 按 {@link Range} 添加 BETWEEN；range 为 null 时忽略。
   *
   * @param column 列名
   * @param range 范围
   * @return 构建器本身
   */
  default T between(final String column, final Range<?> range) {
    return range == null ? self()
        : addCondition(Conditions.between(col(column), Oper.BETWEEN, range));
  }

  /**
   * {@code column NOT BETWEEN begin AND end}；只有一端非 null 时退化为 {@code <} / {@code >}。
   *
   * @param <V> 值类型
   * @param column 列名
   * @param begin 起始值
   * @param end 结束值
   * @return 构建器本身
   */
  default <V extends Comparable<? super V>> T notBetween(final String column, final V begin, final V end) {
    return addCondition(Conditions.between(col(column), Oper.NOT_BETWEEN, Arrays.asList(begin, end)));
  }

  /**
   * 按 {@link Range} 添加 NOT BETWEEN；range 为 null 时忽略。
   *
   * @param column 列名
   * @param range 范围
   * @return 构建器本身
   */
  default T notBetween(final String column, final Range<?> range) {
    return range == null ? self()
        : addCondition(Conditions.between(col(column), Oper.NOT_BETWEEN, range));
  }

  // ==================== LIKE / 正则 ====================

  /**
   * 包含匹配 {@code LIKE '%value%'}（value 按字面转义）。
   *
   * @param column 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T like(final String column, final String value) {
    return addCondition(Conditions.like(col(column), false, "%", value, "%"));
  }

  /**
   * {@code NOT LIKE '%value%'}（value 按字面转义）。
   *
   * @param column 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T notLike(final String column, final String value) {
    return addCondition(Conditions.like(col(column), true, "%", value, "%"));
  }

  /**
   * 前缀匹配 {@code LIKE 'value%'}。
   *
   * @param column 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T startsWith(final String column, final String value) {
    return addCondition(Conditions.like(col(column), false, "", value, "%"));
  }

  /**
   * {@code NOT LIKE 'value%'}。
   *
   * @param column 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T notStartsWith(final String column, final String value) {
    return addCondition(Conditions.like(col(column), true, "", value, "%"));
  }

  /**
   * 后缀匹配 {@code LIKE '%value'}。
   *
   * @param column 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T endsWith(final String column, final String value) {
    return addCondition(Conditions.like(col(column), false, "%", value, ""));
  }

  /**
   * {@code NOT LIKE '%value'}。
   *
   * @param column 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T notEndsWith(final String column, final String value) {
    return addCondition(Conditions.like(col(column), true, "%", value, ""));
  }

  /**
   * 使用调用方提供的 LIKE 模式（不转义，模式作为参数绑定）。
   *
   * @param column 列名
   * @param pattern 模式，空白时忽略
   * @return 构建器本身
   */
  default T likePattern(final String column, final String pattern) {
    return addCondition(Conditions.likePattern(col(column), false, pattern));
  }

  /**
   * {@code NOT LIKE pattern}（不转义）。
   *
   * @param column 列名
   * @param pattern 模式，空白时忽略
   * @return 构建器本身
   */
  default T notLikePattern(final String column, final String pattern) {
    return addCondition(Conditions.likePattern(col(column), true, pattern));
  }

  /**
   * 正则匹配（语法取决于方言）。
   *
   * @param column 列名
   * @param pattern 正则，空白时忽略
   * @return 构建器本身
   */
  default T regexp(final String column, final String pattern) {
    return StringUtils.isBlank(pattern) ? self() : where(column, Oper.REGEXP, pattern);
  }

  /**
   * 正则不匹配。
   *
   * @param column 列名
   * @param pattern 正则，空白时忽略
   * @return 构建器本身
   */
  default T notRegexp(final String column, final String pattern) {
    return StringUtils.isBlank(pattern) ? self() : where(column, Oper.NOT_REGEXP, pattern);
  }

  // ==================== 多列 ====================

  /**
   * 任意一列满足条件：{@code (c1 op ? OR c2 op ? ...)}。
   *
   * @param columns 列名
   * @param op 比较或 LIKE 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T some(final String[] columns, final Oper op, final Object value) {
    return addCondition(Conditions.some(dialect(), columns, op, value));
  }

  /**
   * 任意一列包含 value。
   *
   * @param columns 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T someLike(final String[] columns, final String value) {
    return addCondition(Conditions.someLike(dialect(), columns, "%", value, "%"));
  }

  /**
   * 任意一列以 value 开头。
   *
   * @param columns 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T someStartsWith(final String[] columns, final String value) {
    return addCondition(Conditions.someLike(dialect(), columns, "", value, "%"));
  }

  /**
   * 任意一列以 value 结尾。
   *
   * @param columns 列名
   * @param value 值，空白时忽略
   * @return 构建器本身
   */
  default T someEndsWith(final String[] columns, final String value) {
    return addCondition(Conditions.someLike(dialect(), columns, "%", value, ""));
  }

  // ==================== 子查询 / 分组 ====================

  /**
   * {@code EXISTS (子查询)}。
   *
   * @param subQuery 子查询
   * @return 构建器本身
   */
  default T exists(final SqlBuilder subQuery) {
    Conditions.subQuery(whereState(), "EXISTS (", subQuery);
    return self();
  }

  /**
   * {@code EXISTS (原始子查询)}；子查询原样拼接，只能传入可信字符串。
   *
   * @param subQuery 子查询 SQL
   * @param params 参数
   * @return 构建器本身
   */
  default T existsRaw(final String subQuery, final Object... params) {
    whereState().add(true,
        SqlPart.of("EXISTS (" + Conditions.requireText(subQuery, "sub query") + ")", params));
    return self();
  }

  /**
   * {@code NOT EXISTS (子查询)}。
   *
   * @param subQuery 子查询
   * @return 构建器本身
   */
  default T notExists(final SqlBuilder subQuery) {
    Conditions.subQuery(whereState(), "NOT EXISTS (", subQuery);
    return self();
  }

  /**
   * {@code NOT EXISTS (原始子查询)}；子查询原样拼接，只能传入可信字符串。
   *
   * @param subQuery 子查询 SQL
   * @param params 参数
   * @return 构建器本身
   */
  default T notExistsRaw(final String subQuery, final Object... params) {
    whereState().add(true,
        SqlPart.of("NOT EXISTS (" + Conditions.requireText(subQuery, "sub query") + ")", params));
    return self();
  }

  /**
   * 任一条件成立：追加 {@code AND (c1 OR c2 ...)}。
   * <pre>{@code
   * .eq("status", 1).anyOf(g -> g.eq("type", "A").allOf(h -> h.eq("vip", true).gt("score", 90)))
   * // status = ? AND (type = ? OR (vip = ? AND score > ?))
   * }</pre>
   *
   * @param group 分组内容（组内条件以 OR 连接）
   * @return 构建器本身
   */
  default T anyOf(final Consumer<WhereGroup> group) {
    return addGroup(Logic.OR, group);
  }

  /**
   * 全部条件成立：追加 {@code AND (c1 AND c2 ...)}，通常嵌套在 {@link #anyOf(Consumer)} 中使用。
   *
   * @param group 分组内容（组内条件以 AND 连接）
   * @return 构建器本身
   */
  default T allOf(final Consumer<WhereGroup> group) {
    return addGroup(Logic.AND, group);
  }

  private T addGroup(final Logic joiner, final Consumer<WhereGroup> body) {
    final WhereGroup group = new WhereGroup(dialect(), joiner);
    body.accept(group);
    Conditions.group(whereState(), group.whereState());
    return self();
  }

  // ==================== 作用域（不可被绕过） ====================

  /**
   * 添加作用域条件：始终以 AND 置于其他条件之前（OR 只能出现在分组内，因此无法绕过）。
   * 适用于租户、数据权限、逻辑删除等强制过滤；不能在 anyOf / allOf 分组内使用。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T scope(final String column, final Oper op, final Object value) {
    final SqlPart part = Conditions.compare(dialect(), col(column), op, value);
    if (part != null) {
      whereState().addScope(true, part);
    }
    return self();
  }

  /**
   * 作用域等值条件，value 为 null 时生成 {@code IS NULL}。
   *
   * @param column 列名
   * @param value 值
   * @return 构建器本身
   * @see #scope(String, Oper, Object)
   */
  default T scopeEq(final String column, final Object value) {
    return scope(column, Oper.EQ, value);
  }

  /**
   * 原始作用域表达式；表达式原样拼接，只能传入可信字符串。
   *
   * @param expr 表达式
   * @param params 参数
   * @return 构建器本身
   * @see #scope(String, Oper, Object)
   */
  default T scopeRaw(final String expr, final Object... params) {
    whereState().addScope(false, SqlPart.of(Conditions.requireText(expr, "scope expression"), params));
    return self();
  }
}
