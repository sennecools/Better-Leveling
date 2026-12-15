package com.betterleveling.core.storage;

@FunctionalInterface
public interface TxWork<T> {

    T run(Tx tx);
}
