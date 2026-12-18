// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import static cn.dinodev.sql.testutil.SqlAssert.assertSql;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.Oper;

@DisplayName("CASE WHEN 表达式")
class CaseWhenTest {

  @Test
  @DisplayName("多分支，结果值参数绑定，表达式原样拼接")
  void branches() {
    assertSql(CaseWhen.create().whenRaw("score >= ?", 90).then("A").whenRaw("score >= ?", 60).then("B").orElse("C"),
        "CASE WHEN score >= ? THEN ? WHEN score >= ? THEN ? ELSE ? END", 90, "A", 60, "B", "C");
    final CaseWhen cw = CaseWhen.create().whenRaw("a IS NULL").thenRaw("b").orElseRaw("a");
    assertSql(cw, "CASE WHEN a IS NULL THEN b ELSE a END");
    assertEquals(cw.getSql(), cw.toString());
  }

  @Test
  @DisplayName("类型化 WHEN 与列结果，列名按标识符校验")
  void typed() {
    assertSql(CaseWhen.create().when("score", Oper.GTE, 90).thenColumn("bonus").when("vip", Oper.EQ, null).then(0)
        .orElseColumn("t.base"), "CASE WHEN score >= ? THEN bonus WHEN vip IS NULL THEN ? ELSE t.base END", 90, 0);
    assertThrows(IllegalArgumentException.class, () -> CaseWhen.create().when("a OR 1", Oper.EQ, 1));
    assertThrows(IllegalArgumentException.class, () -> CaseWhen.create().when("a", Oper.REGEXP, "x"));
    assertThrows(IllegalArgumentException.class, () -> CaseWhen.create().when("a", Oper.NOT_IN, java.util.List.of()));
  }

  @Test
  @DisplayName("非法调用顺序与占位符不一致抛出异常")
  void invalid() {
    assertThrows(IllegalStateException.class, () -> CaseWhen.create().then(1));
    assertThrows(IllegalStateException.class, () -> CaseWhen.create().whenRaw("a").whenRaw("b"));
    assertThrows(IllegalStateException.class, () -> CaseWhen.create().orElse(1));
    assertThrows(IllegalStateException.class, () -> CaseWhen.create().whenRaw("a").build());
    assertThrows(IllegalStateException.class, () -> CaseWhen.create().whenRaw("a").then(1).orElse(2).orElse(3));
    assertThrows(IllegalStateException.class, () -> CaseWhen.create().whenRaw("a").then(1).orElse(2).whenRaw("b"));
    assertThrows(IllegalArgumentException.class, () -> CaseWhen.create().whenRaw(" "));
    assertThrows(IllegalArgumentException.class, () -> CaseWhen.create().whenRaw("a = ?"));
    assertEquals("CASE <incomplete>", CaseWhen.create().whenRaw("a").toString());
  }
}
