package com.example.detective.security;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class SessionCookieServiceTest {
    @Test
    void productionCookieUsesHostPrefixAndSecurityAttributes() {
        SessionCookieService cookies = new SessionCookieService(true);

        String header = cookies.header("secret", Duration.ofHours(1));

        assertThat(header).startsWith("__Host-detective_session=secret;");
        assertThat(header).contains("Path=/", "Secure", "HttpOnly", "SameSite=Lax");
        assertThat(header).doesNotContain("Domain=");
    }

    @Test
    void developmentCookieCanBeReadWithoutHttps() {
        SessionCookieService cookies = new SessionCookieService(false);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("detective_session", "visitor-token"));

        assertThat(cookies.read(request)).isEqualTo("visitor-token");
        assertThat(cookies.header("visitor-token", Duration.ofHours(1)))
                .startsWith("detective_session=visitor-token;")
                .doesNotContain("Secure");
    }
}
