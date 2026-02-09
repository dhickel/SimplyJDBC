package io.mindspice.sjbdc;

import java.util.Optional;

/**
 * Represents a scalar value that may be NULL.
 *
 * @param <T> The underlying value type.
 */
public sealed interface SjScalar<T> permits SjScalar.Value, SjScalar.Null {
    /**
     * Returns true if this represents a SQL NULL.
     */
    boolean isNull();

    /**
     * Returns true if this holds a non-null value.
     */
    default boolean isPresent() {
        return !isNull();
    }

    /**
     * Returns the underlying value. For NULL, this returns null.
     */
    T value();

    /**
     * Returns the underlying value as an Optional.
     */
    default Optional<T> asOptional() {
        return isNull() ? Optional.empty() : Optional.ofNullable(value());
    }

    /**
     * Wraps a value, converting null into SjScalar.Null.
     */
    static <T> SjScalar<T> of(T value) {
        return value == null ? nullValue() : new Value<>(value);
    }

    /**
     * Returns the NULL singleton.
     */
    @SuppressWarnings("unchecked")
    static <T> SjScalar<T> nullValue() {
        return (SjScalar<T>) Null.INSTANCE;
    }

    /**
     * A non-null scalar value.
     */
    record Value<T>(T value) implements SjScalar<T> {
        @Override
        public boolean isNull() {
            return false;
        }
    }

    /**
     * Singleton NULL value.
     */
    final class Null implements SjScalar<Object> {
        static final Null INSTANCE = new Null();

        private Null() {}

        @Override
        public boolean isNull() {
            return true;
        }

        @Override
        public Object value() {
            return null;
        }

        @Override
        public String toString() {
            return "SjScalar.Null";
        }
    }
}
