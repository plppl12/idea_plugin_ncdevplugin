/*[- 以功能编码/单据类型编码反查库中真实主键，按依赖逆序输出删除；派生表包装兼容 MySQL 同表子查询限制。
-]*/-- NC65 Swing 节点 [(${code})] · 删除注册记录
-- 独立执行此脚本可撤销本次注册。执行前请核对数据源。
[# th:each="target : ${targets}"]DELETE FROM [(${target.table})] WHERE [(${target.pk})] IN (SELECT [(${target.pk})] FROM (SELECT [(${target.pk})] AS [(${target.pk})] FROM [(${target.table})] WHERE [(${target.where})]) d);
[/]