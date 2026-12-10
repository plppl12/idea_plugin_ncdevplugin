/*[- 以业务编码反查当前库中的真实主键，按依赖逆序输出删除。
-]*/-- NCC LCDP 注册清理
[# th:each="target : ${targets}"]DELETE FROM [(${target.table})] WHERE [(${target.pk})] IN (SELECT [(${target.pk})] FROM (SELECT [(${target.pk})] AS [(${target.pk})] FROM [(${target.table})] WHERE [(${target.where})]) d);
[/]
