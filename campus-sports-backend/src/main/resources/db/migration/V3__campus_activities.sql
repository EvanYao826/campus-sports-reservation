CREATE TABLE sport_activity (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    applicant_id BIGINT NOT NULL,
    title VARCHAR(80) NOT NULL,
    sport VARCHAR(16) NOT NULL,
    organizer VARCHAR(80) NOT NULL,
    leader VARCHAR(40) NOT NULL,
    location VARCHAR(120) NOT NULL,
    start_time DATETIME NOT NULL,
    end_time DATETIME NOT NULL,
    capacity INT NOT NULL,
    description VARCHAR(2000) NOT NULL,
    status ENUM('PENDING','APPROVED','REJECTED') NOT NULL DEFAULT 'PENDING',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewer_id BIGINT,
    reviewed_at DATETIME,
    review_reason VARCHAR(300),
    FOREIGN KEY (applicant_id) REFERENCES sys_user(id),
    FOREIGN KEY (reviewer_id) REFERENCES sys_user(id),
    CHECK (end_time > start_time),
    CHECK (capacity BETWEEN 1 AND 1000),
    INDEX (status, start_time),
    INDEX (applicant_id, created_at)
);

CREATE TABLE activity_registration (
    activity_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    registered_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (activity_id, user_id),
    FOREIGN KEY (activity_id) REFERENCES sport_activity(id),
    FOREIGN KEY (user_id) REFERENCES sys_user(id),
    INDEX (user_id, registered_at)
);
