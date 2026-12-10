/*[- 以业务编码反查库中真实主键，按依赖逆序输出删除；派生表包装兼容 MySQL 同表子查询限制。
-]*/-- NCC LCDP 注册清理
[# th:each="target : ${targets}"]DELETE FROM [(${target.table})] WHERE [(${target.pk})] IN (SELECT [(${target.pk})] FROM (SELECT [(${target.pk})] AS [(${target.pk})] FROM [(${target.table})] WHERE [(${target.where})]) d);
[/]
