/*[- Oracle 和达梦用 MODIFY 调整类型和必填，省略 DEFAULT 以保留原默认值。
-]*/ALTER TABLE [(${table})] MODIFY ([(${column})] [(${type})] [# th:unless="${notNull}"]NULL[/][# th:if="${notNull}"]NOT NULL[/])