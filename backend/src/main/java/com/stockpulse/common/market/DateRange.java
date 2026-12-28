package com.stockpulse.common.market;

import java.time.LocalDate;

/** A range of calendar days, both ends included. */
public record DateRange(LocalDate from, LocalDate to) {
}
