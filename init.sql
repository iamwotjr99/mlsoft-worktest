SET NAMES utf8mb4;
SET time_zone = '+09:00';

CREATE DATABASE IF NOT EXISTS device_manager
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE device_manager;

-- 1. 단말 기본 정보 + 최신 상태 (물리적 FK 미생성)
CREATE TABLE IF NOT EXISTS device_info (
    device_id            VARCHAR(64)  NOT NULL,
    secret_key           VARCHAR(128) NOT NULL,
    department           VARCHAR(64)  NOT NULL,
    ip                   VARCHAR(45)  NULL,
    mac                  VARCHAR(32)  NULL,
    os                   VARCHAR(100) NULL,
    agent_version        VARCHAR(32)  NULL,
    antivirus_running    BOOLEAN      NULL,
    antivirus_updated_at DATE         NULL,
    is_blocked           BOOLEAN      NOT NULL DEFAULT FALSE,
    last_reported_at     DATETIME(6)  NOT NULL,
    updated_at           DATETIME(6)  NULL,
    PRIMARY KEY (device_id),
    INDEX idx_device_dept_reported (department, last_reported_at),
    INDEX idx_device_last_reported (last_reported_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. 관리자 / 조회용 계정
CREATE TABLE IF NOT EXISTS member (
    id        BIGINT       NOT NULL AUTO_INCREMENT,
    username  VARCHAR(64)  NOT NULL,
    role      VARCHAR(16)  NOT NULL,
    api_token VARCHAR(128) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_member_username (username),
    UNIQUE KEY uk_member_api_token (api_token)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. 에이전트 상태 보고 이력 (식별자 참조, 물리적 FK 미생성)
CREATE TABLE IF NOT EXISTS device_state_logs (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    device_id            VARCHAR(64)  NOT NULL,
    ip                   VARCHAR(45)  NULL,
    mac                  VARCHAR(32)  NULL,
    os                   VARCHAR(100) NULL,
    agent_version        VARCHAR(32)  NULL,
    antivirus_running    BOOLEAN      NULL,
    antivirus_updated_at DATE         NULL,
    reported_at          DATETIME(6)  NOT NULL,
    received_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_state_logs_device_received (device_id, received_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. 차단/해제 감사 로그 (식별자 참조, 물리적 FK 미생성)
CREATE TABLE IF NOT EXISTS device_audit_logs (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    device_id  VARCHAR(64)  NOT NULL,
    actor_id   BIGINT       NOT NULL,
    action     VARCHAR(16)  NOT NULL,
    reason     VARCHAR(255) NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_audit_logs_device_created (device_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 초기 관리자/조회용 계정 사전 토큰 시딩
INSERT INTO member (username, role, api_token)
VALUES
    ('viewer1', 'VIEWER', 'viewer-token-001'),
    ('admin1',  'ADMIN',  'admin-token-001');

-- 재귀 CTE 기반 device_info 10,000건 시딩
-- - 부서 10개 균등 분배 (부서당 1,000건)
-- - 5분 초과 미보고 단말: n <= 2000 (부서당 200건, 총 2,000건), 6분(360초) ~ 12시간(43,200초) 전 균등 분산
-- - 정상 보고 단말: n > 2000 (부서당 800건, 총 8,000건), 0초 ~ 3분 59초 전 분산
SET SESSION cte_max_recursion_depth = 10001;

INSERT INTO device_info (
    device_id,
    secret_key,
    department,
    ip,
    mac,
    os,
    agent_version,
    antivirus_running,
    antivirus_updated_at,
    is_blocked,
    last_reported_at,
    updated_at
)
WITH RECURSIVE seq(n) AS (
    SELECT 1
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 10000
),
seed AS (
    SELECT
        n,
        CASE
            WHEN n <= 2000 THEN DATE_SUB(NOW(6), INTERVAL (360 + FLOOR((n - 1) * 42840 / 1999)) SECOND)
            ELSE DATE_SUB(NOW(6), INTERVAL ((n - 2001) % 240) SECOND)
        END AS reported_ts
    FROM seq
)
SELECT
    CONCAT('DEV-', LPAD(n, 5, '0')) AS device_id,
    CONCAT('secret-key-', LPAD(n, 5, '0')) AS secret_key,
    ELT((n % 10) + 1, 'DEV', 'SEC', 'INFRA', 'HR', 'FIN', 'SALES', 'MKT', 'QA', 'DATA', 'OPS') AS department,
    CONCAT('10.', FLOOR((n - 1) / 2500) + 1, '.', FLOOR(((n - 1) % 2500) / 250), '.', ((n - 1) % 250) + 1) AS ip,
    CONCAT(
        '00:1A:2B:',
        LPAD(HEX(FLOOR(n / 65536) % 256), 2, '0'), ':',
        LPAD(HEX(FLOOR(n / 256) % 256), 2, '0'), ':',
        LPAD(HEX(n % 256), 2, '0')
    ) AS mac,
    ELT((n % 4) + 1, 'Windows 11 Pro', 'Windows 10 Enterprise', 'macOS 15.2', 'Ubuntu 22.04 LTS') AS os,
    ELT((n % 3) + 1, '1.2.0', '1.2.1', '1.3.0') AS agent_version,
    IF(n % 20 = 0, FALSE, TRUE) AS antivirus_running,
    DATE_SUB(CURDATE(), INTERVAL (n % 14) DAY) AS antivirus_updated_at,
    FALSE AS is_blocked,
    reported_ts AS last_reported_at,
    reported_ts AS updated_at
FROM seed;

ANALYZE TABLE device_info, member;
