-- MySQL dump 10.13  Distrib 8.4.11, for Linux (x86_64)
--
-- Host: localhost    Database: twentyh
-- ------------------------------------------------------
-- Server version	8.4.11
-- Set file dialect to Mysql, if color coding seems off.

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Current Database: `twentyh`
--
SET NAMES utf8mb4;
SET time_zone = '+00:00';   -- store all times in UTC

CREATE DATABASE IF NOT EXISTS `20h`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

USE `20h`;

--
-- Table structure for table `accounts`
--

-- accounts
CREATE TABLE IF NOT EXISTS `accounts` (
    `id` bigint unsigned NOT NULL AUTO_INCREMENT,
    `name` varchar(100) NOT NULL,
    `email` varchar(254) NOT NULL,
    `phone` varchar(20) NOT NULL,
    `password_hash` varchar(255) NOT NULL,
    `emergency_contact_name` varchar(100) DEFAULT NULL,
    `emergency_contact_phone` varchar(20) DEFAULT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`), -- forces id to be unique, can't be NULL
    UNIQUE KEY `uq_accounts_email` (`email`) -- forces email to be unique, row chooses NULL
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- links: one row = one person supervising one other person
CREATE TABLE IF NOT EXISTS `links` (
    `supervisor_id` bigint unsigned NOT NULL,
    `supervised_id` bigint unsigned NOT NULL,
    `requested_by` bigint unsigned NOT NULL,
    `status` enum('pending','accepted') NOT NULL DEFAULT 'pending',
    `can_see_location` tinyint(1) NOT NULL DEFAULT '0',
    `gets_alerts` tinyint(1) NOT NULL DEFAULT '1',
    `inactivity_threshold_hours` tinyint unsigned NOT NULL DEFAULT '20',
    `requested_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `accepted_at`  DATETIME NULL DEFAULT NULL,
    PRIMARY KEY (supervisor_id, supervised_id),
    KEY `index_links_supervised` (`supervised_id`),
    CONSTRAINT `fk_links_supervisor` FOREIGN KEY (`supervisor_id`) REFERENCES `accounts` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_links_supervised` FOREIGN KEY (`supervised_id`) REFERENCES `accounts` (`id`) ON DELETE CASCADE ,
    CONSTRAINT `fk_links_requested_by` FOREIGN KEY (`requested_by`) REFERENCES `accounts` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- password_resets: the codes for "forgot password". They only live 15 minutes,
-- so throwing the table away does no harm. That way everybody gets the newest version of it.
DROP TABLE IF EXISTS `password_resets`;
CREATE TABLE `password_resets` (
    `code_hash` char(64) NOT NULL, -- never the code itself
    `account_id` bigint unsigned NOT NULL,
    `expires_at` DATETIME NOT NULL,
    PRIMARY KEY (`code_hash`),
    KEY `idx_password_resets_account` (`account_id`),
    CONSTRAINT `fk_password_resets_account` FOREIGN KEY (`account_id`) REFERENCES `accounts` (`id`) ON DELETE CASCADE
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- known_phones: phones someone really logged in with. They get their own login tries
CREATE TABLE IF NOT EXISTS `known_phones` (
    `token_hash` char(64) NOT NULL, -- never the token itself
    `account_id` bigint unsigned NOT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`token_hash`),
    KEY `idx_known_phones_account` (`account_id`),
    CONSTRAINT `fk_known_phones_account` FOREIGN KEY (`account_id`) REFERENCES `accounts` (`id`) ON DELETE CASCADE
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `sessions`(
    `session_id` bigint unsigned NOT NULL AUTO_INCREMENT,
    `account_id` bigint unsigned NOT NULL,
    `token_hash` varchar(64) NOT NULL,
    `expires_at` DATETIME NOT NULL,
    PRIMARY KEY (`session_id`),
    UNIQUE KEY `uq_token_hash` (`token_hash`),
    CONSTRAINT `fk_sessions_account` FOREIGN KEY (`account_id`) REFERENCES `accounts` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `invite_code`(
    `account_id` bigint unsigned NOT NULL,
    `code_hash` varchar(64) NOT NULL,
    `owner_role` enum('supervisor','supervised') NOT NULL,
    `expires_at` DATETIME NOT NULL,
    PRIMARY KEY (`code_hash`),
    CONSTRAINT `fk_invite_code_account` FOREIGN KEY (`account_id`) REFERENCES `accounts` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;


-- locations
CREATE TABLE IF NOT EXISTS `locations` (
    `id` bigint unsigned NOT NULL AUTO_INCREMENT,
    `account_id` bigint unsigned NOT NULL,
    `latitude` decimal(8,6) NOT NULL,
    `longitude` decimal(9,6) NOT NULL,
    `error_radius_m` smallint unsigned DEFAULT NULL,
    `recorded_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `index_locations_account_time` (`account_id`,`recorded_at`), -- index acc and time for faster search times.
    CONSTRAINT `fk_locations_account` FOREIGN KEY (`account_id`) REFERENCES `accounts` (`id`) ON DELETE CASCADE
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-05 15:03:00
-- ------------------------------------------------------
-- Location privacy
-- ------------------------------------------------------
-- 1) Retention: locations older than 30 days are deleted every night.
--    Needs the MySQL event scheduler: SET GLOBAL event_scheduler = ON;
CREATE EVENT IF NOT EXISTS `ev_delete_old_locations`
  ON SCHEDULE EVERY 1 DAY
  DO DELETE FROM `20h`.`locations` WHERE `recorded_at` < NOW() - INTERVAL 30 DAY;

-- 2) Retention: locations older than 30 days are deleted every night.
--    Needs the MySQL event scheduler: SET GLOBAL event_scheduler = ON;
CREATE EVENT IF NOT EXISTS `ev_delete_old_sessions`
    ON SCHEDULE EVERY 1 DAY
    DO DELETE FROM `20h`.`sessions` WHERE `expires_at` < UTC_TIMESTAMP;

-- 3) Encryption at rest: for production, set up a MySQL keyring first, then run:
--      ALTER TABLE `locations` ENCRYPTION='Y';
--      ALTER TABLE `accounts`  ENCRYPTION='Y';