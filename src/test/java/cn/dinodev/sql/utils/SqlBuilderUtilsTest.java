// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.Oper;
import cn.dinodev.sql.SqlFragment;

@DisplayName("工具方法")
class SqlBuilderUtilsTest {

  @Test
  @DisplayName("LIKE 转义")
  void escapeLike() {
    assertEquals("a!%b!_c!!", SqlBuilderUtils.escapeLike("a%b_c!"));
    final String plain = "abc";
    assertSame(plain, SqlBuilderUtils.escapeLike(plain));
    assertNull(SqlBuilderUtils.escapeLike(null));
    assertFalse(SqlBuilderUtils.needsLikeEscape(null));
  }

  @Test
  @DisplayName("标识符校验")
  void identifiers() {
    assertTrue(SqlBuilderUtils.isSimpleIdentifier("t.create_at"));
    assertTrue(SqlBuilderUtils.isSimpleIdentifier("_a$1"));
    assertFalse(SqlBuilderUtils.isSimpleIdentifier("1a"));
    assertFalse(SqlBuilderUtils.isSimpleIdentifier("a b"));
    assertFalse(SqlBuilderUtils.isSimpleIdentifier("a."));
    assertFalse(SqlBuilderUtils.isSimpleIdentifier(null));
    assertTrue(SqlBuilderUtils.isSimpleIdentifier("\"order\""));
    assertTrue(SqlBuilderUtils.isSimpleIdentifier("s.\"Tbl Name\".`c`"));
    assertFalse(SqlBuilderUtils.isSimpleIdentifier("\"a\"\"b\""));
    assertFalse(SqlBuilderUtils.isSimpleIdentifier("\"\""));
    assertThrows(IllegalArgumentException.class, () -> SqlBuilderUtils.requireIdentifier("id DESC"));
  }

  @Test
  @DisplayName("占位符计数：忽略字面量中的问号与 ?? 转义")
  void countPlaceholders() {
    assertEquals(2, SqlBuilderUtils.countPlaceholders("a = ? AND b = '?' AND c = ?"));
    assertEquals(1, SqlBuilderUtils.countPlaceholders("data ?? 'k' AND id = ?"));
    assertEquals(0, SqlBuilderUtils.countPlaceholders(null));
    assertEquals("it''s", SqlBuilderUtils.escapeStringLiteral("it's"));
    assertNull(SqlBuilderUtils.escapeStringLiteral(null));
  }

  @Test
  @DisplayName("Oper 与 SqlFragment")
  void operAndFragment() {
    assertEquals("a IN (?, ?)", Oper.IN.makeExpr("a", "?, ?"));
    assertThrows(IllegalArgumentException.class, () -> Oper.IN.makeExpr("a"));
    assertTrue(Oper.LIKE.isComparison());
    assertFalse(Oper.IS_NULL.hasValue());
    assertEquals(">=", Oper.GTE.toString());
    final SqlFragment f = SqlFragment.of("a = ?", (Object) null);
    assertEquals(1, f.getParamCount());
    assertSame(f, f.build());
    assertThrows(UnsupportedOperationException.class, () -> f.params().add(1));
    assertTrue(StringUtils.isNotBlank("x"));
  }
}
