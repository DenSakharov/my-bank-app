package ru.yandex.practicum.accountsservice.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationConverterTest {

    private final JwtAuthenticationConverter converter =
            new SecurityConfiguration()
                    .jwtAuthenticationConverter();

    private Jwt.Builder tokenBuilder() {
        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject("user-uuid")
                .claim("preferred_username", "alice");
    }

    @Test
    void shouldUsePreferredUsernameAsPrincipal() {
        Jwt jwt = tokenBuilder().build();

        var authentication = converter.convert(jwt);

        assertThat(authentication.getName())
                .isEqualTo("alice");
    }

    @Test
    void shouldConvertUserRoles() {
        Jwt jwt = tokenBuilder()
                .claim("realm_access", Map.of(
                        "roles", List.of(
                                "ACCOUNTS",
                                "CASH",
                                "TRANSFER"
                        )
                ))
                .build();

        var authentication = converter.convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_ACCOUNTS",
                        "ROLE_CASH",
                        "ROLE_TRANSFER"
                );
    }

    @Test
    void shouldConvertServiceRoles() {
        Jwt jwt = tokenBuilder()
                .claim(
                        "preferred_username",
                        "service-account-cash-service"
                )
                .claim("realm_access", Map.of(
                        "roles", List.of(
                                "INTERNAL_CASH",
                                "INTERNAL_NOTIFY"
                        )
                ))
                .build();

        var authentication = converter.convert(jwt);

        assertThat(authentication.getName())
                .isEqualTo("service-account-cash-service");

        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_INTERNAL_CASH",
                        "ROLE_INTERNAL_NOTIFY"
                );
    }

    @Test
    void shouldReturnNoAuthoritiesWithoutRealmAccess() {
        Jwt jwt = tokenBuilder().build();

        assertThat(converter.convert(jwt).getAuthorities())
                .isEmpty();
    }

    @Test
    void shouldReturnNoAuthoritiesWithoutRoles() {
        Jwt jwt = tokenBuilder()
                .claim("realm_access", Map.of())
                .build();

        assertThat(converter.convert(jwt).getAuthorities())
                .isEmpty();
    }

    @Test
    void shouldReturnNoAuthoritiesForEmptyRoles() {
        Jwt jwt = tokenBuilder()
                .claim("realm_access", Map.of(
                        "roles", List.of()
                ))
                .build();

        assertThat(converter.convert(jwt).getAuthorities())
                .isEmpty();
    }

    @Test
    void shouldIgnoreMalformedRolesCollection() {
        Jwt jwt = tokenBuilder()
                .claim("realm_access", Map.of(
                        "roles", "ACCOUNTS"
                ))
                .build();

        assertThat(converter.convert(jwt).getAuthorities())
                .isEmpty();
    }

    @Test
    void shouldIgnoreNonStringRoles() {
        Jwt jwt = tokenBuilder()
                .claim("realm_access", Map.of(
                        "roles", List.of(
                                "ACCOUNTS",
                                123,
                                true
                        )
                ))
                .build();

        assertThat(converter.convert(jwt).getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ACCOUNTS");
    }
}