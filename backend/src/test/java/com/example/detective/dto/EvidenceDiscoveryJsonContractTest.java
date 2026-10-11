package com.example.detective.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.dto.CreatorDtos.EvidenceInput;
import com.example.detective.model.EvidenceCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class EvidenceDiscoveryJsonContractTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void readsAndRoundTripsCategorySpecificConfiguration() {
        var input = mapper.readValue("""
                {"key":"record", "initialVisible":false, "sortOrder":0, "category":"RECORD", "recordSearch":{
                    "system":"CCTV", "locations":["Micy Mall"], "aliases":["check the mall camera"],
                    "searchSynopsis":"Parking-lot camera index."
                }}
                """, EvidenceInput.class);
        assertThat(input.category()).isEqualTo(EvidenceCategory.RECORD);
        assertThat(input.recordSearch().subjects()).isEmpty();
        assertThat(mapper.readValue(mapper.writeValueAsString(input), EvidenceInput.class)).isEqualTo(input);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"category\":\"UNKNOWN\"",
            "\"category\":{}",
            "\"category\":1",
            "\"testimony\":{\"unlockMode\":\"UNKNOWN\"}",
            "\"testimony\":{\"unlockMode\":1}",
            "\"testimony\":{\"disclosureCondition\":{\"type\":\"UNKNOWN\"}}",
            "\"recordSearch\":{\"aliases\":\"camera\"}",
            "\"recordSearch\":{\"aliases\":[{}]}",
            "\"recordSearch\":{\"aliases\":[123]}",
            "\"recordSearch\":{\"system\":123}"
    })
    void rejectsMalformedCategorySpecificValues(String fields) {
        assertThatThrownBy(() -> mapper.readValue("{\"initialVisible\":false,\"sortOrder\":0," + fields + "}", EvidenceInput.class))
                .isInstanceOf(tools.jackson.core.JacksonException.class);
    }
}
