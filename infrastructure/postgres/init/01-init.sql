REVOKE ALL ON SCHEMA public FROM PUBLIC;

CREATE ROLE accounts_user LOGIN PASSWORD 'accounts_password';
CREATE ROLE cash_user LOGIN PASSWORD 'cash_password';
CREATE ROLE transfer_user LOGIN PASSWORD 'transfer_password';
CREATE ROLE notifications_user LOGIN PASSWORD 'notifications_password';

CREATE SCHEMA accounts AUTHORIZATION accounts_user;
CREATE SCHEMA cash AUTHORIZATION cash_user;
CREATE SCHEMA transfer AUTHORIZATION transfer_user;
CREATE SCHEMA notifications AUTHORIZATION notifications_user;

ALTER ROLE accounts_user IN DATABASE mybank
    SET search_path TO accounts;

ALTER ROLE cash_user IN DATABASE mybank
    SET search_path TO cash;

ALTER ROLE transfer_user IN DATABASE mybank
    SET search_path TO transfer;

ALTER ROLE notifications_user IN DATABASE mybank
    SET search_path TO notifications;