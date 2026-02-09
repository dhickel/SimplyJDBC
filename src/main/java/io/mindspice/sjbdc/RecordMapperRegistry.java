package io.mindspice.sjbdc;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

final class RecordMapperRegistry {
    private final ConcurrentMap<Class<?>, RecordMapper<?>> cache = new ConcurrentHashMap<>();
    private final SjOptions options;

    RecordMapperRegistry(SjOptions options) {
        this.options = options == null ? SjOptions.DEFAULT : options;
    }

    @SuppressWarnings("unchecked")
    <T> RecordMapper<T> mapperFor(Class<T> type) {
        return (RecordMapper<T>) cache.computeIfAbsent(type, key -> new RecordMapper<>(key, options));
    }
}
