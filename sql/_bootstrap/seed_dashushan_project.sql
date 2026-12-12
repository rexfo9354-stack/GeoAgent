USE `ry-vue`;
SET NAMES utf8mb4;
DELETE FROM project WHERE id = 7;
INSERT INTO project (id, name, code, owner, status) VALUES
  (7, '大蜀山地磁采集区', 'proj-ds', '合肥试验组', 'active');
SELECT id, name, code FROM project WHERE id = 7;
