package com.example.detective.controller;

import static com.example.detective.dto.CreatorDtos.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.detective.config.SystemTestingUserInitializer;
import com.example.detective.model.EvidenceCategory;
import com.example.detective.model.EvidenceDiscoveryConfiguration.RecordSearch;
import com.example.detective.repository.UserRepository;
import com.example.detective.service.CreatorService;
import com.example.detective.support.PostgresIntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@AutoConfigureMockMvc
class PlayableCatalogueIntegrationTest extends PostgresIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private CreatorService creator;
    @Autowired private UserRepository users;
    @Autowired private JdbcTemplate jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void visitorCanPlayRegisterAndRecoverTheSameGameThroughCookieLogin() throws Exception {
        Browser visitor = visitor();
        mvc.perform(post("/api/games").cookie(visitor.session()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/creator/stories").cookie(visitor.session())).andExpect(status().isForbidden());

        JsonNode game = body(send(visitor, "/api/games", Map.of(
                "storyId", "the-silent-return", "clientRequestId", UUID.randomUUID())));
        String gameId = game.get("id").asText();
        String owner = jdbc.queryForObject("SELECT player_user_id::text FROM game_sessions WHERE id = ?",
                String.class, UUID.fromString(gameId));
        mvc.perform(get("/api/games/" + gameId + "/evidence").cookie(visitor.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].contentMarkdown").isNotEmpty());
        String before = mvc.perform(get("/api/games/" + gameId + "/evidence").cookie(visitor.session()))
                .andReturn().getResponse().getContentAsString();
        send(visitor, "/api/games/" + gameId + "/characters/tessa-ward/messages", Map.of(
                "message", "Tell me about Amelia.", "clientTurnId", UUID.randomUUID()));

        String email = UUID.randomUUID() + "@example.com";
        MvcResult registered = send(visitor, "/api/auth/register", Map.of(
                "email", email, "displayName", "Detective", "password", "a-long-unique-test-password"));
        assertThat(body(registered).get("userId").asText()).isEqualTo(owner);
        assertThat(body(registered).get("guest").asBoolean()).isFalse();
        assertThat(registered.getResponse().getHeader("Set-Cookie")).contains("HttpOnly");
        assertThat(body(registered).has("token")).isFalse();

        Browser login = csrf();
        MvcResult loggedIn = send(login, "/api/auth/login", Map.of(
                "email", email, "password", "a-long-unique-test-password", "portal", "PLAYER"));
        login = new Browser(session(loggedIn), login.csrfCookie(), login.token());
        mvc.perform(get("/api/games").cookie(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(gameId));
        assertThat(mvc.perform(get("/api/games/" + gameId + "/evidence").cookie(login.session()))
                .andReturn().getResponse().getContentAsString()).isEqualTo(before);
        mvc.perform(get("/api/games/" + gameId + "/conversations").cookie(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].messages.length()").value(3));

        Browser stranger = visitor();
        mvc.perform(get("/api/games/" + gameId + "/story").cookie(stranger.session()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/games").cookie(stranger.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void thirdCaseAppearsOnlyAfterPublicationAndResumesItsOriginalVersionWithoutSecrets() throws Exception {
        UUID owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow().getId();
        var draft = creator.createStory(owner, new CreateStoryRequest("Third investigation"));
        String slug = jdbc.queryForObject("SELECT slug FROM stories WHERE id = ?", String.class, draft.id());
        creator.saveStory(owner, draft.id(), content("Third investigation", "First introduction", "first-witness"));
        Browser visitor = visitor();
        String unpublished = mvc.perform(get("/api/stories").cookie(visitor.session()))
                .andReturn().getResponse().getContentAsString();
        assertThat(unpublished).doesNotContain(slug);
        mvc.perform(get("/api/stories/" + slug).cookie(visitor.session())).andExpect(status().isNotFound());

        var first = creator.publish(owner, draft.id());
        String library = mvc.perform(get("/api/stories").cookie(visitor.session()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(library).contains(slug, "Third investigation", "Public case description")
                .doesNotContain("sealed-record", "SECRET", "searchSynopsis");
        JsonNode game = body(send(visitor, "/api/games", Map.of("storyId", slug, "clientRequestId", UUID.randomUUID())));
        String gameId = game.get("id").asText();
        String snapshot = mvc.perform(get("/api/games/" + gameId + "/story").cookie(visitor.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.versionId").value(first.version().id().toString()))
                .andExpect(jsonPath("$.introMarkdown").value("First introduction"))
                .andExpect(jsonPath("$.characters[0].key").value("first-witness"))
                .andExpect(jsonPath("$.evidence").doesNotExist())
                .andExpect(jsonPath("$.totalEvidence").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(snapshot).doesNotContain("sealed-record", "SECRET", "recordSearch",
                "disclosureCondition", "solution", "promptMarkdown", "timelineMarkdown");
        mvc.perform(get("/api/games/" + gameId + "/evidence").cookie(visitor.session()))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].evidenceId").value("initial"));

        creator.createDraft(owner, draft.id());
        creator.saveStory(owner, draft.id(), content("Unpublished new title", "Second introduction", "second-witness"));
        assertThat(mvc.perform(get("/api/stories/" + slug).cookie(visitor.session()))
                .andReturn().getResponse().getContentAsString()).isEqualTo(snapshot);
        creator.publish(owner, draft.id());
        mvc.perform(get("/api/stories/" + slug).cookie(visitor.session()))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.title").value("Unpublished new title"))
                .andExpect(jsonPath("$.characters[0].key").value("second-witness"));
        assertThat(mvc.perform(get("/api/games/" + gameId + "/story").cookie(visitor.session()))
                .andReturn().getResponse().getContentAsString()).isEqualTo(snapshot);
    }

    private SaveStoryDocument content(String title, String intro, String characterKey) {
        var version = new VersionInput(intro, null, null, null, null, "SECRET research",
                "Case date", "Test city", "Victim", "Mall", "21:00", null);
        var character = new CharacterInput(characterKey, "Witness", "WI", "WITNESS", null, true,
                "Public witness description", "SECRET personality", "SECRET background", "Hello.",
                "SECRET prompt", "SECRET timeline", "I knew the victim.", 0, List.of(), List.of(), Map.of(), null);
        var initial = new EvidenceInput("initial", "Initial report", "", "DOCUMENT", "Public report", "",
                true, 0, List.of(), List.of(), EvidenceCategory.RECORD, null, null);
        var locked = new EvidenceInput("sealed-record", "SECRET locked title", "", "DOCUMENT", "SECRET content", "",
                false, 1, List.of(), List.of(), EvidenceCategory.RECORD, null,
                new RecordSearch("CCTV", List.of("SECRET subject"), List.of(), List.of(),
                        List.of("SECRET alias"), "SECRET synopsis"));
        return new SaveStoryDocument(title, "Public case description", version, List.of(character), List.of(),
                List.of(initial, locked), List.of(), List.of(), List.of(), List.of());
    }

    private Browser csrf() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        return new Browser(null, result.getResponse().getCookie("XSRF-TOKEN"), body(result).get("token").asText());
    }

    private Browser visitor() throws Exception {
        Browser browser = csrf();
        var result = send(browser, "/api/auth/visitor", Map.of());
        return new Browser(session(result), browser.csrfCookie(), browser.token());
    }

    private Cookie session(MvcResult result) {
        String header = result.getResponse().getHeader("Set-Cookie");
        assertThat(header).startsWith("detective_session=");
        return new Cookie("detective_session", header.split(";", 2)[0].substring("detective_session=".length()));
    }

    private MvcResult send(Browser browser, String path, Object content) throws Exception {
        var request = post(path).cookie(browser.csrfCookie()).header("X-XSRF-TOKEN", browser.token())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(content));
        if (browser.session() != null) request.cookie(browser.session());
        return mvc.perform(request).andExpect(status().is2xxSuccessful()).andReturn();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private record Browser(Cookie session, Cookie csrfCookie, String token) { }
}
