CREATE TABLE IF NOT EXISTS notification_target
(
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    name              VARCHAR(100) NOT NULL,
    phone             VARCHAR(20)  NOT NULL,
    template_code     VARCHAR(50)  NOT NULL,
    template_variable VARCHAR(500)
);

CREATE TABLE IF NOT EXISTS notification
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    target_id     BIGINT       NOT NULL,
    name          VARCHAR(100) NOT NULL,
    phone         VARCHAR(20)  NOT NULL,
    message       VARCHAR(500) NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    created_at    DATETIME(6)  NOT NULL,
    sent_at       DATETIME(6),
    error_message VARCHAR(500),
    INDEX idx_status (status)
);
