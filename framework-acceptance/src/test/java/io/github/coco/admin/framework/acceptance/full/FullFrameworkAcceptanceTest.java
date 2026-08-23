package io.github.coco.admin.framework.acceptance.full;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.coco.exception.CocoCommonErrorCode;
import io.github.coco.feature.audit.core.CocoAuditEvent;
import io.github.coco.feature.audit.core.CocoAuditPublisher;
import io.github.coco.feature.audit.core.CocoAuditRecorder;
import io.github.coco.feature.datapermission.context.CocoDataPermissionContext;
import io.github.coco.feature.datapermission.context.CocoDataPermissionContextHolder;
import io.github.coco.feature.datapermission.context.CocoDataPermissionRule;
import io.github.coco.feature.datapermission.context.CocoDataScope;
import io.github.coco.feature.security.CocoSecurity;
import io.github.coco.feature.security.context.CocoSecurityPrincipal;
import io.github.coco.feature.tenant.context.CocoTenantContext;
import io.github.coco.feature.tenant.context.CocoTenantContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;

/** Framework data-feature acceptance fixture; it is not ERP application code. */
@SpringBootTest(classes = FullFrameworkAcceptanceTest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.config.name=acceptance-full")
class FullFrameworkAcceptanceTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private InMemoryAuditRecorder auditRecorder;

    @BeforeEach
    void clearAuditEvents() {
        this.auditRecorder.clear();
    }

    @Test
    void appliesSecurityTenantDataPermissionAuditAndDatabaseQueryThroughHttp() throws Exception {
        Response userATenantA = getOrders("user-a", "ORDER_READER", "tenant-a");
        Response userBTenantA = getOrders("user-b", "ORDER_READER", "tenant-a");
        Response userATenantB = getOrders("user-a", "ORDER_READER", "tenant-b");

        assertOrders(userATenantA, "A-100");
        assertOrders(userBTenantA, "A-200");
        assertOrders(userATenantB, "B-100");
        assertThat(this.auditRecorder.events()).hasSize(3).allSatisfy(event ->
                assertThat(event.type()).isEqualTo("framework.acceptance.order.query"));
        assertThat(this.auditRecorder.events()).extracting(CocoAuditEvent::tenantId)
                .contains(Optional.of("tenant-a"), Optional.of("tenant-b"));
    }

    @Test
    void rejectsAuthenticatedPrincipalWithoutRequiredRole() throws Exception {
        Response response = getOrders("user-a", "AUDIT_READER", "tenant-a");

        assertThat(response.status()).isEqualTo(403);
        assertThat(response.body().path("success").asBoolean()).isFalse();
    }

    @Test
    void rejectsRequestWithoutTenantHeader() throws Exception {
        Response response = get("/framework-acceptance/full/orders", Map.of(
                "X-Coco-Principal-Id", "user-a", "X-Coco-Roles", "ORDER_READER"));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().path("success").asBoolean()).isFalse();
    }

    private Response getOrders(String principalId, String roles, String tenantId) throws Exception {
        return get("/framework-acceptance/full/orders", Map.of(
                "X-Coco-Principal-Id", principalId, "X-Coco-Roles", roles, "X-Coco-Tenant-Id", tenantId));
    }

    private Response get(String path, Map<String, String> headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + this.port + path))
                .header("Accept", "application/json").GET();
        headers.forEach(request::header);
        HttpResponse<String> response = HttpClient.newHttpClient().send(request.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new Response(response.statusCode(), OBJECT_MAPPER.readTree(response.body()));
    }

    private static void assertOrders(Response response, String orderNo) {
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body().path("success").asBoolean()).isTrue();
        assertThat(response.body().path("data")).hasSize(1);
        assertThat(response.body().path("data").get(0).path("orderNo").asText()).isEqualTo(orderNo);
    }

    private record Response(int status, JsonNode body) {
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @MapperScan(basePackageClasses = AcceptanceOrderMapper.class)
    @Import({AcceptanceConfiguration.class, FullController.class})
    static class Application {
    }

    static class AcceptanceConfiguration {

        @Bean
        InMemoryAuditRecorder acceptanceAuditRecorder() {
            return new InMemoryAuditRecorder();
        }

        @Bean
        AcceptanceOrderQueryService acceptanceOrderQueryService(AcceptanceOrderMapper mapper,
                CocoAuditPublisher publisher) {
            return new AcceptanceOrderQueryService(mapper, publisher);
        }

        @Bean
        FilterRegistrationBean<AcceptanceRequestContextFilter> acceptanceRequestContextFilter() {
            FilterRegistrationBean<AcceptanceRequestContextFilter> registration = new FilterRegistrationBean<>(
                    new AcceptanceRequestContextFilter());
            registration.setUrlPatterns(List.of("/framework-acceptance/full/*"));
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
            return registration;
        }
    }

    @RestController
    @RequestMapping("/framework-acceptance/full")
    static class FullController {

        private final AcceptanceOrderQueryService queryService;

        FullController(AcceptanceOrderQueryService queryService) {
            this.queryService = queryService;
        }

        @GetMapping("/orders")
        List<AcceptanceOrderEntity> orders() {
            return this.queryService.listVisibleOrders();
        }
    }

    static final class AcceptanceRequestContextFilter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String tenantId = normalize(request.getHeader("X-Coco-Tenant-Id"));
            if (tenantId == null) {
                chain.doFilter(request, response);
                return;
            }
            Optional<CocoTenantContext> previousTenant = CocoTenantContextHolder.current();
            Optional<CocoDataPermissionContext> previousPermission = CocoDataPermissionContextHolder.current();
            try {
                CocoTenantContextHolder.set(CocoTenantContext.of(tenantId, tenantId));
                CocoSecurity.current().filter(context -> context.authenticated()).map(context -> context.principal())
                        .ifPresent(principal -> CocoDataPermissionContextHolder.set(CocoDataPermissionContext.of(Set.of(
                                new CocoDataPermissionRule("framework-acceptance-order", CocoDataScope.SELF,
                                        Set.of(principal.principalId()))))));
                chain.doFilter(request, response);
            }
            finally {
                previousPermission.ifPresentOrElse(CocoDataPermissionContextHolder::set,
                        CocoDataPermissionContextHolder::clear);
                previousTenant.ifPresentOrElse(CocoTenantContextHolder::set, CocoTenantContextHolder::clear);
            }
        }

        private static String normalize(String value) {
            return value == null || value.isBlank() ? null : value.trim();
        }
    }

    static final class InMemoryAuditRecorder implements CocoAuditRecorder {

        private final CopyOnWriteArrayList<CocoAuditEvent> events = new CopyOnWriteArrayList<>();

        @Override
        public void record(CocoAuditEvent event) {
            this.events.add(event);
        }

        List<CocoAuditEvent> events() {
            return List.copyOf(this.events);
        }

        void clear() {
            this.events.clear();
        }
    }

    static class AcceptanceOrderQueryService {

        private final AcceptanceOrderMapper mapper;
        private final CocoAuditPublisher auditPublisher;

        AcceptanceOrderQueryService(AcceptanceOrderMapper mapper, CocoAuditPublisher auditPublisher) {
            this.mapper = mapper;
            this.auditPublisher = auditPublisher;
        }

        @Transactional(readOnly = true)
        List<AcceptanceOrderEntity> listVisibleOrders() {
            CocoSecurityPrincipal principal = CocoSecurity.requireRole("ORDER_READER");
            CocoTenantContext tenant = CocoTenantContextHolder.requireCurrent();
            CocoDataPermissionContextHolder.requireCurrent();
            List<AcceptanceOrderEntity> orders = this.mapper.selectList(
                    Wrappers.<AcceptanceOrderEntity>lambdaQuery().orderByAsc(AcceptanceOrderEntity::getId));
            this.auditPublisher.publish(CocoAuditEvent.builder("framework.acceptance.order.query")
                    .action("LIST").resourceType("framework-acceptance-order").resourceId("visible")
                    .actor(principal.principalId()).tenantId(tenant.tenantId())
                    .attribute("resultCount", orders.size()).build());
            return orders;
        }
    }

    @Mapper
    interface AcceptanceOrderMapper extends BaseMapper<AcceptanceOrderEntity> {
    }

    @TableName("framework_acceptance_orders")
    static class AcceptanceOrderEntity {

        @TableId
        private Long id;
        private String tenantId;
        private String ownerId;
        private String orderNo;
        private Long amount;

        public Long getId() {
            return this.id;
        }

        public String getTenantId() {
            return this.tenantId;
        }

        public String getOwnerId() {
            return this.ownerId;
        }

        public String getOrderNo() {
            return this.orderNo;
        }

        public Long getAmount() {
            return this.amount;
        }
    }
}
