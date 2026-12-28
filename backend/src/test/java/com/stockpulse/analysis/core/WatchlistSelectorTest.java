package com.stockpulse.analysis.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.analysis.core.WatchlistSelector.Candidate;
import com.stockpulse.analysis.core.WatchlistSelector.Selection;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class WatchlistSelectorTest {

    @Test
    void stocksMeetingTheConditionsAreRankedByScoreHighestFirst() {
        List<Selection> result = WatchlistSelector.select(List.of(
                candidate("AAA", true, "55.10"),
                candidate("BBB", true, "81.00"),
                candidate("CCC", false, "99.00"),
                candidate("DDD", true, "70.25")), null, 10);

        assertThat(result).containsExactly(
                new Selection("AAA", true, true, 3),
                new Selection("BBB", true, true, 1),
                new Selection("CCC", true, false, null),
                new Selection("DDD", true, true, 2));
    }

    @Test
    void aLowestScoreKeepsLowerAndMissingScoresOut() {
        List<Selection> result = WatchlistSelector.select(List.of(
                candidate("AAA", true, "59.99"),
                candidate("BBB", true, "60.00"),
                candidate("CCC", true, null),
                candidate("DDD", false, "90.00")), 60, 10);

        assertThat(result).containsExactly(
                new Selection("AAA", false, false, null),
                new Selection("BBB", true, true, 1),
                new Selection("CCC", false, false, null),
                // Meets the score but not the conditions.
                new Selection("DDD", true, false, null));
    }

    @Test
    void theListHoldsNoMoreThanItsMaximum() {
        List<Selection> result = WatchlistSelector.select(List.of(
                candidate("AAA", true, "50"),
                candidate("BBB", true, "70"),
                candidate("CCC", true, "60")), null, 2);

        assertThat(result).extracting(Selection::selected).containsExactly(false, true, true);
        assertThat(result).extracting(Selection::rank).containsExactly(null, 1, 2);
    }

    @Test
    void equalScoresAreOrderedBySymbolAndStocksWithoutAScoreComeLast() {
        List<Selection> result = WatchlistSelector.select(List.of(
                candidate("ZZZ", true, "70"),
                candidate("NOSCORE", true, null),
                candidate("AAA", true, "70")), null, 10);

        assertThat(result).extracting(Selection::rank).containsExactly(2, 3, 1);
    }

    @Test
    void nothingQualifyingGivesAnEmptyList() {
        assertThat(WatchlistSelector.select(List.of(candidate("AAA", false, "90")), 60, 5))
                .containsExactly(new Selection("AAA", true, false, null));
        assertThat(WatchlistSelector.select(List.of(), 60, 5)).isEmpty();
    }

    @Test
    void badInputIsRefused() {
        assertThatThrownBy(() -> WatchlistSelector.select(List.of(), null, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> WatchlistSelector.select(
                List.of(candidate("AAA", true, "1"), candidate("AAA", true, "2")), null, 5))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Stock listed twice: AAA");
    }

    private static Candidate candidate(String symbol, boolean conditionsMet, String score) {
        return new Candidate(symbol, conditionsMet, score == null ? null : new BigDecimal(score));
    }
}
