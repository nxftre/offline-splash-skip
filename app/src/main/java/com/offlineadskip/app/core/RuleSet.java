package com.offlineadskip.app.core;

import java.util.List;

public final class RuleSet {

    public final Globals globals;
    public final List<SkipRule> rules;
    public final List<String> warnings;

    public RuleSet(Globals globals, List<SkipRule> rules, List<String> warnings) {
        this.globals = globals;
        this.rules = rules;
        this.warnings = warnings;
    }

    public SkipRule find(String id) {
        if (id == null) {
            return null;
        }
        for (SkipRule rule : rules) {
            if (id.equals(rule.id)) {
                return rule;
            }
        }
        return null;
    }
}
