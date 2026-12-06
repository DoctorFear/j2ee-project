CREATE TABLE ticket_trip_status (
    trip_code VARCHAR(255) PRIMARY KEY,
    trip_status VARCHAR(32) NOT NULL,
    observed_at DATETIME(6) NOT NULL
);
