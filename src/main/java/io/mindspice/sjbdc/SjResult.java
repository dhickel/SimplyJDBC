package io.mindspice.sjbdc;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A monadic result type that holds either a list of rows (Success) or an exception (Failure).
 *
 * @param <T> The type of the record.
 */
public final class SjResult<T> {
    private final List<T> rows;
    private final SjException error;

    private SjResult(List<T> rows, SjException error) {
        this.rows = rows;
        this.error = error;
    }

    /**
     * Creates a successful result.
     */
    public static <T> SjResult<T> success(List<T> rows) {
        return new SjResult<>(rows != null ? rows : Collections.emptyList(), null);
    }

    /**
     * Creates a failed result.
     */
    public static <T> SjResult<T> failure(SjException error) {
        return new SjResult<>(null, error);
    }

    /**
     * Checks if the operation was successful.
     */
    public boolean isSuccess() {
        return error == null;
    }

    /**
     * Checks if the operation failed.
     */
    public boolean isFailure() {
        return error != null;
    }

    /**
     * Returns the rows if successful, otherwise throws the underlying exception.
     */
    public List<T> rows() {
        if (isFailure()) {
            throw error;
        }
        return rows;
    }

    /**
     * Returns the exception if failed, otherwise returns null (or Optional.empty equivalent).
     */
    public Optional<SjException> error() {
        return Optional.ofNullable(error);
    }

    /**
     * Returns the first row if present, otherwise empty. Throws if failure.
     */
    public Optional<T> first() {
        if (isFailure()) {
            throw error;
        }
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public boolean isEmpty() {
        if (isFailure()) {
            throw error;
        }
        return rows.isEmpty();
    }

    public int size() {
        if (isFailure()) {
            throw error;
        }
        return rows.size();
    }

    /**
     * Executes the consumer if the result is a failure.
     */
    public SjResult<T> onError(Consumer<SjException> consumer) {
        if (isFailure()) {
            consumer.accept(error);
        }
        return this;
    }

    /**
     * Executes the consumer if the result is a success.
     */
    public SjResult<T> onSuccess(Consumer<List<T>> consumer) {
        if (isSuccess()) {
            consumer.accept(rows);
        }
        return this;
    }

    /**
     * Maps the rows to a new type if successful.
     */
    public <R> SjResult<R> map(Function<List<T>, List<R>> mapper) {
        if (isFailure()) {
            return SjResult.failure(error);
        }
        try {
            return SjResult.success(mapper.apply(rows));
        } catch (Exception e) {
            return SjResult.failure(new SjException("Mapping failed", e));
        }
    }

    @Override
    public String toString() {
        return isSuccess() ? "SjResult.Success(" + rows + ")" : "SjResult.Failure(" + error + ")";
    }
}
