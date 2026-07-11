package io.github.coco.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import io.github.coco.admin.interfaces.rest.SystemStatusController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CocoAdminApplicationTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Value("${local.server.port}")
    private int port;

    @Test
    void contextLoads() {
        assertThat(this.applicationContext.getBean(SystemStatusController.class)).isNotNull();
    }

    @Test
    void exposesFoundationStatusOverHttp() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + this.port + "/api/admin/system/status"))
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient().send(
                request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("\"product\":\"Coco Admin\"")
                .contains("\"status\":\"FOUNDATION\"")
                .contains("\"version\":\"0.1.0-SNAPSHOT\"");
    }
}
