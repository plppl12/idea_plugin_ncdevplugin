/*[- SQL Server 用 ALTER COLUMN 同时调整类型和可空性。
-]*/ALTER TABLE [(${table})] ALTER COLUMN [(${column})] [(${type})] [# th:unless="${notNull}"]NULL[/][# th:if="${notNull}"]NOT NULL[/]