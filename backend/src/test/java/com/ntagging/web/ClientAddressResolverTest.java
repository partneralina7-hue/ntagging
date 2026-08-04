package com.ntagging.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** 验证只有明确可信的直连代理才能提供客户端地址，避免伪造转发头绕过安全策略。 */
class ClientAddressResolverTest {

    @Test
    void ignoresForwardedHeaderWhenDirectPeerIsNotTrusted() {
        ClientAddressResolver resolver = new ClientAddressResolver("");
        MockHttpServletRequest request = request("203.0.113.10", "198.51.100.20");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.10");
    }

    @Test
    void resolvesSingleAndMultipleTrustedProxyHopsFromRightToLeft() {
        ClientAddressResolver resolver = new ClientAddressResolver("10.0.0.0/8, 2001:db8:10::/48");

        assertThat(resolver.resolve(request("10.0.0.2", "198.51.100.20")))
                .isEqualTo("198.51.100.20");
        assertThat(resolver.resolve(request(
                "10.0.0.3", "198.51.100.21, 10.4.0.7, 2001:db8:10::8")))
                .isEqualTo("198.51.100.21");
    }

    @Test
    void invalidOrMissingForwardedChainFallsBackToDirectPeer() {
        ClientAddressResolver resolver = new ClientAddressResolver("10.0.0.0/8");

        assertThat(resolver.resolve(request("10.0.0.4", "198.51.100.22, attacker.example")))
                .isEqualTo("10.0.0.4");
        assertThat(resolver.resolve(request("10.0.0.5", null))).isEqualTo("10.0.0.5");
    }

    private MockHttpServletRequest request(String remoteAddress, String forwardedFor) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddress);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return request;
    }
}
