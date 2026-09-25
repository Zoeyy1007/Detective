package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.model.UserAccount;
import com.example.detective.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class BackstageServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final BackstageService service = new BackstageService(users, jdbc);

    @Test
    void grantsCreatorAccessAndAuditsTheChange() {
        UUID actorId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        UserAccount player = UserAccount.registerPlayer("player@example.com", "Player", "hash");
        when(users.findByIdForUpdate(targetId)).thenReturn(Optional.of(player));

        var updated = service.setCreatorAccess(actorId, targetId, true);

        assertThat(player.isCreatorActivated()).isTrue();
        assertThat(updated.creatorActivated()).isTrue();
        verify(jdbc).update(
                anyString(), any(UUID.class), eq(actorId), eq(targetId), eq(true), any(Instant.class)
        );
    }

    @Test
    void refusesToRemoveCreatorAccessFromABackstageAdministrator() {
        UUID targetId = UUID.randomUUID();
        UserAccount administrator = mock(UserAccount.class);
        when(administrator.isBackstageAdmin()).thenReturn(true);
        when(users.findByIdForUpdate(targetId)).thenReturn(Optional.of(administrator));

        assertThatThrownBy(() -> service.setCreatorAccess(UUID.randomUUID(), targetId, false))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("must retain creator access");
    }
}
