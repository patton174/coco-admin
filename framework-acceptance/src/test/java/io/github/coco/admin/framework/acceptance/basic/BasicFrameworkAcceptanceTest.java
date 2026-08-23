package io.github.coco.admin.framework.acceptance.basic;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.coco.exception.CocoBusinessCode;
import io.github.coco.feature.web.encryption.CocoEncryptionAssociatedData;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Framework Web acceptance fixture; it is not ERP application code. */
@SpringBootTest(classes = BasicFrameworkAcceptanceTest.Application.class, webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "spring.config.name=acceptance-basic")
class BasicFrameworkAcceptanceTest {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final byte[] ENCRYPTION_KEY = randomBytes(16);
    private static final String SIGNING_KEY = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void securityMaterial(DynamicPropertyRegistry registry) {
        registry.add("COCO_ACCEPTANCE_SIGNING_KEY", () -> SIGNING_KEY);
        registry.add("COCO_ACCEPTANCE_ENCRYPTION_KEY", () -> Base64.getEncoder().encodeToString(ENCRYPTION_KEY));
    }

    @Test
    void wrapsNormalControllerResponseAndPreservesTrace() throws Exception {
        Response response = post("/framework-acceptance/basic/plain", "basic-trace", "zh-CN", json("plain"), Map.of());

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.traceId()).isEqualTo("basic-trace");
        assertThat(response.body().path("success").asBoolean()).isTrue();
        assertThat(response.body().path("code").asInt()).isEqualTo(200);
        assertThat(response.body().path("data").path("value").asText()).isEqualTo("plain");
    }

    @Test
    void returnsLocalizedBusinessExceptionAndTrace() throws Exception {
        Response zh = post("/framework-acceptance/basic/insufficient", "basic-zh", "zh-CN", json("COCO"), Map.of());
        Response en = post("/framework-acceptance/basic/insufficient", "basic-en", "en-US", json("COCO"), Map.of());

        assertThat(zh.status()).isEqualTo(409);
        assertThat(zh.traceId()).isEqualTo("basic-zh");
        assertThat(zh.body().path("code").asInt()).isEqualTo(1004);
        assertThat(zh.body().path("message").asText()).isEqualTo("验收夹具库存不足：COCO");
        assertThat(en.status()).isEqualTo(409);
        assertThat(en.body().path("message").asText()).isEqualTo("Acceptance fixture stock is insufficient: COCO");
    }

    @Test
    void acceptsHmacSignedRequestAndRejectsMissingOrTamperedSignature() throws Exception {
        String body = json("signed");
        String timestamp = Long.toString(Instant.now().toEpochMilli());
        String nonce = "basic-signature-nonce";
        Map<String, String> headers = Map.of(
                "X-Coco-App-Id", "acceptance",
                "X-Coco-Timestamp", timestamp,
                "X-Coco-Nonce", nonce,
                "X-Coco-Sign-Algorithm", "HMAC-SHA256",
                "X-Coco-Sign", signature("/framework-acceptance/basic/signature", body, timestamp, nonce));

        Response accepted = post("/framework-acceptance/basic/signature", "basic-signature", "en-US", body, headers);
        Response missing = post("/framework-acceptance/basic/signature", "basic-signature-missing", "en-US", body, Map.of());
        Response tampered = post("/framework-acceptance/basic/signature", "basic-signature-tampered", "en-US", body,
                Map.of("X-Coco-App-Id", "acceptance", "X-Coco-Timestamp", timestamp, "X-Coco-Nonce", nonce,
                        "X-Coco-Sign-Algorithm", "HMAC-SHA256", "X-Coco-Sign", "invalid-"
                                + signature("/framework-acceptance/basic/signature", body, timestamp, nonce)));

        assertThat(accepted.status()).isEqualTo(200);
        assertThat(accepted.body().path("data").path("value").asText()).isEqualTo("signed");
        assertThat(missing.status()).isEqualTo(401);
        assertThat(missing.body().path("message").asText()).isEqualTo("Request signature is missing.");
        assertThat(tampered.status()).isEqualTo(401);
        assertThat(tampered.body().path("message").asText()).isEqualTo("Request signature is invalid.");
    }

    @Test
    void detectsReplayAndDecryptsAesGcmPayload() throws Exception {
        String timestamp = Long.toString(Instant.now().toEpochMilli());
        Map<String, String> replayHeaders = Map.of(
                "X-Coco-App-Id", "acceptance", "X-Coco-Timestamp", timestamp, "X-Coco-Nonce", "basic-replay-nonce");
        Response first = post("/framework-acceptance/basic/replay", "basic-replay-first", "en-US", json("first"), replayHeaders);
        Response duplicate = post("/framework-acceptance/basic/replay", "basic-replay-second", "en-US", json("second"), replayHeaders);

        byte[] iv = randomBytes(12);
        String encodedIv = Base64.getEncoder().encodeToString(iv);
        String encryptionTimestamp = Long.toString(Instant.now().toEpochMilli());
        String encryptionNonce = "basic-encryption-nonce";
        String encryptedBody = encrypt(json("encrypted"), iv, encodedIv, encryptionTimestamp, encryptionNonce);
        Response decrypted = post("/framework-acceptance/basic/encryption", "basic-encryption", "en-US", encryptedBody, Map.of(
                "X-Coco-Encrypted", "true", "X-Coco-App-Id", "acceptance", "X-Coco-IV", encodedIv,
                "X-Coco-Algorithm", "AES-GCM", "X-Coco-Timestamp", encryptionTimestamp,
                "X-Coco-Nonce", encryptionNonce));

        assertThat(first.status()).isEqualTo(200);
        assertThat(duplicate.status()).isEqualTo(401);
        assertThat(duplicate.body().path("message").asText()).isEqualTo("Request replay has been detected.");
        assertThat(decrypted.status()).isEqualTo(200);
        assertThat(decrypted.body().path("data").path("value").asText()).isEqualTo("encrypted");
    }

    private Response post(String path, String traceId, String language, String body, Map<String, String> headers)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + this.port + path))
                .header("Accept", "application/json").header("Content-Type", "application/json")
                .header("X-Trace-Id", traceId).header("Accept-Language", language);
        headers.forEach(request::header);
        HttpResponse<String> response = HttpClient.newHttpClient().send(request.POST(HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new Response(response.statusCode(), response.headers().firstValue("X-Trace-Id").orElse(null),
                OBJECT_MAPPER.readTree(response.body()));
    }

    private static String signature(String path, String body, String timestamp, String nonce) throws Exception {
        String hash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(body.getBytes(StandardCharsets.UTF_8)));
        String canonical = "version=coco-v2\npurpose=SIGNATURE\nmethod=POST\npath=" + path + "\nquery=\nheaders\n"
                + "content-type#1\ncontent-type[0]=16:application/json\nx-coco-app-id#1\nx-coco-app-id[0]=10:acceptance\n"
                + "x-coco-nonce#1\nx-coco-nonce[0]=" + nonce.length() + ":" + nonce + "\n"
                + "x-coco-sign-algorithm#1\nx-coco-sign-algorithm[0]=11:HMAC-SHA256\n"
                + "x-coco-timestamp#1\nx-coco-timestamp[0]=" + timestamp.length() + ":" + timestamp + "\n"
                + "queryParameters\npayloadParameters\nvalue#1\nvalue[0]=6:signed\nbodySha256=" + hash
                + "\nbodyLength=" + body.getBytes(StandardCharsets.UTF_8).length + "\n";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SIGNING_KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
    }

    private static String encrypt(String plainBody, byte[] iv, String encodedIv, String timestamp, String nonce)
            throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(ENCRYPTION_KEY, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(CocoEncryptionAssociatedData.from("acceptance", null, encodedIv, "AES-GCM", true,
                "POST", "/framework-acceptance/basic/encryption", null, timestamp, nonce));
        return Base64.getEncoder().encodeToString(cipher.doFinal(plainBody.getBytes(StandardCharsets.UTF_8)));
    }

    private static String json(String value) throws Exception {
        return OBJECT_MAPPER.writeValueAsString(Map.of("value", value));
    }

    private static byte[] randomBytes(int length) {
        byte[] value = new byte[length];
        RANDOM.nextBytes(value);
        return value;
    }

    private record Response(int status, String traceId, JsonNode body) {
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(BasicController.class)
    static class Application {
    }

    @RestController
    @RequestMapping("/framework-acceptance/basic")
    static class BasicController {

        @PostMapping({"/plain", "/signature", "/replay", "/encryption"})
        Map<String, Object> echo(@RequestBody Map<String, Object> request) {
            return Map.of("value", request.get("value"));
        }

        @PostMapping("/insufficient")
        Map<String, Object> insufficient(@RequestBody Map<String, Object> request) {
            throw BasicError.INSUFFICIENT.conflict(request.get("value"));
        }
    }

    enum BasicError implements CocoBusinessCode {
        INSUFFICIENT(1004, "acceptance.basic.insufficient");

        private final int code;
        private final String messageCode;

        BasicError(int code, String messageCode) {
            this.code = code;
            this.messageCode = messageCode;
        }

        @Override
        public int code() {
            return this.code;
        }

        @Override
        public String messageCode() {
            return this.messageCode;
        }
    }
}
