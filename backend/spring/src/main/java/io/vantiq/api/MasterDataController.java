package io.vantiq.api;

import io.vantiq.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.EmptyResultDataAccessException;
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
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class MasterDataController {
    private final JdbcTemplate jdbcTemplate;

    public MasterDataController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/finance/customers")
    public ApiResponse<Map<String, Object>> customers(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "branch_id", required = false) Long branchId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "50") int size,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.read");
        validatePage(page, size);
        validateOptionalBranch(organisationId, branchId);
        StringBuilder sql = new StringBuilder(
                "SELECT id,customer_code,name,email,phone,address,billing_address,status,branch_id,created_at "
                        + "FROM customers WHERE organisation_id=?");
        List<Object> args = new java.util.ArrayList<>();
        args.add(organisationId);
        if (search != null && !search.isBlank()) {
            sql.append(" AND (LOWER(name) LIKE LOWER(?) OR LOWER(COALESCE(email,'')) LIKE LOWER(?) "
                    + "OR LOWER(COALESCE(customer_code,'')) LIKE LOWER(?)");
            sql.append(")");
            String term = "%" + search.trim() + "%";
            args.add(term);
            args.add(term);
            args.add(term);
        }
        if (status != null && !status.isBlank()) {
            validateStatus(status, List.of("active", "inactive", "blocked"));
            sql.append(" AND status=?");
            args.add(status);
        }
        if (branchId != null) {
            sql.append(" AND branch_id=?");
            args.add(branchId);
        }
        sql.append(" ORDER BY name ASC LIMIT ? OFFSET ?");
        args.add(size);
        args.add(page * size);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customers WHERE organisation_id=?", Integer.class, organisationId);
        return ApiResponse.ok(Map.of(
                "customers", rows.stream().map(MasterDataController::lowerCaseKeys).toList(),
                "page", page, "size", size, "total", total == null ? 0 : total));
    }

    @PostMapping("/finance/customers")
    @Transactional
    public ApiResponse<Map<String, Object>> createCustomer(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.write");
        Long userId = sessionUserId(request);
        String name = requiredText(input, "name", 180);
        String email = optionalEmail(input, "email");
        String code = optionalCode(input, "customer_code", 80);
        Long branchId = optionalPositiveId(input, "branch_id");
        validateOptionalBranch(organisationId, branchId);
        validateCustomerDuplicate(organisationId, code, email, null);
        if (code == null) code = generateCustomerCode(organisationId);
        String status = input.containsKey("status") ? requiredText(input, "status", 20) : "active";
        validateStatus(status, List.of("active", "inactive", "blocked"));
        Long id = insertAndGetId(
                "INSERT INTO customers(organisation_id,branch_id,customer_code,name,email,phone,address,"
                        + "billing_address,status,created_by,created_at,updated_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,now(),now())",
                organisationId, branchId, code, name, email,
                optionalText(input, "phone", 80),
                optionalText(input, "address", 400),
                optionalText(input, "billing_address", 400),
                status,
                userId);
        audit(organisationId, userId, "customer.created", "customer");
        return ApiResponse.ok(Map.of("customer", customerRow(organisationId, id)));
    }

    @GetMapping("/finance/customers/{id}")
    public ApiResponse<Map<String, Object>> customer(
            @PathVariable("id") Long id,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.read");
        return ApiResponse.ok(Map.of("customer", customerRow(organisationId, id)));
    }

    @PatchMapping("/finance/customers/{id}")
    @Transactional
    public ApiResponse<Map<String, Object>> updateCustomer(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "finance.write");
        Long userId = sessionUserId(request);
        Map<String, Object> existing = customerRowRaw(organisationId, id);
        String name = input.containsKey("name") ? requiredText(input, "name", 180)
                : existing.get("name").toString();
        String email = input.containsKey("email") ? optionalEmail(input, "email")
                : (existing.get("email") == null ? null : existing.get("email").toString());
        String code = input.containsKey("customer_code") ? optionalCode(input, "customer_code", 80)
                : (existing.get("customer_code") == null ? null : existing.get("customer_code").toString());
        if (code == null) code = existing.get("customer_code") == null ? generateCustomerCode(organisationId)
                : existing.get("customer_code").toString();
        String phone = input.containsKey("phone") ? optionalText(input, "phone", 80)
                : (existing.get("phone") == null ? null : existing.get("phone").toString());
        String address = input.containsKey("address") ? optionalText(input, "address", 400)
                : (existing.get("address") == null ? null : existing.get("address").toString());
        String billingAddress = input.containsKey("billing_address")
                ? optionalText(input, "billing_address", 400)
                : (existing.get("billing_address") == null ? null : existing.get("billing_address").toString());
        String status = input.containsKey("status") ? requiredText(input, "status", 20)
                : existing.get("status").toString();
        validateStatus(status, List.of("active", "inactive", "blocked"));
        Long branchId = input.containsKey("branch_id") ? optionalPositiveId(input, "branch_id")
                : (existing.get("branch_id") == null ? null : ((Number) existing.get("branch_id")).longValue());
        validateOptionalBranch(organisationId, branchId);
        validateCustomerDuplicate(organisationId, code, email, id);
        jdbcTemplate.update(
                "UPDATE customers SET customer_code=?,name=?,email=?,phone=?,address=?,billing_address=?,"
                        + "status=?,branch_id=?,updated_at=now() WHERE id=? AND organisation_id=?",
                code, name, email, phone, address, billingAddress, status, branchId, id, organisationId);
        audit(organisationId, userId, "customer.updated", "customer");
        return ApiResponse.ok(Map.of("customer", customerRow(organisationId, id)));
    }

    @GetMapping("/operations/suppliers")
    public ApiResponse<Map<String, Object>> suppliers(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "branch_id", required = false) Long branchId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "50") int size,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.read");
        validatePage(page, size);
        validateOptionalBranch(organisationId, branchId);
        StringBuilder sql = new StringBuilder(
                "SELECT id,supplier_code,name,contact_email,phone,address,payment_terms,payment_account,"
                        + "status,branch_id,created_at FROM suppliers WHERE organisation_id=?");
        List<Object> args = new java.util.ArrayList<>();
        args.add(organisationId);
        if (search != null && !search.isBlank()) {
            sql.append(" AND (LOWER(name) LIKE LOWER(?) OR LOWER(COALESCE(contact_email,'')) LIKE LOWER(?) "
                    + "OR LOWER(COALESCE(supplier_code,'')) LIKE LOWER(?)");
            sql.append(")");
            String term = "%" + search.trim() + "%";
            args.add(term);
            args.add(term);
            args.add(term);
        }
        if (status != null && !status.isBlank()) {
            validateStatus(status, List.of("active", "inactive"));
            sql.append(" AND status=?");
            args.add(status);
        }
        if (branchId != null) {
            sql.append(" AND branch_id=?");
            args.add(branchId);
        }
        sql.append(" ORDER BY name ASC LIMIT ? OFFSET ?");
        args.add(size);
        args.add(page * size);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM suppliers WHERE organisation_id=?", Integer.class, organisationId);
        return ApiResponse.ok(Map.of(
                "suppliers", rows.stream().map(MasterDataController::lowerCaseKeys).toList(),
                "page", page, "size", size, "total", total == null ? 0 : total));
    }

    @PostMapping("/operations/suppliers")
    @Transactional
    public ApiResponse<Map<String, Object>> createSupplier(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.write");
        Long userId = sessionUserId(request);
        String name = requiredText(input, "name", 180);
        String email = optionalEmail(input, "contact_email");
        String code = optionalCode(input, "supplier_code", 80);
        Long branchId = optionalPositiveId(input, "branch_id");
        validateOptionalBranch(organisationId, branchId);
        validateSupplierDuplicate(organisationId, code, email, null);
        if (code == null) code = generateSupplierCode(organisationId);
        String status = input.containsKey("status") ? requiredText(input, "status", 20) : "active";
        validateStatus(status, List.of("active", "inactive"));
        Long id = insertAndGetId(
                "INSERT INTO suppliers(organisation_id,branch_id,supplier_code,name,contact_email,phone,address,"
                        + "payment_terms,payment_account,status,created_by,created_at,updated_at) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,now(),now())",
                organisationId, branchId, code, name, email,
                optionalText(input, "phone", 80),
                optionalText(input, "address", 400),
                optionalText(input, "payment_terms", 120),
                optionalText(input, "payment_account", 180),
                status, userId);
        audit(organisationId, userId, "supplier.created", "supplier");
        return ApiResponse.ok(Map.of("supplier", supplierRow(organisationId, id)));
    }

    @GetMapping("/operations/suppliers/{id}")
    public ApiResponse<Map<String, Object>> supplier(
            @PathVariable("id") Long id,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.read");
        return ApiResponse.ok(Map.of("supplier", supplierRow(organisationId, id)));
    }

    @PatchMapping("/operations/suppliers/{id}")
    @Transactional
    public ApiResponse<Map<String, Object>> updateSupplier(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.write");
        Long userId = sessionUserId(request);
        Map<String, Object> existing = supplierRowRaw(organisationId, id);
        String name = input.containsKey("name") ? requiredText(input, "name", 180)
                : existing.get("name").toString();
        String email = input.containsKey("contact_email") ? optionalEmail(input, "contact_email")
                : (existing.get("contact_email") == null ? null : existing.get("contact_email").toString());
        String code = input.containsKey("supplier_code") ? optionalCode(input, "supplier_code", 80)
                : (existing.get("supplier_code") == null ? null : existing.get("supplier_code").toString());
        if (code == null) code = existing.get("supplier_code") == null ? generateSupplierCode(organisationId)
                : existing.get("supplier_code").toString();
        String status = input.containsKey("status") ? requiredText(input, "status", 20)
                : existing.get("status").toString();
        validateStatus(status, List.of("active", "inactive"));
        Long branchId = input.containsKey("branch_id") ? optionalPositiveId(input, "branch_id")
                : (existing.get("branch_id") == null ? null : ((Number) existing.get("branch_id")).longValue());
        validateOptionalBranch(organisationId, branchId);
        validateSupplierDuplicate(organisationId, code, email, id);
        jdbcTemplate.update(
                "UPDATE suppliers SET supplier_code=?,name=?,contact_email=?,phone=?,address=?,payment_terms=?,"
                        + "payment_account=?,status=?,branch_id=?,updated_at=now() "
                        + "WHERE id=? AND organisation_id=?",
                code, name, email,
                input.containsKey("phone") ? optionalText(input, "phone", 80)
                        : existing.get("phone"),
                input.containsKey("address") ? optionalText(input, "address", 400)
                        : existing.get("address"),
                input.containsKey("payment_terms") ? optionalText(input, "payment_terms", 120)
                        : existing.get("payment_terms"),
                input.containsKey("payment_account") ? optionalText(input, "payment_account", 180)
                        : existing.get("payment_account"),
                status, branchId, id, organisationId);
        audit(organisationId, userId, "supplier.updated", "supplier");
        return ApiResponse.ok(Map.of("supplier", supplierRow(organisationId, id)));
    }

    @GetMapping("/operations/product-categories")
    public ApiResponse<Map<String, Object>> categories(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "operations.read");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id,name,description,status,created_at FROM product_categories "
                        + "WHERE organisation_id=? ORDER BY name",
                organisationId);
        return ApiResponse.ok(Map.of("categories",
                rows.stream().map(MasterDataController::lowerCaseKeys).toList()));
    }

    @PostMapping("/operations/product-categories")
    @Transactional
    public ApiResponse<Map<String, Object>> createCategory(
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.write");
        Long userId = sessionUserId(request);
        String name = requiredText(input, "name", 120);
        String status = input.containsKey("status") ? requiredText(input, "status", 20) : "active";
        validateStatus(status, List.of("active", "inactive"));
        Integer duplicate = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_categories WHERE organisation_id=? AND LOWER(name)=LOWER(?)",
                Integer.class, organisationId, name);
        if (duplicate != null && duplicate > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_category");
        }
        Long id = insertAndGetId(
                "INSERT INTO product_categories(organisation_id,name,description,status,created_by,"
                        + "created_at,updated_at) VALUES (?,?,?,?,?,now(),now())",
                organisationId, name, optionalText(input, "description", 255), status, userId);
        audit(organisationId, userId, "product_category.created", "product_category");
        return ApiResponse.ok(Map.of("category",
                Map.of("id", id, "name", name, "status", status)));
    }

    @GetMapping("/operations/products/{id}")
    public ApiResponse<Map<String, Object>> product(
            @PathVariable("id") Long id,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.read");
        return ApiResponse.ok(Map.of("product", productRow(organisationId, id)));
    }

    @PatchMapping("/operations/products/{id}")
    @Transactional
    public ApiResponse<Map<String, Object>> updateProduct(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.write");
        Long userId = sessionUserId(request);
        Map<String, Object> existing = productRowRaw(organisationId, id);
        String name = input.containsKey("name") ? requiredText(input, "name", 180)
                : existing.get("name").toString();
        String sku = input.containsKey("sku") ? requiredText(input, "sku", 80)
                : existing.get("sku").toString();
        validateSku(organisationId, sku, id);
        BigDecimal unitCost = input.containsKey("unit_cost") ? requiredMoney(input, "unit_cost", false)
                : existing.get("unit_cost") instanceof BigDecimal decimal
                        ? decimal : new BigDecimal(existing.get("unit_cost").toString());
        BigDecimal sellingPrice = input.containsKey("selling_price") ? requiredMoney(input, "selling_price", false)
                : existing.get("selling_price") instanceof BigDecimal decimal
                        ? decimal : new BigDecimal(existing.get("selling_price").toString());
        int reorderLevel = input.containsKey("reorder_level") ? optionalInt(input, "reorder_level", 0)
                : ((Number) existing.get("reorder_level")).intValue();
        if (reorderLevel < 0 || reorderLevel > 100000000) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "reorder_level");
        }
        Long branchId = input.containsKey("branch_id") ? optionalPositiveId(input, "branch_id")
                : (existing.get("branch_id") == null ? null : ((Number) existing.get("branch_id")).longValue());
        Long categoryId = input.containsKey("category_id") ? optionalPositiveId(input, "category_id")
                : (existing.get("category_id") == null ? null : ((Number) existing.get("category_id")).longValue());
        validateOptionalBranch(organisationId, branchId);
        validateOptionalCategory(organisationId, categoryId);
        String status = input.containsKey("status") ? requiredText(input, "status", 20)
                : existing.get("status").toString();
        validateStatus(status, List.of("active", "inactive"));
        jdbcTemplate.update(
                "UPDATE products SET name=?,sku=?,unit_cost=?,selling_price=?,reorder_level=?,"
                        + "branch_id=?,category_id=?,description=?,unit_of_measure=?,tax_rate=?,status=?,updated_at=now() "
                        + "WHERE id=? AND organisation_id=?",
                name, sku, unitCost, sellingPrice, reorderLevel, branchId, categoryId,
                input.containsKey("description") ? optionalText(input, "description", 4000)
                        : existing.get("description"),
                input.containsKey("unit_of_measure") ? optionalText(input, "unit_of_measure", 40)
                        : existing.get("unit_of_measure"),
                input.containsKey("tax_rate") ? requiredTaxRate(input) : existing.get("tax_rate"),
                status, id, organisationId);
        audit(organisationId, userId, "product.updated", "product");
        return ApiResponse.ok(Map.of("product", productRow(organisationId, id)));
    }

    @PatchMapping("/operations/product-categories/{id}")
    @Transactional
    public ApiResponse<Map<String, Object>> updateCategory(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.write");
        Long userId = sessionUserId(request);
        Map<String, Object> existing;
        try {
            existing = jdbcTemplate.queryForMap(
                    "SELECT id,name,description,status FROM product_categories "
                            + "WHERE id=? AND organisation_id=?",
                    id, organisationId);
        } catch (EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "category_not_found");
        }
        String name = input.containsKey("name") ? requiredText(input, "name", 120)
                : existing.get("name").toString();
        String status = input.containsKey("status") ? requiredText(input, "status", 20)
                : existing.get("status").toString();
        validateStatus(status, List.of("active", "inactive"));
        Integer duplicate = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_categories "
                        + "WHERE organisation_id=? AND LOWER(name)=LOWER(?) AND id<>?",
                Integer.class, organisationId, name, id);
        if (duplicate != null && duplicate > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_category");
        }
        jdbcTemplate.update(
                "UPDATE product_categories SET name=?,description=?,status=?,updated_at=now() "
                        + "WHERE id=? AND organisation_id=?",
                name,
                input.containsKey("description") ? optionalText(input, "description", 255)
                        : existing.get("description"),
                status, id, organisationId);
        audit(organisationId, userId, "product_category.updated", "product_category");
        return ApiResponse.ok(Map.of("category",
                lowerCaseKeys(jdbcTemplate.queryForMap(
                        "SELECT id,name,description,status,updated_at FROM product_categories "
                                + "WHERE id=? AND organisation_id=?",
                        id, organisationId))));
    }

    @GetMapping("/operations/products/{id}/movements")
    public ApiResponse<Map<String, Object>> movements(
            @PathVariable("id") Long id,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "50") int size,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "operations.read");
        validatePage(page, size);
        productRowRaw(organisationId, id);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id,movement_type,quantity,unit_cost,reference_type,reference_id,notes,"
                        + "branch_id,created_at FROM stock_movements "
                        + "WHERE organisation_id=? AND product_id=? "
                        + "ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                organisationId, id, size, page * size);
        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM stock_movements "
                        + "WHERE organisation_id=? AND product_id=?",
                Integer.class, organisationId, id);
        return ApiResponse.ok(Map.of(
                "movements", rows.stream().map(MasterDataController::lowerCaseKeys).toList(),
                "page", page, "size", size, "total", total == null ? 0 : total));
    }

    private Map<String, Object> customerRowRaw(Long organisationId, Long id) {
        try {
            return jdbcTemplate.queryForMap(
                    "SELECT id,organisation_id,branch_id,customer_code,name,email,phone,address,"
                            + "billing_address,status,created_at,updated_at "
                            + "FROM customers WHERE id=? AND organisation_id=?",
                    id, organisationId);
        } catch (EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "customer_not_found");
        }
    }

    private Map<String, Object> customerRow(Long organisationId, Long id) {
        return lowerCaseKeys(customerRowRaw(organisationId, id));
    }

    private Map<String, Object> supplierRowRaw(Long organisationId, Long id) {
        try {
            return jdbcTemplate.queryForMap(
                    "SELECT id,organisation_id,branch_id,supplier_code,name,contact_email,phone,address,"
                            + "payment_terms,payment_account,status,created_at,updated_at "
                            + "FROM suppliers WHERE id=? AND organisation_id=?",
                    id, organisationId);
        } catch (EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "supplier_not_found");
        }
    }

    private Map<String, Object> supplierRow(Long organisationId, Long id) {
        return lowerCaseKeys(supplierRowRaw(organisationId, id));
    }

    private Map<String, Object> productRowRaw(Long organisationId, Long id) {
        try {
            return jdbcTemplate.queryForMap(
                    "SELECT p.id,p.organisation_id,p.branch_id,p.category_id,p.name,p.sku,p.unit_cost,"
                            + "p.selling_price,p.stock_level,p.reorder_level,p.description,p.unit_of_measure,"
                            + "p.tax_rate,p.status,p.created_at,p.updated_at,"
                            + "b.name AS branch_name,pc.name AS category_name "
                            + "FROM products p "
                            + "LEFT JOIN branches b ON b.id=p.branch_id AND b.organisation_id=p.organisation_id "
                            + "LEFT JOIN product_categories pc ON pc.id=p.category_id "
                            + "AND pc.organisation_id=p.organisation_id "
                            + "WHERE p.id=? AND p.organisation_id=?",
                    id, organisationId);
        } catch (EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "product_not_found");
        }
    }

    private Map<String, Object> productRow(Long organisationId, Long id) {
        return lowerCaseKeys(productRowRaw(organisationId, id));
    }

    private void validateCustomerDuplicate(
            Long organisationId,
            String code,
            String email,
            Long excludingId
    ) {
        if (code != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM customers WHERE organisation_id=? "
                            + "AND LOWER(customer_code)=LOWER(?)"
                            + (excludingId == null ? "" : " AND id<>?"),
                    Integer.class,
                    excludingId == null
                            ? new Object[]{organisationId, code}
                            : new Object[]{organisationId, code, excludingId});
            if (count != null && count > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_customer_code");
            }
        }
        if (email != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM customers WHERE organisation_id=? "
                            + "AND LOWER(email)=LOWER(?)"
                            + (excludingId == null ? "" : " AND id<>?"),
                    Integer.class,
                    excludingId == null
                            ? new Object[]{organisationId, email}
                            : new Object[]{organisationId, email, excludingId});
            if (count != null && count > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_customer_email");
            }
        }
    }

    private void validateSupplierDuplicate(
            Long organisationId,
            String code,
            String email,
            Long excludingId
    ) {
        if (code != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM suppliers WHERE organisation_id=? "
                            + "AND LOWER(supplier_code)=LOWER(?)"
                            + (excludingId == null ? "" : " AND id<>?"),
                    Integer.class,
                    excludingId == null
                            ? new Object[]{organisationId, code}
                            : new Object[]{organisationId, code, excludingId});
            if (count != null && count > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_supplier_code");
            }
        }
        if (email != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM suppliers WHERE organisation_id=? "
                            + "AND LOWER(contact_email)=LOWER(?)"
                            + (excludingId == null ? "" : " AND id<>?"),
                    Integer.class,
                    excludingId == null
                            ? new Object[]{organisationId, email}
                            : new Object[]{organisationId, email, excludingId});
            if (count != null && count > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_supplier_email");
            }
        }
    }

    private void validateSku(Long organisationId, String sku, Long excludingId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE organisation_id=? "
                        + "AND LOWER(sku)=LOWER(?)"
                        + (excludingId == null ? "" : " AND id<>?"),
                Integer.class,
                excludingId == null
                        ? new Object[]{organisationId, sku}
                        : new Object[]{organisationId, sku, excludingId});
        if (count != null && count > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "duplicate_sku");
        }
    }

    private void validateOptionalBranch(Long organisationId, Long branchId) {
        if (branchId == null) return;
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM branches WHERE id=? AND organisation_id=?",
                Integer.class, branchId, organisationId);
        if (count == null || count != 1) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "invalid_branch");
        }
    }

    private void validateOptionalCategory(Long organisationId, Long categoryId) {
        if (categoryId == null) return;
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_categories "
                        + "WHERE id=? AND organisation_id=?",
                Integer.class, categoryId, organisationId);
        if (count == null || count != 1) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "invalid_category");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "pagination");
        }
    }

    private void validateStatus(String status, List<String> allowed) {
        if (!allowed.contains(status)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "invalid_status");
        }
    }

    private Long requireTenant(HttpServletRequest request, String permission) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        Object organisationValue = session.getAttribute("VANTIQ_ORGANISATION_ID");
        Object userValue = session.getAttribute("VANTIQ_USER_ID");
        if (!(organisationValue instanceof Number organisation)
                || !(userValue instanceof Number user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "tenant_required");
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT p.id) FROM permissions p "
                        + "JOIN role_permissions rp ON rp.permission_id=p.id "
                        + "JOIN user_roles ur ON ur.role_id=rp.role_id "
                        + "WHERE ur.user_id=? AND p.code=?",
                Integer.class, user.longValue(), permission);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "forbidden");
        }
        return organisation.longValue();
    }

    private Long sessionUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        Object value = session.getAttribute("VANTIQ_USER_ID");
        if (!(value instanceof Number number)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return number.longValue();
    }

    private void audit(Long organisationId, Long userId, String action, String entity) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs(organisation_id,user_id,action_type,entity_name,created_at) "
                        + "VALUES (?,?,?,?,now())",
                organisationId, userId, action, entity);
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

    private String generateCustomerCode(Long organisationId) {
        for (int attempt = 0; attempt < 10; attempt++) {
            String code = "CUS-" + java.util.UUID.randomUUID().toString()
                    .substring(0, 8).toUpperCase(Locale.ROOT);
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM customers "
                            + "WHERE organisation_id=? AND customer_code=?",
                    Integer.class, organisationId, code);
            if (count == null || count == 0) return code;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "customer_code_generation_failed");
    }

    private String generateSupplierCode(Long organisationId) {
        for (int attempt = 0; attempt < 10; attempt++) {
            String code = "SUP-" + java.util.UUID.randomUUID().toString()
                    .substring(0, 8).toUpperCase(Locale.ROOT);
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM suppliers "
                            + "WHERE organisation_id=? AND supplier_code=?",
                    Integer.class, organisationId, code);
            if (count == null || count == 0) return code;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "supplier_code_generation_failed");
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

    private static String optionalCode(Map<String, Object> input, String field, int max) {
        if (!input.containsKey(field) || input.get(field) == null) return null;
        Object value = input.get(field);
        if (!(value instanceof String text) || text.trim().isEmpty() || text.trim().length() > max) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        String code = text.trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9][A-Z0-9._/-]{0," + (max - 1) + "}")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return code;
    }

    private static String optionalEmail(Map<String, Object> input, String field) {
        if (!input.containsKey(field) || input.get(field) == null) return null;
        Object value = input.get(field);
        if (!(value instanceof String text) || text.trim().isEmpty()) return null;
        String email = text.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return email;
    }

    private static Long optionalPositiveId(Map<String, Object> input, String field) {
        if (!input.containsKey(field) || input.get(field) == null) return null;
        Object value = input.get(field);
        if (!(value instanceof Number number) || number.longValue() < 1) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return number.longValue();
    }

    private static int optionalInt(Map<String, Object> input, String field, int defaultValue) {
        if (!input.containsKey(field) || input.get(field) == null) return defaultValue;
        Object value = input.get(field);
        if (!(value instanceof Number number) || number.doubleValue() % 1 != 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return number.intValue();
    }

    private static BigDecimal requiredMoney(Map<String, Object> input, String field, boolean positive) {
        Object value = input.get(field);
        if (value instanceof Number number) value = number.toString();
        if (!(value instanceof String text) || !text.matches("\\d+(?:\\.\\d{1,4})?")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        BigDecimal amount = new BigDecimal(text).setScale(2);
        if (positive ? amount.signum() <= 0 : amount.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        return amount;
    }

    private static BigDecimal requiredTaxRate(Map<String, Object> input) {
        Object value = input.get("tax_rate");
        if (value instanceof Number number) value = number.toString();
        if (!(value instanceof String text) || !text.matches("(?:0|[1-9]\\d*)(?:\\.\\d{1,4})?")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "tax_rate");
        }
        BigDecimal rate = new BigDecimal(text);
        if (rate.compareTo(BigDecimal.ZERO) < 0
                || rate.compareTo(new BigDecimal("100")) > 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "tax_rate");
        }
        return rate;
    }

    private static Map<String, Object> lowerCaseKeys(Map<String, Object> row) {
        Map<String, Object> normalized = new LinkedHashMap<>();
        row.forEach((key, value) -> normalized.put(
                key.toLowerCase(Locale.ROOT), value));
        return normalized;
    }
}
