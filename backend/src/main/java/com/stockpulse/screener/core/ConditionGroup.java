package com.stockpulse.screener.core;

import java.util.List;

/**
 * Several conditions or groups combined with AND or OR.
 *
 * @param match    whether all members or any member must be met
 * @param children the members, at least one
 */
public record ConditionGroup(GroupMatch match, List<ScreenNode> children) implements ScreenNode {

    public ConditionGroup {
        if (match == null) {
            throw new InvalidScreenException("A group must say whether all or any of its conditions apply.");
        }
        if (children == null || children.isEmpty()) {
            throw new InvalidScreenException("A group needs at least one condition.");
        }
        children = List.copyOf(children);
    }

    public static ConditionGroup all(ScreenNode... children) {
        return new ConditionGroup(GroupMatch.ALL, List.of(children));
    }

    public static ConditionGroup any(ScreenNode... children) {
        return new ConditionGroup(GroupMatch.ANY, List.of(children));
    }
}
