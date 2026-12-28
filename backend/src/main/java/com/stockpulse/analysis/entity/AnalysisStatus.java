package com.stockpulse.analysis.entity;

public enum AnalysisStatus {
    RUNNING,
    /** Every strategy was analysed. */
    SUCCESS,
    /** Some strategies were analysed, others failed. */
    PARTIAL,
    FAILED
}
