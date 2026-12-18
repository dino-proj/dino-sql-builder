// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql;

/**
 * 行锁等待策略。
 *
 * @author Cody Lu
 * @since 2026-12-17
 */
public enum LockWait {
  /** 默认：等待锁释放 */
  WAIT,
  /** 无法获取锁时立即报错：{@code NOWAIT} */
  NOWAIT,
  /** 跳过已被锁定的行：{@code SKIP LOCKED} */
  SKIP_LOCKED
}
