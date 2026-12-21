package com.roots.web_client_bff.unit;

import com.roots.web_client_bff.client.SimpleResourceClient;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SimpleResourceClientTest {
    @ParameterizedTest
    @ValueSource(strings = {"web-client-registration", "another-registration"})
    void sendsRegistrationIdAndBearerTokenToGateway(String registrationId) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SimpleResourceClient client = new SimpleResourceClient(builder);
        ReflectionTestUtils.setField(client, "gatewayServerInternalLocation", "http://gateway");
        client.setup();

        server.expect(requestTo("http://gateway/roots-app/simple-resource-server/role/guest"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer access-token"))
                .andExpect(header("X-Client-Registration-Id", registrationId))
                .andRespond(withSuccess("I am a guest", MediaType.TEXT_PLAIN));

        assertThat(client.getRole("guest", "access-token", registrationId).getBody()).isEqualTo("I am a guest");
        server.verify();
    }
}
