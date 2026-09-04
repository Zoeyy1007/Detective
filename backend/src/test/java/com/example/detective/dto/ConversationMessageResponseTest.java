package com.example.detective.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ConversationMessageResponseTest {
    @Test
    void exposesPresentedEvidenceWithoutExposingInternalInputContext() {
        assertThat(Arrays.stream(ConversationMessageResponse.class.getRecordComponents())
                .map(component -> component.getName()))
                .contains("presentedEvidenceKey")
                .doesNotContain("inputContext");
    }
}
