CREATE TABLE notifications.notifications (
                                             event_id UUID PRIMARY KEY,
                                             login VARCHAR(100) NOT NULL,
                                             message TEXT NOT NULL,
                                             created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                             CONSTRAINT chk_notification_login
                                                 CHECK (TRIM(login) <> ''),

                                             CONSTRAINT chk_notification_message
                                                 CHECK (TRIM(message) <> '')
);