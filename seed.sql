CREATE DATABASE IF NOT EXISTS deihs_lab_inventory;
USE deihs_lab_inventory;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS stock_logs;
DROP TABLE IF EXISTS loan_items;
DROP TABLE IF EXISTS loans;
DROP TABLE IF EXISTS items;
SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE items (
  item_id INT AUTO_INCREMENT PRIMARY KEY,
  item_code VARCHAR(30) UNIQUE NOT NULL,
  item_name VARCHAR(100) NOT NULL,
  office VARCHAR(40) NOT NULL,
  total_qty INT NOT NULL,
  available_qty INT NOT NULL,
  reorder_level INT NOT NULL
);

CREATE TABLE loans (
  loan_id INT AUTO_INCREMENT PRIMARY KEY,
  receipt_no VARCHAR(30) UNIQUE NOT NULL,
  borrower_name VARCHAR(100) NOT NULL,
  borrower_id VARCHAR(40) NOT NULL,
  due_date DATE NOT NULL,
  status VARCHAR(20) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE loan_items (
  loan_item_id INT AUTO_INCREMENT PRIMARY KEY,
  loan_id INT NOT NULL,
  item_id INT NOT NULL,
  qty_borrowed INT NOT NULL,
  qty_returned INT NOT NULL DEFAULT 0,
  FOREIGN KEY (loan_id) REFERENCES loans(loan_id),
  FOREIGN KEY (item_id) REFERENCES items(item_id)
);

CREATE TABLE stock_logs (
  log_id INT AUTO_INCREMENT PRIMARY KEY,
  item_id INT NOT NULL,
  action VARCHAR(20) NOT NULL,
  qty_change INT NOT NULL,
  ref_no VARCHAR(30),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (item_id) REFERENCES items(item_id)
);

INSERT INTO items (item_code, item_name, office, total_qty, available_qty, reorder_level) VALUES
('CSS-01', 'RJ45 Crimping Tool', 'CSS', 10, 2, 3),
('CSS-02', 'LAN Cable Tester', 'CSS', 8, 5, 2),
('CSS-03', 'HDMI Cable (2m)', 'CSS', 6, 1, 2),
('CSS-04', 'Patch Panel (24-port)', 'CSS', 4, 4, 1),
('CSS-05', 'USB-to-Ethernet Adapter', 'CSS', 4, 0, 1),
('CSS-06', 'Punch-Down Impact Tool', 'CSS', 6, 5, 2),
('CSS-07', 'UTP Cable Stripper', 'CSS', 10, 8, 3),
('CSS-08', 'Precision Screwdriver Set', 'CSS', 8, 6, 2),
('AVR-01', 'LCD Projector', 'AVR', 4, 3, 1),
('AVR-02', 'Portable PA Speaker', 'AVR', 3, 2, 1),
('AVR-03', 'Wireless Microphone Set', 'AVR', 4, 3, 1),
('SUP-01', 'Extension Cord (10m)', 'Supply', 6, 5, 2),
('SUP-02', 'Folding Utility Cart', 'Supply', 2, 2, 1),
('CLN-01', 'Digital Thermometer', 'Clinic', 5, 4, 2),
('CLN-02', 'First Aid Kit', 'Clinic', 4, 3, 1);

INSERT INTO loans (receipt_no, borrower_name, borrower_id, due_date, status) VALUES
('RCP-2026-1001', 'Marco Villanueva', 'G11-CSS-A-014', CURDATE() - INTERVAL 2 DAY, 'BORROWED'),
('RCP-2026-1002', 'Ms. Clarissa Mendoza', 'FAC-TVL-03', CURDATE() + INTERVAL 3 DAY, 'BORROWED');

INSERT INTO loan_items (loan_id, item_id, qty_borrowed, qty_returned) VALUES
(1, 9, 1, 0),
(2, 3, 1, 0);

INSERT INTO stock_logs (item_id, action, qty_change, ref_no) VALUES
(1, 'RESTOCK', 10, 'INIT-2026'),
(9, 'RESTOCK', 4, 'INIT-2026'),
(9, 'BORROW', -1, 'RCP-2026-1001'),
(3, 'BORROW', -1, 'RCP-2026-1002');
