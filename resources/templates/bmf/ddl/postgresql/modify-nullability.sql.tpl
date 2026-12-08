/*[- PostgreSQL 和金仓单独设置或取消字段必填。
-]*/ALTER TABLE [(${table})] ALTER COLUMN [(${column})] [# th:if="${notNull}"]SET[/][# th:unless="${notNull}"]DROP[/] NOT NULL