package com.example.detective.prompt;

import com.example.detective.model.DetectiveCharacter;

public enum DialogueMode {
    CHARACTER,
    CASE_ASSISTANT;

    public static DialogueMode forCharacter(DetectiveCharacter character) {
        if ("case-assistant".equals(character.getKey())
                || "INVESTIGATOR_ASSISTANT".equals(character.getType())) {
            return CASE_ASSISTANT;
        }
        return CHARACTER;
    }
}
