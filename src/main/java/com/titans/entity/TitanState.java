package com.titans.entity;

/** The larger condition of a Titan, on top of {@link TitanAccess}. */
public enum TitanState {
    NORMAL,
    /** Armour gone, reactor burning down. The pilot should leave. */
    DOOMED,
    /** Falling from orbit after a call-in. */
    DROPPING,
    /** Down on one knee after the landing, then standing up. */
    LANDED,
    /** Kneeling at rest because nobody is around. */
    RESTING;

    public static final int LANDED_TICKS = 46;
    private static final TitanState[] VALUES = values();

    static TitanState fromId(int id) {
        return VALUES[Math.clamp(id, 0, VALUES.length - 1)];
    }
}
