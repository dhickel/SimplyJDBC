package io.mindspice.sjbdc;

import java.util.List;

/**
 * A functional interface for logging SQL execution.
 */
@FunctionalInterface
public interface SjLogger {
    void log(String sql, List<?> params);

    /**
     * A no-op logger that does nothing.
     */
    SjLogger NO_OP = (sql, params) -> {};

    /**
     * A simple logger that prints to System.out.
     * Intended for development only; parameter values are redacted.
     */
    SjLogger SYSTEM_OUT = (sql, params) -> 
        System.out.println("SQL: " + sql + " | Params: (count=" + (params == null ? 0 : params.size()) + ")");
}
