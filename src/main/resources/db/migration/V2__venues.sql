CREATE TABLE venues(
    id BIGINT AUTO_INCREMENT,
    owner_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    kind VARCHAR(10) NOT NULL,
    capacity INT NOT NULL,
    address_line1 VARCHAR(100) NOT NULL,
    address_line2 VARCHAR(100),
    city VARCHAR(60) NOT NULL,
    region VARCHAR(60) NOT NULL,
    postal_code VARCHAR(12) NOT NULL,
    country VARCHAR(2) NOT NULL,
    time_zone VARCHAR(40) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,


    PRIMARY KEY(id),
    FOREIGN KEY (owner_id) REFERENCES users(id),
    CONSTRAINT chk_venues_kind CHECK (kind IN ('STUDY_ROOM','CLASSROOM','HALL','OUTDOOR','OTHER')),
    CONSTRAINT chk_venues_capacity CHECK (capacity BETWEEN 1 AND 50000)
);
