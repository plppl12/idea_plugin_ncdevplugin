/*[- 建表导出脚本。按表分组保留建表、注释和索引的执行顺序。
-]*/-- NC 元数据画板生成 · 目标方言：[(${dialect})]
-- 标准列：dr [(${drType})] DEFAULT 0、ts [(${tsType})]；模型中的同名列会被标准定义覆盖
[# th:if="${sqlServer}"]-- 表/列注释使用扩展属性，需在目标库的 dbo 架构下执行
[/][# th:each="note : ${notes}"]-- [(${note})]
[/]
[# th:each="statements : ${tables}"][# th:each="statement : ${statements}"][(${statement})];
[/]
[/]