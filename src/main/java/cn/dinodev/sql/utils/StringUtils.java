// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.utils;

/**
 * 字符串工具（命名转换与空白判断）。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public final class StringUtils {

  private static final char UNDERSCORE = '_';

  private StringUtils() {
  }

  /**
   * 下划线转驼峰：{@code user_name} → {@code userName}。
   *
   * @param name 名称
   * @return 驼峰名称；null 或空白原样返回
   */
  public static String toCamel(final String name) {
    if (isBlank(name)) {
      return name;
    }
    final StringBuilder result = new StringBuilder(name.length());
    boolean nextIsUpper = false;
    for (int i = 0; i < name.length(); i++) {
      final char c = name.charAt(i);
      if (c == UNDERSCORE) {
        nextIsUpper = result.length() > 0;
      } else if (nextIsUpper) {
        result.append(Character.toUpperCase(c));
        nextIsUpper = false;
      } else {
        result.append(Character.toLowerCase(c));
      }
    }
    return result.toString();
  }

  /**
   * 驼峰转下划线：{@code userName} → {@code user_name}，连续大写视为一个单词（{@code URL} → {@code url}）。
   *
   * @param name 名称
   * @return 下划线名称；null 原样返回
   */
  public static String toSnake(final String name) {
    if (name == null) {
      return null;
    }
    final StringBuilder result = new StringBuilder(name.length() + 8);
    boolean prevUpper = false;
    for (int i = 0; i < name.length(); i++) {
      final char c = name.charAt(i);
      if (i == 0 && c == UNDERSCORE) {
        continue;
      }
      if (Character.isUpperCase(c)) {
        if (!prevUpper && result.length() > 0 && result.charAt(result.length() - 1) != UNDERSCORE) {
          result.append(UNDERSCORE);
        }
        result.append(Character.toLowerCase(c));
        prevUpper = true;
      } else {
        result.append(c);
        prevUpper = false;
      }
    }
    return result.length() > 0 ? result.toString() : name;
  }

  /**
   * @param cs 字符序列
   * @return null、空或全为空白时返回 true
   */
  public static boolean isBlank(final CharSequence cs) {
    return cs == null || cs.toString().isBlank();
  }

  /**
   * @param cs 字符序列
   * @return 含非空白字符时返回 true
   */
  public static boolean isNotBlank(final CharSequence cs) {
    return !isBlank(cs);
  }
}
