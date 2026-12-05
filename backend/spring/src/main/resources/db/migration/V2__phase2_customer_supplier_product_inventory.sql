ALTER TABLE customers
    ADD COLUMN IF NOT EXISTS customer_code VARCHAR(80),
    ADD COLUMN IF NOT EXISTS phone VARCHAR(80),
    ADD COLUMN IF NOT EXISTS address TEXT,
    ADD COLUMN IF NOT EXISTS billing_address TEXT,
    ADD COLUMN IF NOT EXISTS branch_id BIGINT;

CREATE UNIQUE INDEX IF NOT EXISTS uq_customers_org_code
    ON customers(organisation_id, customer_code)
    WHERE customer_code IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_customers_org_status_name
    ON customers(organisation_id, status, name);

ALTER TABLE suppliers
    ADD COLUMN IF NOT EXISTS supplier_code VARCHAR(80),
    ADD COLUMN IF NOT EXISTS phone VARCHAR(80),
    ADD COLUMN IF NOT EXISTS address TEXT,
    ADD COLUMN IF NOT EXISTS payment_terms VARCHAR(120),
    ADD COLUMN IF NOT EXISTS payment_account VARCHAR(180),
    ADD COLUMN IF NOT EXISTS branch_id BIGINT;

CREATE UNIQUE INDEX IF NOT EXISTS uq_suppliers_org_code
    ON suppliers(organisation_id, supplier_code)
    WHERE supplier_code IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_suppliers_org_status_name
    ON suppliers(organisation_id, status, name);

ALTER TABLE product_categories
    ADD COLUMN IF NOT EXISTS description VARCHAR(255),
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'active';

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS description TEXT,
    ADD COLUMN IF NOT EXISTS unit_of_measure VARCHAR(40),
    ADD COLUMN IF NOT EXISTS tax_rate NUMERIC(9,4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'active';

CREATE INDEX IF NOT EXISTS idx_products_org_status_name
    ON products(organisation_id, status, name);
CREATE INDEX IF NOT EXISTS idx_products_org_sku
    ON products(organisation_id, sku);

CREATE TABLE IF NOT EXISTS inventory_balances (
    organisation_id BIGINT NOT NULL REFERENCES organisations(id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL,
    branch_id BIGINT NOT NULL,
    stock_level INTEGER NOT NULL DEFAULT 0 CHECK (stock_level >= 0),
    opening_stock INTEGER NOT NULL DEFAULT 0 CHECK (opening_stock >= 0),
    reorder_level INTEGER NOT NULL DEFAULT 0,
    updated_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (organisation_id, product_id, branch_id),
    FOREIGN KEY (organisation_id, product_id) REFERENCES products(organisation_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organisation_id, branch_id) REFERENCES branches(organisation_id, id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_inventory_balances_org_branch
    ON inventory_balances(organisation_id, branch_id);

ALTER TABLE customers
    ADD CONSTRAINT fk_customers_branch_tenant
    FOREIGN KEY (organisation_id, branch_id) REFERENCES branches(organisation_id, id) ON DELETE SET NULL (branch_id);

ALTER TABLE suppliers
    ADD CONSTRAINT fk_suppliers_branch_tenant
    FOREIGN KEY (organisation_id, branch_id) REFERENCES branches(organisation_id, id) ON DELETE SET NULL (branch_id);
