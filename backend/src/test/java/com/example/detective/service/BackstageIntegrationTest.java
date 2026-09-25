package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class BackstageIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private BackstageService backstage;

    @Test
    void readsBootstrappedAdministratorAndEmptyUsageSummary() {
        var administrators = backstage.users("system.testing");
        var metrics = backstage.metrics();

        assertThat(administrators).singleElement().satisfies(user -> {
            assertThat(user.backstageAdmin()).isTrue();
            assertThat(user.creatorActivated()).isTrue();
        });
        assertThat(metrics.summary().games()).isZero();
        assertThat(metrics.summary().dialogueCalls()).isZero();
        assertThat(metrics.games()).isEmpty();
        assertThat(metrics.dialogues()).isEmpty();
    }
}
