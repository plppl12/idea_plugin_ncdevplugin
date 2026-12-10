/*[- 以注册生成计划中的主键为范围，按依赖逆序输出删除。
-]*/-- NCC LCDP 注册清理
[# th:each="target : ${targets}"]DELETE FROM [(${target.table})] WHERE [(${target.key})];
[/]
