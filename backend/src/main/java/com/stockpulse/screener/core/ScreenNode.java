package com.stockpulse.screener.core;

/** A part of a screen: a group of parts, or a single condition. */
public sealed interface ScreenNode permits ConditionGroup, ScreenCondition {
}
