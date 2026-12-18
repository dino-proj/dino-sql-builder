// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.List;

/**
 * 条件列表（内部使用）。同一列表内的条件使用同一个连接符：顶层 WHERE / HAVING 固定为 AND，
 * {@code anyOf} 分组为 OR，{@code allOf} 分组为 AND。作用域条件只允许出现在顶层，且排在最前。
 */
final class ConditionList {

  private record Condition(boolean atomic, SqlPart part) {
  }

  private final Logic joiner;
  private final boolean group;
  private final List<Condition> scopes = new ArrayList<>();
  private final List<Condition> conditions = new ArrayList<>();

  ConditionList() {
    this(Logic.AND, false);
  }

  ConditionList(final Logic joiner, final boolean group) {
    this.joiner = joiner;
    this.group = group;
  }

  void add(final boolean atomic, final SqlPart part) {
    conditions.add(new Condition(atomic, part));
  }

  void addScope(final boolean atomic, final SqlPart part) {
    if (group) {
      throw new UnsupportedOperationException("scope conditions cannot be used inside anyOf/allOf groups");
    }
    scopes.add(new Condition(atomic, part));
  }

  boolean isEmpty() {
    return conditions.isEmpty() && scopes.isEmpty();
  }

  boolean hasConditions() {
    return !conditions.isEmpty();
  }

  int size() {
    return conditions.size() + scopes.size();
  }

  /**
   * 只有一个条件时，该条件是否是原子的（无需括号）。
   */
  boolean singleAtomic() {
    return size() == 1 && (scopes.isEmpty() ? conditions : scopes).get(0).atomic;
  }

  void render(final SqlBuffer out, final String keyword) {
    if (!isEmpty()) {
      out.append(keyword);
      renderBody(out);
    }
  }

  void renderBody(final SqlBuffer out) {
    final boolean multi = size() > 1;
    final String sep = " " + joiner.name() + " ";
    boolean first = true;
    for (List<Condition> list : List.of(scopes, conditions)) {
      for (Condition c : list) {
        if (!first) {
          out.append(sep);
        }
        first = false;
        if (c.atomic || !multi) {
          c.part.render(out);
        } else {
          out.append('(');
          c.part.render(out);
          out.append(')');
        }
      }
    }
  }
}
