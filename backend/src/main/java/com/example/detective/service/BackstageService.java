package com.example.detective.service;

import com.example.detective.dto.BackstageDtos.GameMetrics;
import com.example.detective.dto.BackstageDtos.DialogueMetrics;
import com.example.detective.dto.BackstageDtos.MetricsResponse;
import com.example.detective.dto.BackstageDtos.MetricsSummary;
import com.example.detective.dto.BackstageDtos.UserSummary;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.UserRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BackstageService {
    private static final String USAGE_CTES = """
            with message_usage as (
                select c.game_session_id,
                       count(*) filter (where m.message_role = 'CHARACTER' and m.model is not null) as dialogue_calls,
                       coalesce(sum(m.prompt_tokens) filter (where m.message_role = 'CHARACTER'), 0) as prompt_tokens,
                       coalesce(sum(m.completion_tokens) filter (where m.message_role = 'CHARACTER'), 0) as completion_tokens,
                       coalesce(sum(m.cached_input_tokens) filter (where m.message_role = 'CHARACTER'), 0) as cached_input_tokens,
                       coalesce(sum(m.cache_write_tokens) filter (where m.message_role = 'CHARACTER'), 0) as cache_write_tokens
                from conversations c
                join messages m on m.conversation_id = c.id
                group by c.game_session_id
            ), attempt_usage as (
                select dt.game_session_id,
                       count(*) filter (where a.status = 'FAILED') as failed_attempts,
                       avg(extract(epoch from (coalesce(a.completed_at, a.failed_at) - a.processing_started_at)) * 1000)
                           filter (where a.status in ('COMPLETED', 'FAILED')) as average_attempt_ms,
                       avg(a.provider_ms) filter (where a.status = 'COMPLETED') as average_provider_ms
                from dialogue_turns dt
                join dialogue_turn_attempts a on a.dialogue_turn_id = dt.id
                group by dt.game_session_id
            )
            """;

    private final UserRepository users;
    private final JdbcTemplate jdbc;

    public BackstageService(UserRepository users, JdbcTemplate jdbc) {
        this.users = users;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<UserSummary> users(String query) {
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return users.searchForBackstage(normalized, PageRequest.of(0, 100)).stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional
    public UserSummary setCreatorAccess(UUID actorId, UUID userId, boolean activated) {
        UserAccount user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (user.isBackstageAdmin() && !activated) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Backstage administrators must retain creator access."
            );
        }
        if (user.isCreatorActivated() != activated) {
            user.setCreatorActivated(activated);
            jdbc.update("""
                    insert into creator_access_audit
                        (id, actor_user_id, target_user_id, creator_activated, created_at)
                    values (?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), actorId, userId, activated, Instant.now());
        }
        return toSummary(user);
    }

    @Transactional(readOnly = true)
    public MetricsResponse metrics() {
        MetricsSummary summary = jdbc.queryForObject("""
                select (select count(*) from game_sessions) as games,
                       (select count(*) from messages
                           where message_role = 'CHARACTER' and model is not null) as dialogue_calls,
                       (select count(*) from dialogue_turn_attempts where status = 'FAILED') as failed_attempts,
                       (select coalesce(sum(prompt_tokens), 0) from messages
                           where message_role = 'CHARACTER') as prompt_tokens,
                       (select coalesce(sum(completion_tokens), 0) from messages
                           where message_role = 'CHARACTER') as completion_tokens,
                       (select coalesce(sum(cached_input_tokens), 0) from messages
                           where message_role = 'CHARACTER') as cached_input_tokens,
                       (select coalesce(sum(cache_write_tokens), 0) from messages
                           where message_role = 'CHARACTER') as cache_write_tokens,
                       (select avg(extract(epoch from (
                           coalesce(completed_at, failed_at) - processing_started_at)) * 1000)
                           from dialogue_turn_attempts where status in ('COMPLETED', 'FAILED')) as average_attempt_ms,
                       (select avg(provider_ms) from dialogue_turn_attempts
                           where status = 'COMPLETED') as average_provider_ms
                """, (result, row) -> new MetricsSummary(
                result.getLong("games"), result.getLong("dialogue_calls"),
                result.getLong("failed_attempts"), result.getLong("prompt_tokens"),
                result.getLong("completion_tokens"), result.getLong("cached_input_tokens"),
                result.getLong("cache_write_tokens"), nullableDouble(result, "average_attempt_ms"),
                nullableDouble(result, "average_provider_ms")
        ));
        List<GameMetrics> games = jdbc.query(USAGE_CTES + """
                select gs.id as game_id, s.title as story_title, u.email as player_email,
                       gs.status, gs.started_at,
                       coalesce(mu.dialogue_calls, 0) as dialogue_calls,
                       coalesce(au.failed_attempts, 0) as failed_attempts,
                       coalesce(mu.prompt_tokens, 0) as prompt_tokens,
                       coalesce(mu.completion_tokens, 0) as completion_tokens,
                       coalesce(mu.cached_input_tokens, 0) as cached_input_tokens,
                       au.average_attempt_ms, au.average_provider_ms
                from game_sessions gs
                join story_versions sv on sv.id = gs.story_version_id
                join stories s on s.id = sv.story_id
                join users u on u.id = gs.player_user_id
                left join message_usage mu on mu.game_session_id = gs.id
                left join attempt_usage au on au.game_session_id = gs.id
                order by gs.started_at desc
                limit 100
                """, (result, row) -> new GameMetrics(
                result.getObject("game_id", UUID.class), result.getString("story_title"),
                result.getString("player_email"), result.getString("status"),
                result.getTimestamp("started_at").toInstant(), result.getLong("dialogue_calls"),
                result.getLong("failed_attempts"), result.getLong("prompt_tokens"),
                result.getLong("completion_tokens"), result.getLong("cached_input_tokens"),
                nullableDouble(result, "average_attempt_ms"), nullableDouble(result, "average_provider_ms")
        ));
        List<DialogueMetrics> dialogues = jdbc.query("""
                select dt.id as turn_id, gs.id as game_id, s.title as story_title,
                       u.email as player_email, ch.name as character_name, a.status,
                       m.model, a.processing_started_at,
                       coalesce(m.prompt_tokens, 0) as prompt_tokens,
                       coalesce(m.completion_tokens, 0) as completion_tokens,
                       coalesce(m.cached_input_tokens, 0) as cached_input_tokens,
                       extract(epoch from (coalesce(a.completed_at, a.failed_at) - a.processing_started_at)) * 1000
                           as attempt_ms,
                       a.provider_ms, a.retrieval_ms
                from dialogue_turn_attempts a
                join dialogue_turns dt on dt.id = a.dialogue_turn_id
                join game_sessions gs on gs.id = dt.game_session_id
                join story_versions sv on sv.id = gs.story_version_id
                join stories s on s.id = sv.story_id
                join users u on u.id = gs.player_user_id
                join characters ch on ch.id = dt.character_id
                left join messages m on m.id = dt.character_message_id
                    and a.status = 'COMPLETED'
                    and a.provider_response_id = dt.provider_response_id
                order by a.processing_started_at desc
                limit 200
                """, (result, row) -> new DialogueMetrics(
                result.getObject("turn_id", UUID.class), result.getObject("game_id", UUID.class),
                result.getString("story_title"), result.getString("player_email"),
                result.getString("character_name"), result.getString("status"), result.getString("model"),
                result.getTimestamp("processing_started_at").toInstant(), result.getLong("prompt_tokens"),
                result.getLong("completion_tokens"), result.getLong("cached_input_tokens"),
                nullableDouble(result, "attempt_ms"), nullableDouble(result, "provider_ms"),
                nullableDouble(result, "retrieval_ms")
        ));
        return new MetricsResponse(summary, games, dialogues);
    }

    private UserSummary toSummary(UserAccount user) {
        return new UserSummary(
                user.getId(), user.getEmail(), user.getDisplayName(), user.isCreatorActivated(),
                user.isBackstageAdmin(), user.isAccountEnabled(), user.getCreatedAt()
        );
    }

    private static Double nullableDouble(ResultSet result, String column) throws SQLException {
        Number value = (Number) result.getObject(column);
        return value == null ? null : value.doubleValue();
    }
}
