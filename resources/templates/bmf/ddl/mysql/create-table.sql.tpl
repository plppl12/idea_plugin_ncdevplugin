/*[- MySQL 建表语句复用基础结构，再写入内联表注释。
-]*/[(${createTable})][# th:if="${hasComment}"]
COMMENT = [(${comment})][/]