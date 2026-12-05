package io.vantiq.api;

import io.vantiq.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class TenantScopedApiController {
    private final JdbcTemplate jdbcTemplate;

    public TenantScopedApiController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/finance/summary")
    public ApiResponse<Map<String, Object>> financeSummary(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "finance.read");
        BigDecimal revenue = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(total),0) FROM sales WHERE organisation_id=? AND status='posted'",
                BigDecimal.class, organisationId);
        BigDecimal expenses = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount),0) FROM expenses WHERE organisation_id=?",
                BigDecimal.class, organisationId);
        Integer salesCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sales WHERE organisation_id=? AND status='posted'",
                Integer.class, organisationId);
        Integer customerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customers WHERE organisation_id=?",
                Integer.class, organisationId);
        return ApiResponse.ok(Map.of(
                "revenue", revenue,
                "expenses", expenses,
                "profit", revenue.subtract(expenses),
                "sales_count", salesCount,
                "customer_count", customerCount));
    }

    @GetMapping("/operations/summary")
    public ApiResponse<Map<String, Object>> operationsSummary(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "operations.read");
        Integer productCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE organisation_id=?", Integer.class, organisationId);
        Integer lowStockCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE organisation_id=? AND stock_level<=reorder_level",
                Integer.class, organisationId);
        Integer supplierCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM suppliers WHERE organisation_id=?", Integer.class, organisationId);
        return ApiResponse.ok(Map.of(
                "product_count", productCount,
                "low_stock_count", lowStockCount,
                "supplier_count", supplierCount));
    }

    @GetMapping("/operations/products")
    public ApiResponse<Map<String, Object>> products(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "operations.read");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT p.id,p.name,p.sku,p.unit_cost,p.selling_price,p.stock_level,p.reorder_level,"
                        + "p.branch_id,p.category_id,p.description,p.unit_of_measure,p.tax_rate,p.status,"
                        + "b.name AS branch_name,pc.name AS category_name "
                        + "FROM products p "
                        + "LEFT JOIN branches b ON b.id=p.branch_id AND b.organisation_id=p.organisation_id "
                        + "LEFT JOIN product_categories pc ON pc.id=p.category_id "
                        + "AND pc.organisation_id=p.organisation_id "
                        + "WHERE p.organisation_id=? ORDER BY p.name",
                organisationId);
        return ApiResponse.ok(Map.of("products", rows.stream()
                .map(TenantScopedApiController::lowerCaseKeys)
                .toList()));
    }

    @PostMapping("/operations/products")
    @Transactional
    public ApiResponse<Map<String, Object>> createProduct(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.write");
        Long userId = sessionUserId(request);
        String name = requiredText(input, "name", 180);
        String sku = requiredText(input, "sku", 80);
        BigDecimal unitCost = requiredMoney(input, "unit_cost", false);
        BigDecimal sellingPrice = requiredMoney(input, "selling_price", false);
        int reorderLevel = optionalInt(input, "reorder_level", 0);
        Long branchId = optionalPositiveId(input, "branch_id");
        Long categoryId = optionalPositiveId(input, "category_id");
        validateOptionalTenantReference("branches", organisationId, branchId);
        validateOptionalTenantReference("product_categories", organisationId, categoryId);
        Integer skuCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE organisation_id=? AND LOWER(sku)=LOWER(?)",
                Integer.class, organisationId, sku);
        if (skuCount != null && skuCount > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_sku");
        }
        if (reorderLevel < 0 || reorderLevel > 100000000) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "reorder_level");
        }
        String status = input.containsKey("status") ? requiredText(input, "status", 20) : "active";
        if (!List.of("active", "inactive").contains(status)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "invalid_status");
        }
        String description = input.containsKey("description")
                ? optionalText(input, "description", 4000) : null;
        String unitOfMeasure = input.containsKey("unit_of_measure")
                ? optionalText(input, "unit_of_measure", 40) : null;
        BigDecimal taxRate = input.containsKey("tax_rate")
                ? requiredTaxRate(input) : BigDecimal.ZERO;

        Long id = insertAndGetId(
                "INSERT INTO products(organisation_id,branch_id,category_id,name,sku,unit_cost,"
                        + "selling_price,stock_level,reorder_level,description,unit_of_measure,tax_rate,status,"
                        + "created_by)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                organisationId, branchId, categoryId, name, sku, unitCost,
                sellingPrice, 0, reorderLevel, description, unitOfMeasure, taxRate, status, userId);
        return ApiResponse.ok(Map.of("product",
                Map.of("id", id, "name", name, "sku", sku, "unit_cost", unitCost,
                        "selling_price", sellingPrice, "stock_level", 0)));
    }

    @PostMapping("/operations/products/{id}/movements")
    @Transactional
    public ApiResponse<Map<String, Object>> moveStock(
            @PathVariable("id") Long productId,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.write");
        Long userId = sessionUserId(request);
        String movementType = requiredText(input, "movement_type", 20);
        if (!List.of("receipt", "adjustment", "return").contains(movementType)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "movement_type");
        }
        int quantity = requiredInt(input, "quantity");
        if ("adjustment".equals(movementType) && quantity == 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "quantity");
        }
        if (!"adjustment".equals(movementType) && quantity < 1) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "quantity");
        }
        Map<String, Object> product;
        try {
            product = jdbcTemplate.queryForMap(
                    "SELECT id,stock_level,unit_cost,branch_id,reorder_level "
                            + "FROM products WHERE id=? AND organisation_id=? FOR UPDATE",
                    productId, organisationId);
        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "product_not_found");
        }
        int stock = ((Number) product.get("stock_level")).intValue();
        int delta = "adjustment".equals(movementType) ? quantity : quantity;
        int nextStock = stock + delta;
        if (nextStock < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient_stock");
        }
        BigDecimal existingUnitCost = product.get("unit_cost") instanceof BigDecimal unitCost
                ? unitCost : new BigDecimal(product.get("unit_cost").toString());
        BigDecimal movementCost = input.get("unit_cost") == null
                ? existingUnitCost : requiredMoney(input, "unit_cost", false);
        BigDecimal nextUnitCost = existingUnitCost;
        if ("receipt".equals(movementType) && nextStock > 0) {
            nextUnitCost = existingUnitCost.multiply(BigDecimal.valueOf(stock))
                    .add(movementCost.multiply(BigDecimal.valueOf(quantity)))
                    .divide(BigDecimal.valueOf(nextStock), 2, java.math.RoundingMode.HALF_UP);
        }
        int updated = jdbcTemplate.update(
                "UPDATE products SET stock_level=stock_level+?,unit_cost=?,updated_at=now() "
                        + "WHERE id=? AND organisation_id=? AND stock_level+?>=0",
                delta, nextUnitCost, productId, organisationId, delta);
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "stock_update_conflict");
        }
        Long branchId = optionalPositiveId(input, "branch_id");
        if (branchId == null && product.get("branch_id") != null) {
            branchId = ((Number) product.get("branch_id")).longValue();
        }
        if (branchId != null) {
            validateOptionalTenantReference("branches", organisationId, branchId);
            Integer balanceCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM inventory_balances "
                            + "WHERE organisation_id=? AND product_id=? AND branch_id=?",
                    Integer.class, organisationId, productId, branchId);
            if (balanceCount != null && balanceCount > 0) {
                int balanceUpdated = jdbcTemplate.update(
                        "UPDATE inventory_balances SET stock_level=stock_level+?,"
                                + "reorder_level=(SELECT reorder_level FROM products WHERE id=?),"
                                + "updated_by=?,updated_at=now() "
                                + "WHERE organisation_id=? AND product_id=? AND branch_id=? "
                                + "AND stock_level+?>=0",
                        delta, productId, userId, organisationId, productId, branchId, delta);
                if (balanceUpdated != 1) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient_stock");
                }
            } else {
                if (stock + delta < 0) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient_stock");
                }
                jdbcTemplate.update(
                        "INSERT INTO inventory_balances(organisation_id,product_id,branch_id,"
                                + "stock_level,opening_stock,reorder_level,updated_by,created_at,updated_at)"
                                + " VALUES (?,?,?,?,?,?,?,now(),now())",
                        organisationId, productId, branchId, nextStock,
                        "adjustment".equals(movementType) ? 0 : delta,
                        ((Number) product.get("reorder_level")).intValue(),
                        userId);
            }
        }
        jdbcTemplate.update(
                "INSERT INTO stock_movements(organisation_id,product_id,branch_id,movement_type,"
                        + "quantity,unit_cost,reference_type,notes,created_by,created_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, 'manual', ?, ?, now())",
                organisationId, productId,
                branchId,
                movementType,
                delta,
                movementCost,
                input.get("notes"),
                userId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs(organisation_id,user_id,action_type,entity_name,created_at)"
                        + " VALUES (?,?,'stock.movement','product',now())",
                organisationId, userId);
        return ApiResponse.ok(Map.of("stock_level", nextStock));
    }

    @GetMapping("/finance/sales")
    public ApiResponse<Map<String, Object>> sales(
            @RequestParam(name = "limit", defaultValue = "50") int limit,
            @RequestParam(name = "offset", defaultValue = "0") int offset,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.read");
        if (limit < 1 || limit > 100 || offset < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "pagination");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id,sale_date,subtotal,discount,tax,total,status,created_at "
                        + "FROM sales WHERE organisation_id=? ORDER BY id DESC LIMIT ? OFFSET ?",
                organisationId, limit, offset);
        return ApiResponse.ok(Map.of("sales", rows));
    }

    @PostMapping("/finance/sales")
    @Transactional
    public ApiResponse<Map<String, Object>> createSale(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.write");
        Long userId = sessionUserId(request);
        Object itemsObject = input.get("items");
        if (!(itemsObject instanceof List<?> items) || items.isEmpty() || items.size() > 100) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "items");
        }

        BigDecimal discount = input.get("discount") == null
                ? BigDecimal.ZERO : requiredMoney(input, "discount", false);
        BigDecimal tax = input.get("tax") == null
                ? BigDecimal.ZERO : requiredMoney(input, "tax", false);
        BigDecimal subtotal = BigDecimal.ZERO;
        List<Map<String, Object>> validatedItems = new ArrayList<>();

        for (Object itemObject : items) {
            if (!(itemObject instanceof Map<?, ?> rawItem)) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "items");
            }
            Long productId = positiveId(rawItem.get("product_id"), "product_id");
            int quantity = positiveInt(rawItem.get("quantity"), "quantity");
            Map<String, Object> product = tenantRow("products", organisationId, productId);
            int stock = ((Number) product.get("stock_level")).intValue();
            if (stock < quantity) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient_stock");
            }
            BigDecimal unitPrice = (BigDecimal) product.get("selling_price");
            BigDecimal unitCost = (BigDecimal) product.get("unit_cost");
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
            subtotal = subtotal.add(lineTotal);
            validatedItems.add(Map.of(
                    "product_id", productId,
                    "quantity", quantity,
                    "unit_price", unitPrice,
                    "unit_cost", unitCost,
                    "total", lineTotal));
        }

        BigDecimal total = subtotal.subtract(discount).add(tax);
        if (total.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "discount");
        }
        LocalDate saleDate = parseDate(input.get("sale_date"), "sale_date");
        Long saleId = insertAndGetId(
                "INSERT INTO sales(organisation_id,branch_id,department_id,customer_id,sale_date,"
                        + "subtotal,discount,tax,total,status,created_by,created_at,updated_at)"
                        + " VALUES (?,?,?,?,?,?,?,?,?, 'posted',?,now(),now())",
                organisationId,
                optionalPositiveId(input, "branch_id"),
                optionalPositiveId(input, "department_id"),
                optionalPositiveId(input, "customer_id"),
                java.sql.Date.valueOf(saleDate),
                subtotal, discount, tax, total, userId);

        for (Map<String, Object> item : validatedItems) {
            Long productId = (Long) item.get("product_id");
            int quantity = (Integer) item.get("quantity");
            jdbcTemplate.update(
                    "INSERT INTO sale_items(organisation_id,sale_id,product_id,quantity,"
                            + "unit_price,unit_cost,total,created_at,updated_at)"
                            + " VALUES (?,?,?,?,?,?,?,now(),now())",
                    organisationId, saleId, productId, quantity,
                    item.get("unit_price"), item.get("unit_cost"), item.get("total"));
            jdbcTemplate.update(
                    "INSERT INTO stock_movements(organisation_id,product_id,movement_type,"
                            + "quantity,reference_type,reference_id,created_at)"
                            + " VALUES (?,?,'sale',?,'sale',?,now())",
                    organisationId, productId, -quantity, saleId);
            jdbcTemplate.update(
                    "UPDATE products SET stock_level=stock_level-?, updated_at=now() "
                            + "WHERE id=? AND organisation_id=?",
                    quantity, productId, organisationId);
        }
        return ApiResponse.ok(Map.of(
                "sale", Map.of("id", saleId, "subtotal", subtotal, "discount", discount,
                        "tax", tax, "total", total, "status", "posted")));
    }

    @PostMapping("/finance/sales/{id}/refund")
    @Transactional
    public ApiResponse<Map<String, Object>> refundSale(
            @PathVariable("id") Long saleId,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.write");
        Long userId = sessionUserId(request);
        Map<String, Object> sale = tenantRow("sales", organisationId, saleId);
        if (!"posted".equals(sale.get("status"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "sale_already_refunded");
        }
        requiredText(input, "reason", 500);
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "SELECT product_id,quantity FROM sale_items "
                        + "WHERE organisation_id=? AND sale_id=?",
                organisationId, saleId);
        for (Map<String, Object> item : items) {
            Long productId = ((Number) item.get("product_id")).longValue();
            int quantity = ((Number) item.get("quantity")).intValue();
            jdbcTemplate.update(
                    "UPDATE products SET stock_level=stock_level+?, updated_at=now() "
                            + "WHERE id=? AND organisation_id=?",
                    quantity, productId, organisationId);
            jdbcTemplate.update(
                    "INSERT INTO stock_movements(organisation_id,product_id,movement_type,"
                            + "quantity,reference_type,reference_id,created_at)"
                            + " VALUES (?,?,'refund',?,'sale_refund',?,now())",
                    organisationId, productId, quantity, saleId);
        }
        jdbcTemplate.update(
                "UPDATE sales SET status='refunded', updated_at=now() "
                        + "WHERE id=? AND organisation_id=?",
                saleId, organisationId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs(organisation_id,user_id,action_type,entity_name,created_at)"
                        + " VALUES (?,?,'sale.refunded','sale',now())",
                organisationId, userId);
        return ApiResponse.ok(Map.of("status", "refunded", "amount", sale.get("total")));
    }

    @GetMapping("/finance/expenses")
    public ApiResponse<Map<String, Object>> expenses(
            @RequestParam(name = "limit", defaultValue = "50") int limit,
            @RequestParam(name = "offset", defaultValue = "0") int offset,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.read");
        if (limit < 1 || limit > 100 || offset < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "pagination");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id,expense_date,amount,description,created_at "
                        + "FROM expenses WHERE organisation_id=? ORDER BY id DESC LIMIT ? OFFSET ?",
                organisationId, limit, offset);
        return ApiResponse.ok(Map.of("expenses", rows));
    }

    @PostMapping("/finance/expenses")
    @Transactional
    public ApiResponse<Map<String, Object>> createExpense(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.write");
        Long userId = sessionUserId(request);
        BigDecimal amount = requiredMoney(input, "amount", true);
        String description = requiredText(input, "description", 255);
        LocalDate expenseDate = parseDate(input.get("expense_date"), "expense_date");
        Long id = insertAndGetId(
                "INSERT INTO expenses(organisation_id,branch_id,department_id,category_id,"
                        + "expense_date,amount,description,created_by,created_at)"
                        + " VALUES (?,?,?,?,?,?,?,?,now())",
                organisationId,
                optionalPositiveId(input, "branch_id"),
                optionalPositiveId(input, "department_id"),
                optionalPositiveId(input, "category_id"),
                java.sql.Date.valueOf(expenseDate),
                amount, description, userId);
        return ApiResponse.ok(Map.of("expense",
                Map.of("id", id, "expense_date", expenseDate.toString(),
                        "amount", amount, "description", description)));
    }

    @GetMapping("/admin/overview")
    public ApiResponse<Map<String, Object>> adminOverview(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "users.manage");
        Integer userCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE organisation_id=?", Integer.class, organisationId);
        Integer branchCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM branches WHERE organisation_id=?", Integer.class, organisationId);
        Integer departmentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM departments WHERE organisation_id=?", Integer.class, organisationId);
        return ApiResponse.ok(Map.of(
                "user_count", userCount,
                "branch_count", branchCount,
                "department_count", departmentCount));
    }

    @GetMapping("/admin/users")
    public ApiResponse<Map<String, Object>> adminUsers(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "users.manage");
        List<Map<String, Object>> users = jdbcTemplate.queryForList(
                "SELECT id,email,full_name,status,session_version,last_login_at "
                        + "FROM users WHERE organisation_id=? ORDER BY id",
                organisationId);
        return ApiResponse.ok(Map.of("users", users));
    }

    @GetMapping("/admin/branches")
    public ApiResponse<Map<String, Object>> adminBranches(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "users.manage");
        List<Map<String, Object>> branches = jdbcTemplate.queryForList(
                "SELECT id,name,code,created_at FROM branches WHERE organisation_id=? ORDER BY id",
                organisationId);
        return ApiResponse.ok(Map.of("branches", branches));
    }

    @PostMapping("/admin/branches")
    @Transactional
    public ApiResponse<Map<String, Object>> createBranch(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "users.manage");
        Long userId = sessionUserId(request);
        String name = requiredText(input, "name", 160);
        String code = requiredText(input, "code", 30).toLowerCase();
        Long id = insertAndGetId(
                "INSERT INTO branches(organisation_id,name,code,created_by,created_at,updated_at)"
                        + " VALUES (?,?,?, ?,now(),now())",
                organisationId, name, code, userId);
        return ApiResponse.ok(Map.of("branch",
                Map.of("id", id, "name", name, "code", code)));
    }

    @PatchMapping("/admin/branches/{id}")
    @Transactional
    public ApiResponse<Map<String, Object>> updateBranch(
            @PathVariable("id") Long branchId,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "users.manage");
        String name = input.containsKey("name") ? requiredText(input, "name", 160) : null;
        String code = input.containsKey("code")
                ? requiredText(input, "code", 30).toLowerCase(java.util.Locale.ROOT)
                : null;
        if (name == null && code == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        int updated = 0;
        if (name != null && code != null) {
            updated = jdbcTemplate.update(
                    "UPDATE branches SET name=?, code=?, updated_at=now() "
                            + "WHERE id=? AND organisation_id=?",
                    name, code, branchId, organisationId);
        } else if (name != null) {
            updated = jdbcTemplate.update(
                    "UPDATE branches SET name=?, updated_at=now() "
                            + "WHERE id=? AND organisation_id=?",
                    name, branchId, organisationId);
        } else {
            updated = jdbcTemplate.update(
                    "UPDATE branches SET code=?, updated_at=now() "
                            + "WHERE id=? AND organisation_id=?",
                    code, branchId, organisationId);
        }
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "branch_not_found");
        }
        Map<String, Object> branch = jdbcTemplate.queryForMap(
                "SELECT id,name,code,updated_at FROM branches WHERE id=? AND organisation_id=?",
                branchId, organisationId);
        return ApiResponse.ok(Map.of("branch", branch));
    }

    @GetMapping("/admin/departments")
    public ApiResponse<Map<String, Object>> adminDepartments(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "users.manage");
        List<Map<String, Object>> departments = jdbcTemplate.queryForList(
                "SELECT id,name,code,branch_id,created_at "
                        + "FROM departments WHERE organisation_id=? ORDER BY id",
                organisationId);
        return ApiResponse.ok(Map.of("departments", departments));
    }

    @PostMapping("/admin/departments")
    @Transactional
    public ApiResponse<Map<String, Object>> createDepartment(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "users.manage");
        Long userId = sessionUserId(request);
        String name = requiredText(input, "name", 120);
        String code = requiredText(input, "code", 30).toLowerCase();
        Long branchId = optionalPositiveId(input, "branch_id");
        validateOptionalTenantReference("branches", organisationId, branchId);
        Long id = insertAndGetId(
                "INSERT INTO departments(organisation_id,branch_id,name,code,created_by,created_at,updated_at)"
                        + " VALUES (?,?,?,?,?,now(),now())",
                organisationId, branchId, name, code, userId);
        return ApiResponse.ok(Map.of("department",
                Map.of("id", id, "name", name, "code", code)));
    }

    @PatchMapping("/admin/departments/{id}")
    @Transactional
    public ApiResponse<Map<String, Object>> updateDepartment(
            @PathVariable("id") Long departmentId,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "users.manage");
        String name = input.containsKey("name") ? requiredText(input, "name", 120) : null;
        String code = input.containsKey("code")
                ? requiredText(input, "code", 30).toLowerCase(java.util.Locale.ROOT)
                : null;
        Long branchId = input.containsKey("branch_id")
                ? optionalPositiveId(input, "branch_id")
                : null;
        if (name == null && code == null && !input.containsKey("branch_id")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        if (input.containsKey("branch_id")) {
            validateOptionalTenantReference("branches", organisationId, branchId);
        }
        Map<String, Object> existing;
        try {
            existing = jdbcTemplate.queryForMap(
                    "SELECT id,name,code,branch_id FROM departments "
                            + "WHERE id=? AND organisation_id=?",
                    departmentId, organisationId);
        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "department_not_found");
        }
        String nextName = name == null ? existing.get("name").toString() : name;
        String nextCode = code == null ? existing.get("code").toString() : code;
        Long nextBranchId = input.containsKey("branch_id")
                ? branchId
                : existing.get("branch_id") == null
                        ? null
                        : ((Number) existing.get("branch_id")).longValue();
        int updated = jdbcTemplate.update(
                "UPDATE departments SET name=?,code=?,branch_id=?,updated_at=now() "
                        + "WHERE id=? AND organisation_id=?",
                nextName, nextCode, nextBranchId, departmentId, organisationId);
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "department_not_found");
        }
        Map<String, Object> department = jdbcTemplate.queryForMap(
                "SELECT id,name,code,branch_id,updated_at "
                        + "FROM departments WHERE id=? AND organisation_id=?",
                departmentId, organisationId);
        return ApiResponse.ok(Map.of("department", department));
    }

    @GetMapping("/admin/roles")
    public ApiResponse<Map<String, Object>> adminRoles(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "users.manage");
        List<Map<String, Object>> roles = jdbcTemplate.queryForList(
                "SELECT r.id,r.name,r.description "
                        + "FROM roles r WHERE r.organisation_id=? ORDER BY r.id",
                organisationId);
        return ApiResponse.ok(Map.of("roles", roles));
    }

    @GetMapping("/admin/audit-logs")
    public ApiResponse<Map<String, Object>> adminAuditLogs(
            @RequestParam(name = "limit", defaultValue = "50") int limit,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "users.manage");
        if (limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "pagination");
        }
        List<Map<String, Object>> logs = jdbcTemplate.queryForList(
                "SELECT id,user_id,action_type,entity_name,details,created_at "
                        + "FROM audit_logs WHERE organisation_id=? ORDER BY id DESC LIMIT ?",
                organisationId, limit);
        return ApiResponse.ok(Map.of("logs", logs));
    }

    private Long requireTenant(HttpServletRequest request, String permission) {
        Long organisationId = sessionOrganisationId(request);
        if (organisationId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "tenant_required");
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT p.id) FROM permissions p "
                        + "JOIN role_permissions rp ON rp.permission_id=p.id "
                        + "JOIN user_roles ur ON ur.role_id=rp.role_id "
                        + "WHERE ur.user_id=? AND p.code=?",
                Integer.class, sessionUserId(request), permission);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "forbidden");
        }
        return organisationId;
    }

    private Long sessionUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        Object value = session.getAttribute("VANTIQ_USER_ID");
        if (!(value instanceof Number number)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return number.longValue();
    }

    private Long sessionOrganisationId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return null;
        Object value = session.getAttribute("VANTIQ_ORGANISATION_ID");
        return value instanceof Number number ? number.longValue() : null;
    }

    private Map<String, Object> tenantRow(String table, Long organisationId, Long id) {
        if (!List.of("products", "sales").contains(table)) {
            throw new IllegalArgumentException("Unsupported tenant table");
        }
        try {
            return jdbcTemplate.queryForMap(
                    "SELECT * FROM " + table + " WHERE id=? AND organisation_id=?",
                    id, organisationId);
        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, table + "_not_found");
        }
    }

    private void validateOptionalTenantReference(String table, Long organisationId, Long id) {
        if (id == null) return;
        if (!List.of("branches", "product_categories").contains(table)) {
            throw new IllegalArgumentException("Unsupported tenant reference");
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE id=? AND organisation_id=?",
                Integer.class, id, organisationId);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "invalid_" + table);
        }
    }

    private static Map<String, Object> lowerCaseKeys(Map<String, Object> row) {
        Map<String, Object> normalized = new java.util.LinkedHashMap<>();
        row.forEach((key, value) -> normalized.put(key.toLowerCase(java.util.Locale.ROOT), value));
        return normalized;
    }

    private static String requiredText(Map<String, Object> input, String field, int max) {
        Object value = input.get(field);
        if (!(value instanceof String text) || text.trim().isEmpty() || text.trim().length() > max) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return text.trim();
    }

    private static String optionalText(Map<String, Object> input, String field, int max) {
        if (!input.containsKey(field) || input.get(field) == null) return null;
        Object value = input.get(field);
        if (!(value instanceof String text) || text.trim().length() > max) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return text.trim().isEmpty() ? null : text.trim();
    }

    private static BigDecimal requiredTaxRate(Map<String, Object> input) {
        Object value = input.get("tax_rate");
        if (value instanceof Number number) value = number.toString();
        if (!(value instanceof String text)
                || !text.matches("(?:0|[1-9]\\d*)(?:\\.\\d{1,4})?")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "tax_rate");
        }
        BigDecimal rate = new BigDecimal(text);
        if (rate.compareTo(BigDecimal.ZERO) < 0
                || rate.compareTo(new BigDecimal("100")) > 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "tax_rate");
        }
        return rate;
    }

    private static BigDecimal requiredMoney(Map<String, Object> input, String field, boolean positive) {
        Object value = input.get(field);
        if (value instanceof Number number) {
            value = number.toString();
        }
        if (!(value instanceof String text) || !text.matches("\\d+(?:\\.\\d{1,2})?")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        BigDecimal amount = new BigDecimal(text);
        if (positive ? amount.signum() <= 0 : amount.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return amount.setScale(2);
    }

    private static int requiredInt(Map<String, Object> input, String field) {
        Object value = input.get(field);
        if (!(value instanceof Number number)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return number.intValue();
    }

    private static int optionalInt(Map<String, Object> input, String field, int defaultValue) {
        Object value = input.get(field);
        if (value == null) return defaultValue;
        if (!(value instanceof Number number)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return number.intValue();
    }

    private static int positiveInt(Object value, String field) {
        if (!(value instanceof Number number) || number.intValue() < 1) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return number.intValue();
    }

    private static Long positiveId(Object value, String field) {
        if (!(value instanceof Number number) || number.longValue() < 1) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return number.longValue();
    }

    private static Long optionalPositiveId(Map<String, Object> input, String field) {
        Object value = input.get(field);
        if (value == null) return null;
        return positiveId(value, field);
    }

    private Long insertAndGetId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("The database did not return a generated identifier.");
        }
        return key.longValue();
    }

    private static LocalDate parseDate(Object value, String field) {
        if (!(value instanceof String text) || text.isBlank()) {
            if ("sale_date".equals(field) || "expense_date".equals(field)) {
                return LocalDate.now();
            }
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        try {
            return LocalDate.parse(text);
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
    }
}
