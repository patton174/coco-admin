package io.github.coco.admin.framework.acceptance.full;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.coco.feature.audit.core.CocoAuditEvent;
import io.github.coco.feature.audit.core.CocoAuditPublisher;
import io.github.coco.feature.audit.core.CocoAuditRecorder;
import io.github.coco.feature.datapermission.context.CocoDataPermissionContext;
import io.github.coco.feature.datapermission.context.CocoDataPermissionContextHolder;
import io.github.coco.feature.datapermission.context.CocoDataPermissionRule;
import io.github.coco.feature.datapermission.context.CocoDataScope;
import io.github.coco.feature.security.CocoSecurity;
import io.github.coco.feature.security.context.CocoSecurityContext;
import io.github.coco.feature.security.context.CocoSecurityContextHolder;
import io.github.coco.feature.security.context.CocoSecurityPrincipal;
import io.github.coco.feature.tenant.context.CocoTenantContext;
import io.github.coco.feature.tenant.context.CocoTenantContextHolder;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Framework data-feature acceptance fixture; it does not define an ERP module. */
@SpringBootTest(classes = FullFrameworkAcceptanceTest.Application.class,
        properties = "spring.config.name=acceptance-full")
class FullFrameworkAcceptanceTest {

    @org.springframework.beans.factory.annotation.Autowired
    private AcceptanceOrderQueryService queryService;

    @org.springframework.beans.factory.annotation.Autowired
    private InMemoryAuditRecorder auditRecorder;

    @BeforeEach
    void clearAuditEvents() {
        this.auditRecorder.clear();
    }

    @Test
    void appliesSecurityTenantDataPermissionAuditAndDatabaseQueryTogether() {
        CocoSecurityPrincipal principal = new CocoSecurityPrincipal(
                "user-a", "User A", Set.of("ORDER_READER"), Set.of(), Map.of());
        CocoDataPermissionContext permissions = CocoDataPermissionContext.of(Set.of(
                new CocoDataPermissionRule("framework-acceptance-order", CocoDataScope.SELF, Set.of("user-a"))));

        List<AcceptanceOrderEntity> orders = CocoSecurityContextHolder.callWithContext(
                CocoSecurityContext.authenticated(principal), () -> CocoTenantContextHolder.callWithContext(
                        CocoTenantContext.of("tenant-a", "Tenant A"), () -> CocoDataPermissionContextHolder.callWithContext(
                                permissions, this.queryService::listVisibleOrders)));

        assertThat(orders).singleElement().satisfies(order -> {
            assertThat(order.getOrderNo()).isEqualTo("A-100");
            assertThat(order.getTenantId()).isEqualTo("tenant-a");
            assertThat(order.getOwnerId()).isEqualTo("user-a");
        });
        assertThat(this.auditRecorder.events()).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo("framework.acceptance.order.query");
            assertThat(event.actor()).contains("user-a");
            assertThat(event.tenantId()).contains("tenant-a");
            assertThat(event.attributes()).containsEntry("resultCount", 1);
        });
        assertThat(CocoSecurityContextHolder.current()).isEmpty();
        assertThat(CocoTenantContextHolder.current()).isEmpty();
        assertThat(CocoDataPermissionContextHolder.current()).isEmpty();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @MapperScan(basePackageClasses = AcceptanceOrderMapper.class)
    @Import(AcceptanceConfiguration.class)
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
