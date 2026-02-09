package io.mindspice.sjbdc;

public enum SjNamingStrategy {
    EXACT {
        @Override
        public String toColumnName(String componentName) {
            return componentName;
        }
    },
    SNAKE_CASE {
        @Override
        public String toColumnName(String componentName) {
            return toSnakeCase(componentName);
        }
    },
    NORMALIZED {
        @Override
        public String toColumnName(String componentName) {
            return componentName;
        }
    };

    public abstract String toColumnName(String componentName);

    private static String toSnakeCase(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) {
                    char prev = value.charAt(i - 1);
                    char next = i + 1 < value.length() ? value.charAt(i + 1) : 0;
                    boolean boundary = Character.isLowerCase(prev) || Character.isDigit(prev)
                            || (Character.isUpperCase(prev) && next != 0 && Character.isLowerCase(next));
                    if (boundary) {
                        sb.append('_');
                    }
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
