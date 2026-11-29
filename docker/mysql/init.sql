CREATE DATABASE IF NOT EXISTS apexcare CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS medicurex_profiles CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS medicurex_appointments CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS medicurex_chat CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS medicurex_prescriptions CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS medicurex_pharmacy CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS medicurex_orders CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

GRANT ALL PRIVILEGES ON apexcare.* TO 'medicurex'@'%';
GRANT ALL PRIVILEGES ON medicurex_profiles.* TO 'medicurex'@'%';
GRANT ALL PRIVILEGES ON medicurex_appointments.* TO 'medicurex'@'%';
GRANT ALL PRIVILEGES ON medicurex_chat.* TO 'medicurex'@'%';
GRANT ALL PRIVILEGES ON medicurex_prescriptions.* TO 'medicurex'@'%';
GRANT ALL PRIVILEGES ON medicurex_pharmacy.* TO 'medicurex'@'%';
GRANT ALL PRIVILEGES ON medicurex_orders.* TO 'medicurex'@'%';
FLUSH PRIVILEGES;
