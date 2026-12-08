/*[- 标准建表语句。列定义已经转换为目标数据库类型。
-]*/CREATE TABLE [(${table})] (
[# th:each="column : ${columns}"]    [(${column})][# th:unless="${columnStat.last}"],
[/][/][# th:unless="${primaryKey.isEmpty()}"],
    PRIMARY KEY ([(${primaryKey})])[/]
)