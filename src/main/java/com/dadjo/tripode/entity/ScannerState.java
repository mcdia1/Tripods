package com.dadjo.tripode.entity;

public enum ScannerState {
    IDLE, BRAKING, CROUCHING, DEPLOYING, ACTIVE, RETRACTING, FOLDING, STANDING, EMERGENCY;

    public ScannerState cancel() {
        return switch (this) {
            case BRAKING -> IDLE;
            case CROUCHING -> STANDING;
            case DEPLOYING, ACTIVE -> RETRACTING;
            default -> this;
        };
    }
}
