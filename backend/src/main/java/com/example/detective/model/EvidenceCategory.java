package com.example.detective.model;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum EvidenceCategory {
    TESTIMONY,
    RECORD;

    @JsonCreator
    public static EvidenceCategory fromJson(Object value) {
        if (!(value instanceof String text)) throw new IllegalArgumentException("Evidence category must be text.");
        return valueOf(text);
    }
}
