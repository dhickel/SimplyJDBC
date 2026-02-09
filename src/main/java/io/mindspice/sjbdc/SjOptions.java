package io.mindspice.sjbdc;

public final class SjOptions {
    public enum EmptyListPolicy {
        NULL,
        ERROR
    }

    public static final SjOptions DEFAULT = SjOptions.builder().build();

    private final boolean strictNamedParameters;
    private final boolean strictEnumMapping;
    private final EmptyListPolicy emptyListPolicy;
    private final int maxListExpansion;
    private final SjLogger logger;

    private SjOptions(Builder builder) {
        this.strictNamedParameters = builder.strictNamedParameters;
        this.strictEnumMapping = builder.strictEnumMapping;
        this.emptyListPolicy = builder.emptyListPolicy;
        this.maxListExpansion = builder.maxListExpansion;
        this.logger = builder.logger;
    }

    public boolean strictNamedParameters() {
        return strictNamedParameters;
    }

    public boolean strictEnumMapping() {
        return strictEnumMapping;
    }

    public EmptyListPolicy emptyListPolicy() {
        return emptyListPolicy;
    }

    public int maxListExpansion() {
        return maxListExpansion;
    }

    public SjLogger logger() {
        return logger;
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public String toString() {
        return "SjOptions{" +
                "strictNamedParameters=" + strictNamedParameters +
                ", strictEnumMapping=" + strictEnumMapping +
                ", emptyListPolicy=" + emptyListPolicy +
                ", maxListExpansion=" + maxListExpansion +
                '}';
    }

    public static final class Builder {
        private boolean strictNamedParameters = true;
        private boolean strictEnumMapping = true;
        private EmptyListPolicy emptyListPolicy = EmptyListPolicy.NULL;
        private int maxListExpansion = 10000;
        private SjLogger logger = SjLogger.NO_OP;

        public Builder strictNamedParameters(boolean strictNamedParameters) {
            this.strictNamedParameters = strictNamedParameters;
            return this;
        }

        public Builder strictEnumMapping(boolean strictEnumMapping) {
            this.strictEnumMapping = strictEnumMapping;
            return this;
        }

        public Builder emptyListPolicy(EmptyListPolicy emptyListPolicy) {
            if (emptyListPolicy != null) {
                this.emptyListPolicy = emptyListPolicy;
            }
            return this;
        }

        public Builder maxListExpansion(int maxListExpansion) {
            if (maxListExpansion > 0) {
                this.maxListExpansion = maxListExpansion;
            }
            return this;
        }

        public Builder logger(SjLogger logger) {
            if (logger != null) {
                this.logger = logger;
            }
            return this;
        }

        public SjOptions build() {
            return new SjOptions(this);
        }
    }
}
