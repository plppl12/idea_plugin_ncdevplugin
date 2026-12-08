/*[- 普通索引与唯一索引共用的建索引语句。
-]*/CREATE [# th:if="${unique}"]UNIQUE [/]INDEX [(${index})] ON [(${table})] ([(${columns})])