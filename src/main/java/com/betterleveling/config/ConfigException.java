package com.betterleveling.config;

/** A config file that cannot be read or does not validate; the message names the JSON path and problem. */
public final class ConfigException extends Exception {

    public ConfigException(String message) {
        super(message);
    }

    public ConfigException(String message, Throwable cause) {
        super(message, cause);
    }
}
