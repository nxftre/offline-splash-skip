package com.offlineadskip.app.core;

public final class Decision {

    public enum Type {
        IDLE,
        CLICK,
        RECHECK
    }

    public final Type type;
    public final Candidate candidate;
    public final long delayMs;
    public final String reason;

    private Decision(Type type, Candidate candidate, long delayMs, String reason) {
        this.type = type;
        this.candidate = candidate;
        this.delayMs = delayMs;
        this.reason = reason;
    }

    public static Decision idle(String reason) {
        return new Decision(Type.IDLE, null, 0, reason);
    }

    public static Decision click(Candidate candidate, String reason) {
        return new Decision(Type.CLICK, candidate, 0, reason);
    }

    public static Decision recheck(long delayMs, String reason) {
        return new Decision(Type.RECHECK, null, delayMs, reason);
    }

    public boolean shouldClick() {
        return type == Type.CLICK && candidate != null;
    }
}
