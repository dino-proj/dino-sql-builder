// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import cn.dinodev.sql.JsonPath;
import cn.dinodev.sql.JsonType;
import cn.dinodev.sql.SqlFragment;

/**
 * JSON/JSONB 操作方言接口。
 * <p>
 * 所有 JSON 路径与键名都以<b>参数绑定</b>方式传递（不会拼接进 SQL 字面量），从根本上避免注入和转义问题。
 * 返回的 {@link SqlFragment} 中参数按 SQL 占位符顺序排列。
 *
 * @author Cody Lu
 * @since 2024-12-04
 */
public interface JsonDialect {

  /**
   * @return 方言名称
   */
  String getDialectName();

  /**
   * 生成 JSON 值参数占位表达式，如 PostgreSQL 的 {@code ?::jsonb}、MySQL 的 {@code ?}。
   *
   * @param type JSON 类型
   * @return 占位表达式
   */
  String makeTypeCast(JsonType type);

  /**
   * 将路径格式化为数据库可识别的路径参数值。
   * <ul>
   *   <li>MySQL：{@code $.a."b.c"[0]}</li>
   *   <li>PostgreSQL：文本数组 {@code {a,"b,c",0}}</li>
   * </ul>
   *
   * @param path JSON 路径
   * @return 路径参数值
   */
  String formatPath(JsonPath path);

  /**
   * 合并 JSON 对象。
   *
   * @param type JSON 类型
   * @param column 列或当前表达式
   * @param value 要合并的 JSON 文本
   * @return SQL 片段
   */
  SqlFragment jsonMerge(JsonType type, String column, Object value);

  /**
   * 设置指定路径的值。
   *
   * @param type JSON 类型
   * @param column 列或当前表达式
   * @param path 路径
   * @param value JSON 文本值
   * @param createMissing 路径不存在时是否创建
   * @return SQL 片段
   */
  SqlFragment jsonSetPath(JsonType type, String column, JsonPath path, Object value, boolean createMissing);

  /**
   * 删除顶层键。
   *
   * @param type JSON 类型
   * @param column 列或当前表达式
   * @param keys 键名，至少一个
   * @return SQL 片段
   */
  SqlFragment jsonRemoveKeys(JsonType type, String column, String... keys);

  /**
   * 删除指定路径。
   *
   * @param type JSON 类型
   * @param column 列或当前表达式
   * @param path 路径
   * @return SQL 片段
   */
  SqlFragment jsonRemovePath(JsonType type, String column, JsonPath path);

  /**
   * 在数组末尾追加元素。
   *
   * @param type JSON 类型
   * @param column 列或当前表达式
   * @param value JSON 文本值
   * @return SQL 片段
   */
  SqlFragment jsonArrayAppend(JsonType type, String column, Object value);

  /**
   * 在数组开头插入元素。
   *
   * @param type JSON 类型
   * @param column 列或当前表达式
   * @param value JSON 文本值
   * @return SQL 片段
   */
  SqlFragment jsonArrayPrepend(JsonType type, String column, Object value);

  /**
   * 移除值为 null 的字段。
   *
   * @param type JSON 类型
   * @param column 列或当前表达式
   * @return SQL 表达式
   */
  String makeJsonStripNulls(JsonType type, String column);
}
