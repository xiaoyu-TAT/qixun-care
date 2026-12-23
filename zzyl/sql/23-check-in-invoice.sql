-- 已有入住记录保留原费用，归档发票后再写入附件引用。
SET NAMES utf8mb4;
SET @upgrade = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'check_in_config' AND column_name = 'invoice_image'
), 'DO 0', 'ALTER TABLE check_in_config ADD COLUMN invoice_image VARCHAR(255) COMMENT ''入住费用发票图片引用'' AFTER other_fees');
PREPARE upgrade_invoice FROM @upgrade;
EXECUTE upgrade_invoice;
DEALLOCATE PREPARE upgrade_invoice;
