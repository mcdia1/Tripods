package com.raiiiden.lambent.api;

@FunctionalInterface
public interface LightSource {
    void collect(LightFrame frame);
}
