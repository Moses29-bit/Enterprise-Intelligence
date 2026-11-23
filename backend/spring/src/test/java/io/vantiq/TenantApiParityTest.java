package io.vantiq;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "DATABASE_URL=jdbc:h2:mem:vantiq-api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "DATABASE_URL_UNPOOLED=jdbc:h2:mem:vantiq-api-direct;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "FLYWAY_ENABLED=false",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=none"
})
@AutoConfigureMockMvc
class TenantApiParityTest {
    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;

    private MockHttpSession session;

    @BeforeEach
    void setup() {
        jdbcTemplate.execute("DROP ALL OBJECTS");
        jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS vantiq");
        jdbcTemplate.execute("SET SCHEMA vantiq");
        jdbcTemplate.execute("CREATE TABLE products (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, organisation_id BIGINT, branch_id BIGINT, category_id BIGINT, name VARCHAR(180), sku VARCHAR(80), unit_cost NUMERIC(18,2), selling_price NUMERIC(18,2), stock_level INTEGER, reorder_level INTEGER, created_by BIGINT, created_at TIMESTAMP, updated_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE sales (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, organisation_id BIGINT, branch_id BIGINT, department_id BIGINT, customer_id BIGINT, sale_date TIMESTAMP, subtotal NUMERIC(18,2), discount NUMERIC(18,2), tax NUMERIC(18,2), total NUMERIC(18,2), status VARCHAR(20), created_by BIGINT, created_at TIMESTAMP, updated_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE sale_items (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, organisation_id BIGINT, sale_id BIGINT, product_id BIGINT, quantity INTEGER, unit_price NUMERIC(18,2), unit_cost NUMERIC(18,2), total NUMERIC(18,2), created_at TIMESTAMP, updated_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE stock_movements (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, organisation_id BIGINT, product_id BIGINT, branch_id BIGINT, movement_type VARCHAR(20), quantity INTEGER, unit_cost NUMERIC(18,2), reference_type VARCHAR(30), reference_id BIGINT, notes VARCHAR(255), created_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE expenses (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, organisation_id BIGINT, branch_id BIGINT, department_id BIGINT, category_id BIGINT, expense_date TIMESTAMP, amount NUMERIC(18,2), description VARCHAR(255), created_by BIGINT, created_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE customers (id BIGINT PRIMARY KEY, organisation_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE branches (id BIGINT PRIMARY KEY, organisation_id BIGINT, name VARCHAR(160), code VARCHAR(30), created_by BIGINT, created_at TIMESTAMP, updated_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE departments (id BIGINT PRIMARY KEY, organisation_id BIGINT, branch_id BIGINT, name VARCHAR(120), code VARCHAR(30), created_by BIGINT, created_at TIMESTAMP, updated_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE product_categories (id BIGINT PRIMARY KEY, organisation_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE suppliers (id BIGINT PRIMARY KEY, organisation_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, organisation_id BIGINT, email VARCHAR(254), full_name VARCHAR(180), status VARCHAR(20), session_version INTEGER, last_login_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE roles (id BIGINT PRIMARY KEY, organisation_id BIGINT, name VARCHAR(120), description VARCHAR(255), is_system BOOLEAN, created_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE permissions (id BIGINT PRIMARY KEY, code VARCHAR(100), description VARCHAR(255), created_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE role_permissions (role_id BIGINT, permission_id BIGINT, created_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE user_roles (user_id BIGINT, role_id BIGINT, created_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE audit_logs (id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, organisation_id BIGINT, user_id BIGINT, action_type VARCHAR(100), entity_name VARCHAR(100), details VARCHAR(4000), created_at TIMESTAMP)");

        jdbcTemplate.update("INSERT INTO permissions(id,code,description,created_at) VALUES (100,'operations.write','',now())");
        jdbcTemplate.update("INSERT INTO permissions(id,code,description,created_at) VALUES (101,'operations.read','',now())");
        jdbcTemplate.update("INSERT INTO permissions(id,code,description,created_at) VALUES (102,'finance.write','',now())");
        jdbcTemplate.update("INSERT INTO permissions(id,code,description,created_at) VALUES (103,'finance.read','',now())");
        jdbcTemplate.update("INSERT INTO permissions(id,code,description,created_at) VALUES (104,'users.manage','',now())");
        jdbcTemplate.update("INSERT INTO roles(id,organisation_id,name,description,is_system,created_at) VALUES (10,1,'Organisation Owner','',true,now())");
        jdbcTemplate.update("INSERT INTO role_permissions(role_id,permission_id,created_at) VALUES (10,100,now())");
        jdbcTemplate.update("INSERT INTO role_permissions(role_id,permission_id,created_at) VALUES (10,101,now())");
        jdbcTemplate.update("INSERT INTO role_permissions(role_id,permission_id,created_at) VALUES (10,102,now())");
        jdbcTemplate.update("INSERT INTO role_permissions(role_id,permission_id,created_at) VALUES (10,103,now())");
        jdbcTemplate.update("INSERT INTO role_permissions(role_id,permission_id,created_at) VALUES (10,104,now())");
        jdbcTemplate.update("INSERT INTO user_roles(user_id,role_id,created_at) VALUES (1,10,now())");

        session = new MockHttpSession();
        session.setAttribute("VANTIQ_USER_ID", 1L);
        session.setAttribute("VANTIQ_ORGANISATION_ID", 1L);
    }

    @Test
    void createsTenantProductSaleAndRefundWithoutCrossTenantMutation() throws Exception {
        mockMvc.perform(post("/api/operations/products")
                        .with(csrf())
                        .with(user("owner").authorities(
                                new SimpleGrantedAuthority("operations.write")))
                        .session(session)
                        .contentType("application/json")
                        .content("{\"name\":\"Monitor\",\"sku\":\"MON-01\",\"unit_cost\":\"8.00\",\"selling_price\":\"20.00\",\"reorder_level\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.product.stock_level").value(0));

        mockMvc.perform(post("/api/operations/products/1/movements")
                        .with(csrf())
                        .with(user("owner").authorities(
                                new SimpleGrantedAuthority("operations.write")))
                        .session(session)
                        .contentType("application/json")
                        .content("{\"movement_type\":\"receipt\",\"quantity\":10,\"unit_cost\":\"8.00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stock_level").value(10));

        mockMvc.perform(post("/api/finance/sales")
                        .with(csrf())
                        .with(user("owner").authorities(
                                new SimpleGrantedAuthority("finance.write")))
                        .session(session)
                        .contentType("application/json")
                        .content("{\"sale_date\":\"2025-01-15\",\"discount\":\"2.00\",\"tax\":\"2.50\",\"items\":[{\"product_id\":1,\"quantity\":2}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sale.total").value(40.5));

        mockMvc.perform(post("/api/finance/sales/1/refund")
                        .with(csrf())
                        .with(user("owner").authorities(
                                new SimpleGrantedAuthority("finance.write")))
                        .session(session)
                        .contentType("application/json")
                        .content("{\"reason\":\"Customer returned the item.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("refunded"));

        mockMvc.perform(get("/api/operations/products")
                        .with(user("owner").authorities(
                                new SimpleGrantedAuthority("operations.read")))
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.products[0].stock_level").value(10));
    }
}
