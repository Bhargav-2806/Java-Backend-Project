-- Synthetic data only (docs/database/data-dictionary.md "Seed data"). Only ever run on the `local`
-- profile (see application-local.yml's extra flyway.locations) — never against AWS.
-- Fixed, human-readable UUIDs on purpose: a beginner reading this file (or a reviewer) can see
-- exactly which wallet belongs to which customer without hunting through generated ids.

-- The one system customer + system wallet: the other side of every top-up (see V2 comment).
INSERT INTO customer (id, full_name, email, phone, status, kyc_status, created_by, updated_by)
VALUES ('00000000-0000-0000-0000-000000000001', 'System', 'system@wallet.internal', '+910000000000',
        'ACTIVE', 'VERIFIED', 'system', 'system');

INSERT INTO wallet (id, customer_id, currency, status, balance, is_system)
VALUES ('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', 'PHP',
        'ACTIVE', 0.00, true);

-- 5 synthetic customers, varied status/kyc_status so every KYC/eligibility branch has test data.
INSERT INTO customer (id, full_name, email, phone, status, kyc_status, created_by, updated_by) VALUES
    ('00000000-0000-0000-0000-000000000011', 'Customer One',   'customer1@example.test', '+919000000001', 'ACTIVE',    'VERIFIED', 'system', 'system'),
    ('00000000-0000-0000-0000-000000000012', 'Customer Two',   'customer2@example.test', '+919000000002', 'ACTIVE',    'PENDING',  'system', 'system'),
    ('00000000-0000-0000-0000-000000000013', 'Customer Three', 'customer3@example.test', '+919000000003', 'ACTIVE',    'REJECTED', 'system', 'system'),
    ('00000000-0000-0000-0000-000000000014', 'Customer Four',  'customer4@example.test', '+919000000004', 'SUSPENDED', 'VERIFIED', 'system', 'system'),
    ('00000000-0000-0000-0000-000000000015', 'Customer Five',  'customer5@example.test', '+919000000005', 'ACTIVE',    'VERIFIED', 'system', 'system');

-- A PHP wallet for each (eligibility rule is status=ACTIVE && kyc=VERIFIED, so #2/#3/#4 above would
-- be rejected by the real "create wallet" endpoint later — these rows exist only to give the
-- reconciliation job and transaction-history queries something to look at from Day 3 onward).
INSERT INTO wallet (id, customer_id, currency, status, balance) VALUES
    ('00000000-0000-0000-0000-000000000021', '00000000-0000-0000-0000-000000000011', 'PHP', 'ACTIVE', 1000.00),
    ('00000000-0000-0000-0000-000000000022', '00000000-0000-0000-0000-000000000012', 'PHP', 'ACTIVE', 0.00),
    ('00000000-0000-0000-0000-000000000023', '00000000-0000-0000-0000-000000000013', 'PHP', 'ACTIVE', 0.00),
    ('00000000-0000-0000-0000-000000000024', '00000000-0000-0000-0000-000000000014', 'PHP', 'FROZEN', 500.00),
    ('00000000-0000-0000-0000-000000000025', '00000000-0000-0000-0000-000000000015', 'PHP', 'ACTIVE', 2500.00);

-- Default per-transaction/daily limits for every non-system wallet above.
INSERT INTO wallet_limit (wallet_id)
SELECT id FROM wallet WHERE is_system = false;
