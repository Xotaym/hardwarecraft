package com.hardwarestudio.arduino;

public final class StudioException extends RuntimeException {
    private final String key;
    private final transient Object[] args;

    public StudioException(String key, Object... args) {
        super(key);
        this.key = key;
        this.args = args;
    }

    public String key() {
        return key;
    }

    public Object[] args() {
        return args;
    }
}
