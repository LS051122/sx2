-- Existing equality rows are preserved so they can be corrected without losing the recorded limits.
DELIMITER $$
CREATE TRIGGER alert_threshold_check_insert
BEFORE INSERT ON alert_threshold FOR EACH ROW
BEGIN
    IF NEW.lower_limit >= NEW.upper_limit THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Threshold lower limit must be less than upper limit';
    END IF;
END$$

CREATE TRIGGER alert_threshold_check_update
BEFORE UPDATE ON alert_threshold FOR EACH ROW
BEGIN
    IF NEW.lower_limit >= NEW.upper_limit THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Threshold lower limit must be less than upper limit';
    END IF;
END$$
DELIMITER ;
