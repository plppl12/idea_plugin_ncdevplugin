/*[- 按注册顺序的逆序清理本节点生成的记录。每条语句使用注册计划中的主键。
-]*/-- NC65 Swing 节点 [(${code})] · 删除注册记录
-- 独立执行此脚本可撤销本次注册。执行前请核对数据源。
[# th:each="target : ${targets}"]DELETE FROM [(${target.table})] WHERE [(${target.primaryKey})] = [(${target.id})];
[/]
