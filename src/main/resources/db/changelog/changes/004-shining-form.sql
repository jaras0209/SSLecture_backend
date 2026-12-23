--liquibase formatted sql

-- ═════════════════════════════════════════════════════════════════════════════
-- 閃耀計畫改版（2026-12）：把舊表單的勾選搬到新表單的位置。只搬資料，資料表結構不變；
-- 項目清單見前端 docs/database_schema.md 2.9 與 ShiningService.ITEMS。
-- 新表單沒有的項目（prayerLong、morningProverb、shareFaith、custom、readBible）留在資料庫，API 不再列出。
-- ═════════════════════════════════════════════════════════════════════════════

--changeset sslecture:004-shining-move-items
--comment 「定期參與週三禮拜」「抄寫一篇主日話語」由進階挑戰改列第二階段的信仰指標
UPDATE shining_faith_checklists
   SET category = 'faith_phase2'
 WHERE category = 'advanced_challenges' AND item_key IN ('wednesday', 'copySermon');
--rollback UPDATE shining_faith_checklists SET category = 'advanced_challenges' WHERE category = 'faith_phase2' AND item_key IN ('wednesday', 'copySermon');

--changeset sslecture:004-shining-split-bible
--comment 「已經讀完一遍新約和舊約」拆成舊約、新約各一項
INSERT INTO shining_faith_checklists (id, shining_project_id, category, item_key, is_checked, updated_at)
SELECT UUID(), c.shining_project_id, 'faith_phase2', n.item_key, TRUE, c.updated_at
  FROM shining_faith_checklists c
  JOIN (SELECT 'readOldTestament' AS item_key UNION ALL SELECT 'readNewTestament') n
 WHERE c.category = 'faith_phase2' AND c.item_key = 'readBible' AND c.is_checked;
--rollback DELETE FROM shining_faith_checklists WHERE category = 'faith_phase2' AND item_key IN ('readOldTestament', 'readNewTestament');
