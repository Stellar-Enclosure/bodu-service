ALTER TABLE bd_membership_plan ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_membership_plan ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_membership_plan ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

ALTER TABLE bd_customer_subscription ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_customer_subscription ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_customer_subscription ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

ALTER TABLE bd_quota_wallet ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_quota_wallet ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_quota_wallet ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

ALTER TABLE bd_quota_ledger ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_quota_ledger ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE bd_quota_ledger ADD COLUMN IF NOT EXISTS create_user_id VARCHAR(128) NOT NULL DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_bd_plan_scope ON bd_membership_plan (tenant_id, org_id, dept_id);
CREATE INDEX IF NOT EXISTS idx_bd_sub_scope ON bd_customer_subscription (tenant_id, org_id, dept_id);
CREATE INDEX IF NOT EXISTS idx_bd_wallet_scope ON bd_quota_wallet (tenant_id, org_id, dept_id);
CREATE INDEX IF NOT EXISTS idx_bd_ledger_scope ON bd_quota_ledger (tenant_id, org_id, dept_id);
