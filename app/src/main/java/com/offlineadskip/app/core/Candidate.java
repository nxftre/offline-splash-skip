package com.offlineadskip.app.core;

public final class Candidate {

    public final SkipRule rule;
    public final Selector selector;
    public final NodeSnapshot node;
    public final int score;
    public final String key;

    public Candidate(SkipRule rule, Selector selector, NodeSnapshot node, int score, String key) {
        this.rule = rule;
        this.selector = selector;
        this.node = node;
        this.score = score;
        this.key = key;
    }
}
